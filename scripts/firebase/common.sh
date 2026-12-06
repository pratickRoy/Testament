#!/bin/bash
# Shared settings and helpers for the Firebase scripts. Sourced, not run.

# --- CONFIGURATION ---
PROJECT_ID="testament-f6532"
PACKAGE_NAME="com.tbd.testament"
APP_DISPLAY_NAME="Testament Android App"
DOMAIN="$PROJECT_ID.firebaseapp.com"

# Shared debug keystore (app/build.gradle.kts signs debug builds with it)
KEYSTORE_PATH="config/debug.keystore"
KEYSTORE_PASS="android"
KEY_ALIAS="androiddebugkey"

HOSTING_DIR="firebase"
PUBLIC_DIR="$HOSTING_DIR/public"
ASSETLINKS_PATH="$PUBLIC_DIR/.well-known/assetlinks.json"
ASSETLINKS_URL="https://$DOMAIN/.well-known/assetlinks.json"

# --- OUTPUT ---
log_step()    { echo; echo "▶ $*"; }
log_ok()      { echo "  ✅ $*"; }
log_warn()    { echo "  ⚠️  $*"; }
log_info()    { echo "  ℹ️  $*"; }
fail()        { echo "  ❌ $*" >&2; exit 1; }

# --- HELPERS ---
cd_to_repo_root() {
    cd "$(dirname "${BASH_SOURCE[0]}")/../.."
}

require_command() {
    command -v "$1" >/dev/null 2>&1 || fail "'$1' is not installed. $2"
}

# Sets FIREBASE to the installed CLI, or to npx when it isn't installed
resolve_firebase_cli() {
    if command -v firebase >/dev/null 2>&1; then
        FIREBASE=(firebase)
    else
        require_command npx "Install Node.js, or install the CLI: npm install -g firebase-tools"
        FIREBASE=(npx --yes firebase-tools)
    fi
}

ensure_logged_in_to_firebase() {
    log_step "Checking Firebase login"
    "${FIREBASE[@]}" login   # does nothing if already logged in
}

# Prints the fingerprint of the given type (SHA1 or SHA256) from the shared keystore
read_keystore_fingerprint() {
    local type="$1"
    keytool -list -v -keystore "$KEYSTORE_PATH" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" \
        | grep "$type:" | awk '{print $2}'
}

ensure_keystore_exists() {
    [ -f "$KEYSTORE_PATH" ] || fail "Keystore not found at $KEYSTORE_PATH"
}

# Prints a value from JSON on stdin using a Python expression on `data`
read_json() {
    python3 -I -c "import json,sys; data=json.load(sys.stdin); print($1)"
}

# "AB:CD:..." and "abcd..." compare equal
normalize_fingerprint() {
    echo "$1" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]'
}

read_domain_verification_state() {
    adb shell pm get-app-links "$PACKAGE_NAME" </dev/null \
        | tr -d '\r' \
        | awk -v domain="$DOMAIN:" '$1 == domain { print $2 }'
}
