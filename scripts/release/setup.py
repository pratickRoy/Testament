#!/usr/bin/env python3
"""Provision Testament's production signing key, Drive folder, and GitHub release secret.

For personal Drive, create a Desktop OAuth client in a Personal mode project
under the account that will own the release folder. Enable the Google Drive
API in that project and download the client JSON outside this checkout.
Sign in with the Firebase CLI. If GitHub CLI access is insufficient, the
script prompts for a Testament-only token with Secrets read and write.

Completing setup publishes the production certificate on Firebase Hosting.
Keep a secure backup of both the keystore and its password for app updates.
"""

import argparse
import base64
from getpass import getpass
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
import runpy
import secrets
import subprocess
import sys
import tempfile
import time
from urllib.parse import parse_qs, urlencode, urlsplit
import webbrowser

from drive import (
    DRIVE_FILE_SCOPE, ReleaseApiError, access_token, drive_request, exchange_token, release_folder, request_json,
    share_release_folder,
)
from publish import PACKAGE_NAME, RELEASE_SECRET_NAME, REPOSITORY_ROOT, SIGNING_KEY_ALIAS, normalized_fingerprint


GITHUB_REPOSITORY = "pratickRoy/Testament"
ASSOCIATION_PATH = REPOSITORY_ROOT / "firebase/public/.well-known/assetlinks.json"
DEFAULT_DATA_DIRECTORY = Path(os.environ.get("XDG_DATA_HOME", Path.home() / ".local/share")) / "testament/production"


def write_state(path, contents, permissions=0o600):
    with tempfile.TemporaryDirectory(dir=path.parent) as temporary_directory:
        temporary_file = Path(temporary_directory) / path.name
        temporary_file.write_text(contents)
        temporary_file.chmod(permissions)
        temporary_file.replace(path)


def read_fingerprints(keystore, password, alias):
    output = subprocess.check_output([
        "keytool", "-J-Duser.language=en", "-list", "-v", "-keystore", keystore,
        "-storepass:env", "TESTAMENT_SIGNING_PASSWORD", "-alias", alias,
    ], text=True, env=dict(os.environ, TESTAMENT_SIGNING_PASSWORD=password))
    return [next(line.split(":", 1)[1].strip() for line in output.splitlines()
                 if line.strip().startswith(f"{algorithm}:")) for algorithm in ("SHA1", "SHA256")]


def association_fingerprints(association):
    return {normalized_fingerprint(fingerprint) for entry in association
            if entry["target"].get("package_name") == PACKAGE_NAME
            for fingerprint in entry["target"]["sha256_cert_fingerprints"]}


def production_signing_key(directory, debug_certificate):
    keystore = directory / "production.p12"
    password_file = directory / "keystore-password"
    if not keystore.exists():
        existing = association_fingerprints(json.loads(ASSOCIATION_PATH.read_text()))
        if existing - {normalized_fingerprint(debug_certificate)}:
            raise RuntimeError("Restore the existing production keystore instead of generating another signing key.")
        if not password_file.exists():
            write_state(password_file, secrets.token_urlsafe(32))
        with tempfile.TemporaryDirectory(dir=directory) as temporary_directory:
            temporary_keystore = Path(temporary_directory) / keystore.name
            subprocess.run([
                "keytool", "-genkeypair", "-storetype", "PKCS12", "-keystore", temporary_keystore,
                "-storepass:env", "TESTAMENT_SIGNING_PASSWORD", "-alias", SIGNING_KEY_ALIAS,
                "-keyalg", "RSA", "-keysize", "3072", "-validity", "10000", "-dname", "CN=Testament Production",
            ], check=True, env=dict(os.environ, TESTAMENT_SIGNING_PASSWORD=password_file.read_text().strip()))
            temporary_keystore.chmod(0o600)
            temporary_keystore.replace(keystore)
    password = password_file.read_text().strip()
    return keystore, password, read_fingerprints(keystore, password, SIGNING_KEY_ALIAS)


