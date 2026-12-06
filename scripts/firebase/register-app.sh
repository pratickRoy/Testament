#!/bin/bash
# Registers the Android app in the Firebase project and adds the debug keystore's
# SHA-1 and SHA-256 fingerprints to it (Console → Project settings → Your apps).
#
# Firebase uses the app's package and signing fingerprints for Android email links.
# Safe to rerun: an existing app is reused and existing fingerprints are skipped.
# Sign in to the Firebase CLI before running this script.
#
# Usage: scripts/firebase/register-app.sh
set -euo pipefail
source "$(dirname "$0")/common.sh"

main() {
    cd_to_repo_root
    check_required_tools
    ensure_keystore_exists
    read_debug_fingerprints
    resolve_firebase_cli
    find_or_create_android_app
    add_missing_fingerprints_to_app
    print_next_steps
}

check_required_tools() {
    require_command keytool "It ships with the JDK (Android Studio includes one)."
    require_command python3 "It's used to read the Firebase CLI's JSON output."
}

read_debug_fingerprints() {
    log_step "Reading fingerprints from $KEYSTORE_PATH"
    SHA1=$(read_keystore_fingerprint SHA1)
    SHA256=$(read_keystore_fingerprint SHA256)
    [ -n "$SHA1" ] && [ -n "$SHA256" ] || fail "Could not read fingerprints from the keystore"
    log_ok "SHA-1:   $SHA1"
    log_ok "SHA-256: $SHA256"
}

# Sets APP_ID and APP_WAS_CREATED
find_or_create_android_app() {
    log_step "Looking for $PACKAGE_NAME in project $PROJECT_ID"
    APP_WAS_CREATED=false
    APP_ID=$(find_existing_app_id)

    if [ -n "$APP_ID" ]; then
        log_ok "Already registered: $APP_ID"
        return
    fi

    log_info "Not registered yet, creating it"
    APP_ID=$("${FIREBASE[@]}" apps:create ANDROID "$APP_DISPLAY_NAME" \
        --package-name "$PACKAGE_NAME" --project "$PROJECT_ID" --json \
        | read_json 'data["result"]["appId"]')
    [ -n "$APP_ID" ] || fail "Firebase didn't return an App ID"
    APP_WAS_CREATED=true
    log_ok "Created: $APP_ID"
}

find_existing_app_id() {
    "${FIREBASE[@]}" apps:list ANDROID --project "$PROJECT_ID" --json \
        | read_json "next((a['appId'] for a in data.get('result', []) if a.get('packageName') == '$PACKAGE_NAME'), '')"
}

add_missing_fingerprints_to_app() {
    log_step "Adding fingerprints to $APP_ID"
    local existing
    existing=$(list_fingerprints_on_app)

    for sha in "$SHA1" "$SHA256"; do
        if grep -qx "$(normalize_fingerprint "$sha")" <<< "$existing"; then
            log_ok "Already added: $sha"
        else
            "${FIREBASE[@]}" apps:android:sha:create "$APP_ID" "$sha" --project "$PROJECT_ID" >/dev/null
            log_ok "Added: $sha"
        fi
    done
}

# One normalized fingerprint per line
list_fingerprints_on_app() {
    "${FIREBASE[@]}" apps:android:sha:list "$APP_ID" --project "$PROJECT_ID" --json \
        | read_json "'\n'.join(s['shaHash'] for s in data.get('result', []))" \
        | while read -r sha; do normalize_fingerprint "$sha"; echo; done
}

print_next_steps() {
    log_step "Done"
    if [ "$APP_WAS_CREATED" = true ]; then
        log_info "New app: download its config and replace app/google-services.json:"
        log_info "  ${FIREBASE[*]} apps:sdkconfig ANDROID $APP_ID --project $PROJECT_ID"
    fi
    log_info "For email links to open the app, also run scripts/firebase/deploy-hosting.sh"
}

main "$@"
