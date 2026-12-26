#!/usr/bin/env python3
"""Check whether the app still resolves every golden document, and if not, why.

Downloads every golden test case from the golden documents folder in Drive
into `golden-documents/`, so it holds exactly what QA saved, then runs
GoldenDocumentTest with the local code on the connected device or emulator
and prints its report. Run `scripts/golden/setup.py` once first.

Pass `--offline` to skip the download and check whatever `golden-documents/`
already holds. Exits 0 when every document resolves, 1 when one doesn't, and
2 when the check couldn't run.
"""

import argparse
import base64
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
GOLDEN_DOCUMENTS = REPOSITORY_ROOT / "golden-documents"
ANSWERS_SUFFIX = ".answers.json"
DATA_DIRECTORY = Path(os.environ.get("XDG_DATA_HOME", Path.home() / ".local/share")) / "testament/golden-documents"
TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
DRIVE_API = "https://www.googleapis.com/drive/v3"
TEST_CLASS = "com.tbd.testament.documents.golden.GoldenDocumentTest"
TEST_RUNNER = "com.tbd.testament.test/com.tbd.testament.HiltTestRunner"


class CheckError(Exception):
    """The check couldn't run, as opposed to a document not resolving."""


def base64url(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=")


def request(address, *, headers=None, data=None):
    try:
        with urlopen(Request(address, data=data, headers=headers or {}), timeout=90) as response:
            return response.read()
    except HTTPError as exception:
        raise CheckError(f"{address.split('?')[0]} returned HTTP {exception.code}") from None


def reader_token(key):
    """A read-only Drive token for the service account, from a JWT signed with its key."""
    now = int(time.time())
    header = base64url(json.dumps({"alg": "RS256", "typ": "JWT"}).encode())
    claims = base64url(json.dumps({
        "iss": key["client_email"], "scope": "https://www.googleapis.com/auth/drive.readonly",
        "aud": TOKEN_ENDPOINT, "iat": now, "exp": now + 600,
    }).encode())
    with tempfile.TemporaryDirectory() as temporary_directory:
        private_key = Path(temporary_directory) / "reader-key.pem"
        private_key.write_text(key["private_key"])
        private_key.chmod(0o600)
        signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", str(private_key)],
                                   input=header + b"." + claims, capture_output=True, check=True).stdout
    assertion = (header + b"." + claims + b"." + base64url(signature)).decode()
    response = request(TOKEN_ENDPOINT, data=urlencode({
        "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": assertion,
    }).encode())
    return json.loads(response)["access_token"]


def folder_files(token, folder_identifier):
    """Every downloadable file in the folder; Google Docs and subfolders are skipped."""
    parameters = {"q": f"'{folder_identifier}' in parents and trashed = false",
                  "fields": "nextPageToken,files(id,name,mimeType)", "pageSize": "1000"}
    while True:
        result = json.loads(request(f"{DRIVE_API}/files?{urlencode(parameters)}", headers={"Authorization": f"Bearer {token}"}))
        yield from (file for file in result["files"] if not file["mimeType"].startswith("application/vnd.google-apps."))
        if "nextPageToken" not in result:
            return
        parameters["pageToken"] = result["nextPageToken"]


def download_cases():
    """Replaces `golden-documents/` with the folder's files; returns how many cases there are."""
    key_file, folder_file = DATA_DIRECTORY / "reader-key.json", DATA_DIRECTORY / "folder-id"
    if not key_file.exists() or not folder_file.exists():
        raise CheckError("Run scripts/golden/setup.py first to give the check access to the golden documents folder.")
    token = reader_token(json.loads(key_file.read_text()))
    files = list(folder_files(token, folder_file.read_text().strip()))
    names = [file["name"] for file in files]
    duplicates = sorted({name for name in names if names.count(name) > 1})
    if duplicates:
        raise CheckError(f"The golden documents folder has more than one file named {', '.join(duplicates)}.")
    if any("/" in name or name.startswith(".") for name in names):
        raise CheckError("The golden documents folder has a file name the check can't use.")

    with tempfile.TemporaryDirectory(dir=REPOSITORY_ROOT) as temporary_directory:
        downloaded = Path(temporary_directory) / "golden-documents"
        downloaded.mkdir()
        for file in files:
            content = request(f"{DRIVE_API}/files/{file['id']}?alt=media", headers={"Authorization": f"Bearer {token}"})
            (downloaded / file["name"]).write_bytes(content)
        shutil.rmtree(GOLDEN_DOCUMENTS, ignore_errors=True)
        downloaded.replace(GOLDEN_DOCUMENTS)
    return sum(name.endswith(ANSWERS_SUFFIX) for name in names)


def adb():
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    candidate = Path(android_home) / "platform-tools/adb" if android_home else None
    return str(candidate) if candidate and candidate.exists() else shutil.which("adb") or "adb"


def run_golden_test():
    """Installs the app and the tests (the documents travel in the test APK) and runs only GoldenDocumentTest.

    Runs through `am instrument` rather than Gradle's connected test task, which uninstalls the app afterwards and
    would sign the device out.
    """
    if subprocess.run([adb(), "get-state"], capture_output=True, text=True).stdout.strip() != "device":
        raise CheckError("Start an emulator or connect a device first.")
    subprocess.run([str(REPOSITORY_ROOT / "gradlew"), "-q", "installDebug", "installDebugAndroidTest"],
                   cwd=REPOSITORY_ROOT, check=True, stdout=subprocess.DEVNULL)
    result = subprocess.run([adb(), "shell", "am", "instrument", "-w", "-e", "class", TEST_CLASS, TEST_RUNNER],
                            capture_output=True, text=True)
    return result.stdout


def report_of(instrumentation_output):
    """The test's failure message, which is the report, without the stack trace."""
    lines = instrumentation_output.splitlines()
    start = next((index for index, line in enumerate(lines) if "AssertionError:" in line), None)
    if start is None:
        return instrumentation_output.strip()
    message = [lines[start].split("AssertionError:", 1)[1].strip()]
    for line in lines[start + 1:]:
        if line.startswith("\tat "):
            break
        message.append(line)
    return "\n".join(message).strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--offline", action="store_true", help="Check golden-documents/ as it is, without downloading.")
    arguments = parser.parse_args()

    if arguments.offline:
        case_count = len(list(GOLDEN_DOCUMENTS.glob(f"*{ANSWERS_SUFFIX}"))) if GOLDEN_DOCUMENTS.exists() else 0
    else:
        case_count = download_cases()
        print(f"Downloaded {case_count} golden test case(s) into golden-documents/", flush=True)
    if case_count == 0:
        raise CheckError("There are no golden test cases to check.")

    output = run_golden_test()
    if "OK (1 test)" in output:
        print(f"All {case_count} golden document(s) resolve.")
        return 0
    print(report_of(output))
    return 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except CheckError as exception:
        sys.exit(print(exception, file=sys.stderr) or 2)
    except subprocess.CalledProcessError as exception:
        sys.exit(print(f"{' '.join(map(str, exception.cmd[:3]))} failed", file=sys.stderr) or 2)
