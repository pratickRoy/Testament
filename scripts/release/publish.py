"""Sign and publish the APK built by the production workflow."""

import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

from drive import APK_MEDIA_TYPE, access_token, list_files, publicly_downloadable_folder, request_json, upload_apk


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
PACKAGE_NAME = "com.tbd.testament"
SIGNING_KEY_ALIAS = "testament-production"
RELEASE_SECRET_NAME = "TESTAMENT_PRODUCTION_RELEASE"
BUILD_TOOLS_VERSION = "36.0.0"


def normalized_fingerprint(fingerprint):
    return fingerprint.replace(":", "").lower()


def sign_apk(unsigned_apk, destination, credentials, build_tools):
    with tempfile.TemporaryDirectory(prefix="testament-signing-") as temporary_directory:
        working_directory = Path(temporary_directory)
        keystore = working_directory / "production.p12"
        keystore.write_bytes(base64.b64decode(credentials["keystore_base64"], validate=True))
        keystore.chmod(0o600)
        aligned_apk = working_directory / "aligned.apk"
        subprocess.run([build_tools / "zipalign", "-P", "16", "-f", "4", unsigned_apk, aligned_apk], check=True)
        subprocess.run([build_tools / "apksigner", "sign", "--ks", keystore, "--ks-key-alias", SIGNING_KEY_ALIAS,
                        "--ks-pass", "env:TESTAMENT_SIGNING_PASSWORD", "--out", destination, aligned_apk],
                       env=dict(os.environ, TESTAMENT_SIGNING_PASSWORD=credentials["keystore_password"]), check=True)
    certificates = subprocess.check_output([build_tools / "apksigner", "verify", "--print-certs", destination],
                                           text=True)
    fingerprints = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)$", certificates, re.MULTILINE)
    if list(map(str.lower, fingerprints)) != [normalized_fingerprint(credentials["signing_certificate_sha256"])]:
        raise RuntimeError("The APK was not signed with the configured Testament production key.")


def verify_production_app_links(certificate):
    configuration = json.loads((REPOSITORY_ROOT / "firebase/.firebaserc").read_text())
    project_identifier = configuration["projects"]["default"]
    address = f"https://{project_identifier}.firebaseapp.com/.well-known/assetlinks.json"
    expected = normalized_fingerprint(certificate)
    fingerprints = {normalized_fingerprint(fingerprint)
                    for entry in request_json(address)
                    if "delegate_permission/common.handle_all_urls" in entry["relation"]
                    and entry["target"].get("package_name") == PACKAGE_NAME
                    for fingerprint in entry["target"]["sha256_cert_fingerprints"]}
    if fingerprints != {expected}:
        raise RuntimeError("Deploy the production-only Android App Links association before publishing.")


def verify_apk_identity(apk, version_code, build_tools):
    metadata = subprocess.check_output([build_tools / "aapt2", "dump", "badging", apk], text=True)
    package = re.search(r"^package: name='([^']+)' versionCode='([^']+)'", metadata, re.MULTILINE)
    if not package or package.groups() != (PACKAGE_NAME, str(version_code)):
        raise RuntimeError("The APK package or version code does not match the production release.")


def publish_apk(apk, commit, version_code, checksum, credentials):
    token = access_token(credentials)
    folder = credentials["folder_id"]
    if not publicly_downloadable_folder(token, folder):
        raise RuntimeError("The Testament release folder no longer allows public downloads.")
    query = (f"trashed = false and '{folder}' in parents and "
             f"appProperties has {{ key='sourceCommit' and value='{commit}' }}")
    existing = list(list_files(token, query, "id,webViewLink,sha256Checksum,size,appProperties"))
    if len(existing) > 1:
        raise RuntimeError(f"More than one published APK exists for commit {commit}.")
    if existing:
        published = existing[0]
        if published["appProperties"].get("versionCode") != str(version_code):
            raise RuntimeError(f"The APK already published for commit {commit} has a different version code.")
        if not published.get("sha256Checksum") or published["sha256Checksum"] != published["appProperties"].get("apkSha256"):
            raise RuntimeError(f"The APK already published for commit {commit} failed its checksum check.")
        return published

    metadata = {"name": apk.name, "parents": [folder], "mimeType": APK_MEDIA_TYPE,
                "appProperties": {"sourceCommit": commit, "versionCode": str(version_code), "apkSha256": checksum}}
    published = upload_apk(token, apk, metadata)
    if int(published.get("size", -1)) != apk.stat().st_size or published.get("sha256Checksum") != checksum:
        raise RuntimeError("Google Drive did not report the same APK size and checksum as the signed build.")
    return published


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("unsigned_apk", type=Path)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--version-code", required=True, type=int)
    arguments = parser.parse_args()
    if not re.fullmatch(r"[0-9a-f]{40}", arguments.commit):
        parser.error("--commit must be a full Git commit hash")
    release_secret = os.environ.pop(RELEASE_SECRET_NAME, None)
    if not release_secret:
        raise SystemExit("Run scripts/release/setup.py to configure production publishing before this merge.")
    credentials = json.loads(release_secret)
    if not re.fullmatch(r"[a-zA-Z0-9_-]+", credentials["drive"]["folder_id"]):
        raise SystemExit("The configured Google Drive folder ID is invalid.")
    build_tools = Path(os.environ["ANDROID_HOME"]) / "build-tools" / BUILD_TOOLS_VERSION
    verify_production_app_links(credentials["signing_certificate_sha256"])
    with tempfile.TemporaryDirectory(prefix="testament-release-") as temporary_directory:
        apk = Path(temporary_directory) / f"Testament-{arguments.version_code}-{arguments.commit[:8]}.apk"
        sign_apk(arguments.unsigned_apk, apk, credentials, build_tools)
        verify_apk_identity(apk, arguments.version_code, build_tools)
        with apk.open("rb") as source:
            checksum = hashlib.file_digest(source, "sha256").hexdigest()
        published = publish_apk(apk, arguments.commit, arguments.version_code, checksum, credentials["drive"])
    link = published.get("webViewLink") or f"https://drive.google.com/file/d/{published['id']}/view"
    print(link)
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        with Path(summary).open("a") as output:
            output.write(f"[Download Testament build {arguments.version_code}]({link})\n")


if __name__ == "__main__":
    main()