def authorize_drive(client, account_email):
    state = secrets.token_urlsafe(32)
    verifier = secrets.token_urlsafe(64)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
    authorization = {}

    class Callback(BaseHTTPRequestHandler):
        def do_GET(self):
            path = urlsplit(self.path)
            values = parse_qs(path.query)
            if path.path != "/oauth2" or values.get("state") != [state]:
                self.send_error(400, "Unexpected OAuth response")
                return
            authorization.update({key: value[0] for key, value in values.items()})
            self.send_response(200)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.end_headers()
            self.wfile.write(b"Testament received the authorization response. Return to the setup terminal.")

        def log_message(self, _format, *_arguments):
            pass

    with HTTPServer(("127.0.0.1", 0), Callback) as server:
        server.timeout = 1
        redirect_uri = f"http://127.0.0.1:{server.server_port}/oauth2"
        authorization_url = "https://accounts.google.com/o/oauth2/v2/auth?" + urlencode({
            "client_id": client["client_id"], "response_type": "code", "redirect_uri": redirect_uri,
            "state": state, "code_challenge": challenge, "code_challenge_method": "S256",
            "scope": DRIVE_FILE_SCOPE, "access_type": "offline", "prompt": "consent",
            "login_hint": account_email,
        })
        print(f"Authorize Testament's Drive uploader in your browser:\n{authorization_url}", flush=True)
        webbrowser.open(authorization_url)
        deadline = time.monotonic() + 300
        while not authorization and time.monotonic() < deadline:
            server.handle_request()
    if "code" not in authorization:
        raise RuntimeError("Google Drive authorization did not complete.")
    response = exchange_token(
        grant_type="authorization_code", code=authorization["code"], code_verifier=verifier,
        redirect_uri=redirect_uri, client_id=client["client_id"], client_secret=client["client_secret"],
    )
    if DRIVE_FILE_SCOPE not in response.get("scope", "").split() or not response.get("refresh_token"):
        raise RuntimeError("Google did not grant offline access to Drive files created by Testament's uploader.")
    return {"client_id": client["client_id"], "client_secret": client["client_secret"],
            "refresh_token": response["refresh_token"]}


def drive_credentials(directory, client_file, account_email):
    credentials_file = directory / "drive-authorization.json"
    client = json.loads(client_file.read_text()).get("installed") if client_file else None
    if client_file and not client:
        raise RuntimeError("Download a Google OAuth client JSON for a Desktop app.")
    saved = json.loads(credentials_file.read_text()) if credentials_file.exists() else {}
    if saved and client and saved["client_id"] != client["client_id"]:
        raise RuntimeError("Use the OAuth client that owns the existing Testament release folder.")
    client = client or saved
    if not client:
        raise RuntimeError("Pass --google-oauth-client with the downloaded Desktop OAuth client JSON.")

    authorization = saved if saved.get("account_email", "").casefold() == account_email.casefold() else None
    if authorization:
        try:
            token = access_token(authorization)
        except ReleaseApiError as exception:
            if exception.status not in (400, 401):
                raise
            authorization = None
    if authorization is None:
        authorization = authorize_drive(client, account_email)
        token = access_token(authorization)

    account = drive_request(token, "about", parameters={"fields": "user(emailAddress)"}).get("user", {})
    if (account.get("emailAddress") or "").casefold() != account_email.casefold():
        raise RuntimeError(f"Google Drive authorized a different account. Sign in as {account_email} and try again.")
    if authorization is not saved:
        write_state(credentials_file, json.dumps(dict(authorization, account_email=account_email)))
    folder = release_folder(token)
    share_release_folder(token, folder["id"])
    publishing_credentials = {key: authorization[key] for key in ("client_id", "client_secret", "refresh_token")}
    publishing_credentials["folder_id"] = folder["id"]
    return publishing_credentials, folder.get("webViewLink", f"https://drive.google.com/drive/folders/{folder['id']}")


