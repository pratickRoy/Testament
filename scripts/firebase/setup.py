#!/usr/bin/env python3
"""Restore Testament's Android registration and deploy its Firebase Hosting files.

Sign in with `firebase login` or `npx firebase-tools login` first. In the
Firebase console, enable Email/Password and Email link under Authentication,
and verify the project's firebaseapp.com domain is authorized. Then run
`python3 scripts/firebase/setup.py` from the checkout.
"""

import json
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
from urllib.error import URLError
from urllib.request import urlopen


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
PACKAGE_NAME = "com.tbd.testament"


def normalized_fingerprint(fingerprint):
    return fingerprint.replace(":", "").lower()


def debug_fingerprints():
    certificates = subprocess.check_output([
        "keytool", "-J-Duser.language=en", "-list", "-v",
        "-keystore", str(REPOSITORY_ROOT / "config/debug.keystore"),
        "-storepass", "android", "-alias", "androiddebugkey",
    ], text=True)
    return [next(line.split(":", 1)[1].strip() for line in certificates.splitlines()
                 if line.strip().startswith(f"{algorithm}:")) for algorithm in ("SHA1", "SHA256")]


def registered_client_identifier(configuration):
    return next((client["client_info"]["mobilesdk_app_id"] for client in configuration["client"]
                 if client["client_info"].get("android_client_info", {}).get("package_name") == PACKAGE_NAME), None)


def verify_hosted_association(address, expected):
    for attempt in range(5):
        try:
            with urlopen(address, timeout=10) as response:
                if response.headers.get_content_type() == "application/json" and json.load(response) == expected:
                    print(f"Verified {address}")
                    return
        except (URLError, TimeoutError, ValueError):
            pass
        if attempt < 4:
            time.sleep(2)
    raise SystemExit(f"Firebase Hosting did not serve the expected Android association at {address}")


def main(signing_fingerprints=None, *, register_only=False):
    hosting_directory = REPOSITORY_ROOT / "firebase"
    project_identifier = json.loads((hosting_directory / ".firebaserc").read_text())["projects"]["default"]
    client_configuration_path = REPOSITORY_ROOT / "app/google-services.json"
    client_configuration = json.loads(client_configuration_path.read_text())
    if client_configuration["project_info"]["project_id"] != project_identifier:
        raise SystemExit("The Android client and Hosting configuration reference different Firebase projects.")

    association_path = hosting_directory / "public/.well-known/assetlinks.json"
    association = json.loads(association_path.read_text())
    associated_fingerprints = {normalized_fingerprint(fingerprint) for item in association
                               if "delegate_permission/common.handle_all_urls" in item["relation"]
                               and item["target"].get("package_name") == PACKAGE_NAME
                               for fingerprint in item["target"]["sha256_cert_fingerprints"]}
    if not associated_fingerprints:
        raise SystemExit("Hosting needs a signing certificate for the Testament package.")
    fingerprints = signing_fingerprints or debug_fingerprints()
    if not register_only and normalized_fingerprint(fingerprints[1]) not in associated_fingerprints:
        if signing_fingerprints is not None:
            raise SystemExit("The production signing certificate does not match the Hosting association.")
        fingerprints = []

    firebase_executable = shutil.which("firebase")
    firebase_command = [firebase_executable] if firebase_executable else ["npx", "--yes", "firebase-tools"]
    project_arguments = ["--project", project_identifier, "--non-interactive"]

    def firebase_result(*arguments):
        result = subprocess.check_output([*firebase_command, *arguments, *project_arguments, "--json"], text=True)
        return json.loads(result)["result"]

    registrations = firebase_result("apps:list", "ANDROID")
    application_identifier = next((registration["appId"] for registration in registrations
                                   if registration["packageName"] == PACKAGE_NAME), None)
    if application_identifier is None:
        application_identifier = firebase_result("apps:create", "ANDROID", "Testament Android App",
                                                 "--package-name", PACKAGE_NAME)["appId"]

    registered_certificates = firebase_result("apps:android:sha:list", application_identifier)
    registered_fingerprints = {normalized_fingerprint(item["shaHash"]) for item in registered_certificates}
    for fingerprint in fingerprints:
        if normalized_fingerprint(fingerprint) not in registered_fingerprints:
            firebase_result("apps:android:sha:create", application_identifier, fingerprint)
            registered_fingerprints.add(normalized_fingerprint(fingerprint))
            print(f"Registered signing fingerprint {fingerprint}")
    if not register_only and not associated_fingerprints <= registered_fingerprints:
        raise SystemExit("Register each SHA-256 listed in assetlinks.json before deploying Hosting.")

    if registered_client_identifier(client_configuration) != application_identifier:
        configuration = firebase_result("apps:sdkconfig", "ANDROID", application_identifier)["fileContents"]
        downloaded_client = json.loads(configuration)
        if (downloaded_client["project_info"]["project_id"] != project_identifier
                or registered_client_identifier(downloaded_client) != application_identifier):
            raise SystemExit("Firebase returned SDK configuration for a different Android client.")
        with tempfile.TemporaryDirectory(dir=client_configuration_path.parent) as temporary_directory:
            temporary_configuration = Path(temporary_directory) / client_configuration_path.name
            temporary_configuration.write_text(configuration)
            temporary_configuration.replace(client_configuration_path)
        print(f"Updated {client_configuration_path.relative_to(REPOSITORY_ROOT)}")

    if register_only:
        return
    subprocess.run([*firebase_command, "deploy", "--only", "hosting", *project_arguments],
                   cwd=hosting_directory, check=True)
    verify_hosted_association(f"https://{project_identifier}.firebaseapp.com/.well-known/assetlinks.json", association)


if __name__ == "__main__":
    main()
