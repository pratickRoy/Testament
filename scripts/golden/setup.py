#!/usr/bin/env python3
"""Give the golden document check read access to the golden documents folder in Drive.

QA saves each golden test case (a document and its `.answers.json`) to a Drive
folder from the app's share sheet. This script lets the local check download
them: it enables the Drive API in the Firebase project, creates a service
account that can only read, shares the folder with it as a viewer, and keeps
its key outside the checkout. Running it again changes nothing that is already
in place.

Install the Google Cloud CLI and sign in as the folder's owner with Drive
access once: `gcloud auth login --enable-gdrive-access`. Then run
`python3 scripts/golden/setup.py --folder <folder link or ID>`. Pass
`--writer <email>` for each QA account that should save cases to the folder.
"""

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DATA_DIRECTORY = Path(os.environ.get("XDG_DATA_HOME", Path.home() / ".local/share")) / "testament/golden-documents"
SERVICE_ACCOUNT_NAME = "golden-documents-reader"
DRIVE_API = "https://www.googleapis.com/drive/v3"


def write_state(path, contents, permissions=0o600):
    with tempfile.TemporaryDirectory(dir=path.parent) as temporary_directory:
        temporary_file = Path(temporary_directory) / path.name
        temporary_file.write_text(contents)
        temporary_file.chmod(permissions)
        temporary_file.replace(path)


def gcloud(*arguments):
    return subprocess.run(["gcloud", *arguments], check=True, capture_output=True, text=True).stdout


def folder_identifier(folder):
    """The ID from a folder link such as https://drive.google.com/drive/folders/<ID>?usp=drive_link, or the ID itself."""
    match = re.search(r"/folders/([a-zA-Z0-9_-]+)", folder)
    identifier = match.group(1) if match else folder.strip()
    if not re.fullmatch(r"[a-zA-Z0-9_-]+", identifier):
        raise SystemExit(f"{folder} is not a Drive folder link or ID.")
    return identifier


def drive_request(token, project, path, *, parameters=None, metadata=None):
    """Calls Drive as the signed-in owner, charging the quota to [project] rather than gcloud's shared one."""
    address = f"{DRIVE_API}/{path}" + ("?" + urlencode(parameters) if parameters else "")
    headers = {"Authorization": f"Bearer {token}", "x-goog-user-project": project}
    data = None
    if metadata is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(metadata).encode()
    try:
        with urlopen(Request(address, data=data, headers=headers, method="POST" if data else "GET"), timeout=60) as response:
            return json.load(response)
    except HTTPError as exception:
        error = json.loads(exception.read() or b"{}").get("error", {})
        reasons = {item.get("reason") for item in error.get("errors", [])}
        if exception.code == 403 and reasons & {"rateLimitExceeded", "userRateLimitExceeded"}:
            raise SystemExit("Drive is rate limiting these requests. Wait a minute and run the setup again.") from None
        if exception.code == 403 and reasons & {"insufficientPermissions", "forbidden", "ACCESS_TOKEN_SCOPE_INSUFFICIENT"}:
            raise SystemExit("Drive refused access. Sign in as the folder's owner with "
                             "`gcloud auth login --enable-gdrive-access`.") from None
        if exception.code == 404:
            raise SystemExit("Drive can't find the folder, or the signed-in account can't see it.") from None
        raise SystemExit(f"Drive returned HTTP {exception.code} for {path}: {error.get('message', 'no details')}") from None


def enable_drive_api(project):
    gcloud("services", "enable", "drive.googleapis.com", "iam.googleapis.com", "--project", project)


def service_account(project):
    email = f"{SERVICE_ACCOUNT_NAME}@{project}.iam.gserviceaccount.com"
    existing = gcloud("iam", "service-accounts", "list", "--project", project, "--format=value(email)").split()
    if email not in existing:
        gcloud("iam", "service-accounts", "create", SERVICE_ACCOUNT_NAME, "--project", project,
               "--display-name", "Testament golden documents reader",
               "--description", "Downloads golden test cases for the local golden document check")
        print(f"Created service account {email}", flush=True)
    return email


def service_account_key(project, email, key_file):
    """Keeps the local key while the account still has it; otherwise makes a new one."""
    if key_file.exists():
        key_identifier = json.loads(key_file.read_text()).get("private_key_id")
        keys = gcloud("iam", "service-accounts", "keys", "list", "--iam-account", email, "--project", project,
                      "--managed-by=user", "--format=value(name.basename())").split()
        if key_identifier in keys:
            return
    with tempfile.TemporaryDirectory(dir=key_file.parent) as temporary_directory:
        new_key = Path(temporary_directory) / key_file.name
        gcloud("iam", "service-accounts", "keys", "create", str(new_key), "--iam-account", email, "--project", project)
        new_key.chmod(0o600)
        new_key.replace(key_file)
    print(f"Saved a new key for {email} to {key_file}", flush=True)


def share_folder(token, project, identifier, email, role, *, notify):
    """Adds [email] to the folder with [role] unless it already has access."""
    permissions = drive_request(token, project, f"files/{identifier}/permissions",
                                parameters={"fields": "permissions(emailAddress,role)", "supportsAllDrives": "true"})
    if any(permission.get("emailAddress", "").lower() == email.lower() for permission in permissions.get("permissions", [])):
        return
    drive_request(token, project, f"files/{identifier}/permissions",
                  parameters={"sendNotificationEmail": str(notify).lower(), "supportsAllDrives": "true"},
                  metadata={"type": "user", "role": role, "emailAddress": email})
    print(f"Shared the folder with {email} as {role}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--folder", required=True, help="The golden documents folder's Drive link or ID.")
    parser.add_argument("--writer", action="append", default=[], help="A QA account that saves cases to the folder.")
    parser.add_argument("--data-directory", type=Path, default=DEFAULT_DATA_DIRECTORY, help="Where the read-only key is kept.")
    arguments = parser.parse_args()

    if not shutil.which("gcloud"):
        parser.error("Install the Google Cloud CLI, then sign in with `gcloud auth login --enable-gdrive-access`.")
    directory = arguments.data_directory.expanduser().resolve()
    if directory.is_relative_to(REPOSITORY_ROOT):
        parser.error("Keep the key outside the repository.")
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    if directory.stat().st_mode & 0o077:
        parser.error(f"{directory} must be private to your user (mode 0700).")

    identifier = folder_identifier(arguments.folder)
    project = json.loads((REPOSITORY_ROOT / "firebase/.firebaserc").read_text())["projects"]["default"]
    # Drive calls are charged to the project, so its Drive API must be on before the first one
    enable_drive_api(project)
    token = gcloud("auth", "print-access-token").strip()
    folder = drive_request(token, project, f"files/{identifier}", parameters={"fields": "name,mimeType", "supportsAllDrives": "true"})
    if folder["mimeType"] != "application/vnd.google-apps.folder":
        parser.error(f"{arguments.folder} is a file, not a folder.")

    email = service_account(project)
    service_account_key(project, email, directory / "reader-key.json")
    share_folder(token, project, identifier, email, "reader", notify=False)
    for writer in arguments.writer:
        share_folder(token, project, identifier, writer.strip(), "writer", notify=True)
    write_state(directory / "folder-id", identifier + "\n")
    print(f"The golden document check can read \"{folder['name']}\". Its key and folder ID are in {directory}.", flush=True)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as exception:
        sys.exit(f"gcloud {' '.join(exception.cmd[1:4])} failed:\n{exception.stderr.strip()}")