def github_secret_environment():
    endpoint = f"repos/{GITHUB_REPOSITORY}/actions/secrets/public-key"
    command = ["gh", "api", "--hostname", "github.com", endpoint]
    environment = dict(os.environ, GH_DEBUG="", GH_PROMPT_DISABLED="1")
    if subprocess.run(command, env=environment, capture_output=True).returncode == 0:
        return environment
    if not sys.stdin.isatty():
        raise RuntimeError("Run setup in a terminal to enter the GitHub Secrets token at a masked prompt.")
    token = getpass(f"Fine-grained GitHub token for {GITHUB_REPOSITORY} with Secrets write (hidden): ")
    if not token.startswith("github_pat_"):
        raise RuntimeError("Provide a fine-grained repository token with Secrets read and write.")
    environment["GH_TOKEN"] = token
    if subprocess.run(command, env=environment, capture_output=True).returncode:
        raise RuntimeError("GitHub denied access to the Testament Actions secret key.")
    return environment


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    stages = parser.add_mutually_exclusive_group()
    stages.add_argument("--prepare-only", action="store_true", help="Create or inspect the local production key.")
    stages.add_argument("--register-firebase", action="store_true",
                        help="Register the production key fingerprints while keeping the existing live App Links association.")
    parser.add_argument("--google-oauth-client", type=Path, help="Desktop app client JSON on the first setup run.")
    parser.add_argument("--drive-account", help="Google account that will own the release folder, saved locally.")
    parser.add_argument("--data-directory", type=Path, default=DEFAULT_DATA_DIRECTORY, help="Private key and OAuth storage.")
    arguments = parser.parse_args()

    directory = arguments.data_directory.expanduser().resolve()
    if directory.is_relative_to(REPOSITORY_ROOT):
        parser.error("Store the production keystore and credentials outside the repository.")
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    if directory.stat().st_mode & 0o077:
        parser.error("Production key storage must be private to your user (mode 0700).")
    account_file = directory / "drive-account"
    account_email = arguments.drive_account.strip() if arguments.drive_account else None
    if arguments.drive_account is not None:
        if "@" not in account_email or any(character.isspace() for character in account_email):
            parser.error("--drive-account must be a Google account email address.")
        write_state(account_file, account_email + "\n")
    elif account_file.exists():
        account_email = account_file.read_text().strip()
    debug_certificate = read_fingerprints(REPOSITORY_ROOT / "config/debug.keystore", "android", "androiddebugkey")[1]
    keystore, password, fingerprints = production_signing_key(directory, debug_certificate)
    print(f"Production keystore: {keystore}\nProduction SHA-256: {fingerprints[1]}", flush=True)
    if arguments.prepare_only:
        return

    firebase_setup = runpy.run_path(str(REPOSITORY_ROOT / "scripts/firebase/setup.py"))
    if arguments.register_firebase:
        firebase_setup["main"](signing_fingerprints=fingerprints, register_only=True)
        print("The production signing fingerprints are registered with Firebase.", flush=True)
        return

    if not account_email:
        parser.error("Pass --drive-account with the Google account that should own the release folder.")
    if not arguments.google_oauth_client and not (directory / "drive-authorization.json").exists():
        parser.error("Pass --google-oauth-client with the downloaded Desktop OAuth client JSON.")
    if arguments.google_oauth_client:
        arguments.google_oauth_client = arguments.google_oauth_client.expanduser().resolve()
        if not arguments.google_oauth_client.is_file() or arguments.google_oauth_client.is_relative_to(REPOSITORY_ROOT):
            parser.error("Pass a Desktop OAuth client JSON file stored outside the repository.")

    github_environment = github_secret_environment()
    configuration = json.loads((REPOSITORY_ROOT / "firebase/.firebaserc").read_text())
    project_identifier = configuration["projects"]["default"]
    association_url = f"https://{project_identifier}.firebaseapp.com/.well-known/assetlinks.json"
    allowed = {normalized_fingerprint(debug_certificate), normalized_fingerprint(fingerprints[1])}
    try:
        hosted_association = request_json(association_url)
    except ReleaseApiError as exception:
        if exception.status != 404:
            raise
        hosted_association = []
    if association_fingerprints(hosted_association) - allowed:
        raise RuntimeError("Firebase Hosting already trusts another signing key. Restore that production keystore first.")

    drive, folder_link = drive_credentials(directory, arguments.google_oauth_client, account_email)
    credentials = {"keystore_base64": base64.b64encode(keystore.read_bytes()).decode(), "keystore_password": password,
                   "signing_certificate_sha256": fingerprints[1], "drive": drive}
    subprocess.run(["gh", "secret", "set", RELEASE_SECRET_NAME, "--repo", GITHUB_REPOSITORY],
                   input=json.dumps(credentials), text=True, env=github_environment, check=True)

    association = [{"relation": ["delegate_permission/common.handle_all_urls"],
                    "target": {"namespace": "android_app", "package_name": PACKAGE_NAME,
                               "sha256_cert_fingerprints": [fingerprints[1]]}}]
    write_state(ASSOCIATION_PATH, json.dumps(association, indent=2) + "\n", permissions=0o644)
    firebase_setup["main"](signing_fingerprints=fingerprints)
    print(f"Public release folder: {folder_link}\nCommit the updated assetlinks.json with the release workflow.", flush=True)


if __name__ == "__main__":
    main()
