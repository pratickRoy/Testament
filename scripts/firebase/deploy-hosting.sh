#!/bin/bash
# Publishes /.well-known/assetlinks.json on Firebase Hosting so Android opens
# email sign-in links (https://<project>.firebaseapp.com/__/auth/links) in the app.
#
# Safe to rerun: it rebuilds the hosting files from the keystore and deploys again.
# Run it whenever a signing key, the package name or the project changes.
# Sign in to the Firebase CLI before deploying.
#
# Usage:
#   scripts/firebase/deploy-hosting.sh               # generate, deploy, verify
#   scripts/firebase/deploy-hosting.sh --skip-deploy # only generate the files
#
# Extra fingerprints (e.g. release / Play App Signing), comma-separated:
#   EXTRA_SHA256="AA:BB:...,CC:DD:..." scripts/firebase/deploy-hosting.sh
set -euo pipefail
source "$(dirname "$0")/common.sh"

main() {
    parse_arguments "$@"
    cd_to_repo_root
    check_required_tools
    ensure_keystore_exists
    collect_sha256_fingerprints
    write_hosting_config
    write_assetlinks_file
    write_index_page_if_missing

    if [ "$SKIP_DEPLOY" = true ]; then
        log_step "Skipping deploy (--skip-deploy). Files are in $HOSTING_DIR/"
        return
    fi

    resolve_firebase_cli
    deploy_hosting
    wait_until_assetlinks_is_live
    reverify_app_links_on_connected_device
}

# What: Reads the command-line flags and sets SKIP_DEPLOY.
#
# Why:  --skip-deploy lets you create and inspect the hosting files without
#       logging in to Firebase or changing what's live. Unknown flags stop the
#       script, so a typo (e.g. --skip-deplyo) doesn't silently trigger a real
#       deploy.
#
# How:  Loops over every argument; --skip-deploy sets the flag, anything else
#       fails with the list of supported flags.
parse_arguments() {
    SKIP_DEPLOY=false
    for arg in "$@"; do
        case "$arg" in
            --skip-deploy) SKIP_DEPLOY=true ;;
            *) fail "Unknown argument: $arg (supported: --skip-deploy)" ;;
        esac
    done
}

# What: Checks that the tools this script calls directly are installed.
#
# Why:  Without this, a missing tool shows up halfway through as a cryptic
#       "command not found", possibly after files were already rewritten.
#       keytool reads the fingerprint; curl checks the deployed file.
#       The Firebase CLI and adb are checked later, only when they're needed.
#
# How:  Calls require_command (common.sh) for each tool, which exits with an
#       install hint if the tool isn't on the PATH.
check_required_tools() {
    require_command keytool "It ships with the JDK (Android Studio includes one)."
    require_command curl "It's used to check the deployed file."
}

# What: Builds the list of SHA-256 fingerprints that may open links on the
#       domain, and stores it in FINGERPRINTS_JSON as JSON strings
#       ("AA:..", "BB:..") ready to drop into assetlinks.json.
#
# Why:  Android only trusts the app for the domain if the SHA-256 of the key
#       that signed the installed APK is in assetlinks.json. Debug builds are
#       signed with the shared config/debug.keystore, so its fingerprint is
#       always included. Release builds (your own key, or Google's key with
#       Play App Signing) have different fingerprints, so those can be added
#       through EXTRA_SHA256; otherwise links would only open debug builds.
#
# How:  Reads the debug fingerprint from the keystore with keytool
#       (read_keystore_fingerprint in common.sh) and fails if it's empty.
#       Then splits EXTRA_SHA256 on commas, strips whitespace, skips empty
#       entries and appends each one, quoted, to the list.
collect_sha256_fingerprints() {
    log_step "Collecting SHA-256 fingerprints"
    local debug_sha
    debug_sha=$(read_keystore_fingerprint SHA256)
    [ -n "$debug_sha" ] || fail "Could not read the SHA-256 fingerprint"
    log_ok "Debug: $debug_sha"
    FINGERPRINTS_JSON="\"$debug_sha\""

    local extras sha
    IFS=',' read -ra extras <<< "${EXTRA_SHA256:-}"
    for sha in "${extras[@]}"; do
        sha=$(echo "$sha" | tr -d '[:space:]')
        [ -n "$sha" ] || continue
        FINGERPRINTS_JSON="$FINGERPRINTS_JSON, \"$sha\""
        log_ok "Extra: $sha"
    done
}

# What: Writes firebase/firebase.json (what to upload and how to serve it) and
#       firebase/.firebaserc (which project to deploy to).
#
# Why:  These are the files `firebase init hosting` would create, but that
#       command is interactive and can't be rerun unattended. Writing them here
#       also fixes two things init gets wrong for this use:
#         - init adds an ignore rule "**/.*" that skips every dot-folder, so
#           .well-known/assetlinks.json would never be uploaded. It's left out.
#         - Android requires assetlinks.json to be served as application/json,
#           so a header rule forces that content type.
#       .firebaserc lets `firebase deploy` find testament-f6532 without asking.
#
# How:  Creates the folder if needed and overwrites both files from heredocs,
#       filling in PROJECT_ID from common.sh. "public": "public" points Hosting
#       at firebase/public/ (relative to firebase.json).
write_hosting_config() {
    log_step "Writing $HOSTING_DIR/firebase.json and .firebaserc"
    mkdir -p "$HOSTING_DIR"

    cat > "$HOSTING_DIR/firebase.json" <<EOF
{
  "hosting": {
    "public": "public",
    "ignore": ["firebase.json", "**/node_modules/**"],
    "headers": [
      {
        "source": "/.well-known/assetlinks.json",
        "headers": [{ "key": "Content-Type", "value": "application/json" }]
      }
    ]
  }
}
EOF

    cat > "$HOSTING_DIR/.firebaserc" <<EOF
{
  "projects": {
    "default": "$PROJECT_ID"
  }
}
EOF
    log_ok "Written"
}

# What: Writes firebase/public/.well-known/assetlinks.json, the Digital Asset
#       Links file that says "the app com.tbd.testament, signed with one of
#       these keys, may open links on this domain".
#
# Why:  This is the whole point of the script. The manifest's intent filter
#       (autoVerify="true") makes Android download
#       https://testament-f6532.firebaseapp.com/.well-known/assetlinks.json at
#       install time. If the package name and a fingerprint match the installed
#       APK, the domain is marked "verified" and tapping an email sign-in link
#       opens the app.
#
# How:  Creates .well-known/ if needed and overwrites the file from a heredoc
#       using Google's standard format: the handle_all_urls relation, the
#       package name from common.sh and the fingerprints from
#       collect_sha256_fingerprints. Rewritten on every run, so it always
#       matches the current keystore and EXTRA_SHA256.
write_assetlinks_file() {
    log_step "Writing $ASSETLINKS_PATH"
    mkdir -p "$(dirname "$ASSETLINKS_PATH")"

    cat > "$ASSETLINKS_PATH" <<EOF
[
  {
    "relation": ["delegate_permission/common.handle_all_urls"],
    "target": {
      "namespace": "android_app",
      "package_name": "$PACKAGE_NAME",
      "sha256_cert_fingerprints": [$FINGERPRINTS_JSON]
    }
  }
]
EOF
    log_ok "Written"
}

# What: Writes a simple firebase/public/index.html, only if there isn't one.
#
# Why:  The sign-in email's continue URL is the site root
#       (https://testament-f6532.firebaseapp.com). When a link is opened
#       somewhere the app can't handle it (a desktop, a phone without the app),
#       the browser ends up there. Without a page, Hosting shows its
#       "Site Not Found" screen; this replaces it with a short explanation.
#       It's only created once, so your own edits to the page are kept.
#
# How:  Returns early if the file exists; otherwise writes a minimal HTML page
#       from a heredoc. The heredoc is quoted ('EOF') so nothing in the HTML is
#       treated as a shell variable.
write_index_page_if_missing() {
    [ -f "$PUBLIC_DIR/index.html" ] && return

    log_step "Writing $PUBLIC_DIR/index.html"
    cat > "$PUBLIC_DIR/index.html" <<'EOF'
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Testament</title>
</head>
<body style="font-family: sans-serif; text-align: center; padding: 48px 16px;">
  <h1>Testament</h1>
  <p>Open this link on a phone with the Testament app installed.</p>
</body>
</html>
EOF
    log_ok "Written"
}

# What: Uploads firebase/public/ to Firebase Hosting, i.e. runs
#       `firebase deploy --only hosting`.
#
# Why:  The files only matter once they're served on the domain Android
#       checks. --only hosting makes sure nothing else in the project
#       (rules, functions) is touched, even if they're added later.
#       --project is a safeguard on top of .firebaserc, so it can never deploy
#       to whichever project the CLI last used.
#
# How:  Runs from the firebase/ folder (in a subshell, so the script's own
#       directory doesn't change) because the CLI looks for firebase.json in the
#       current directory. "${FIREBASE[@]}" is `firebase`, or
#       `npx --yes firebase-tools` when the CLI isn't installed
#       (resolve_firebase_cli in common.sh).
deploy_hosting() {
    log_step "Deploying hosting to $PROJECT_ID"
    (cd "$HOSTING_DIR" && "${FIREBASE[@]}" deploy --only hosting --project "$PROJECT_ID")
}

# What: Confirms that assetlinks.json is actually reachable on the domain
#       (HTTP 200) after the deploy.
#
# Why:  A successful deploy doesn't guarantee Android can fetch the file: it
#       could be missing from the upload (e.g. an ignore rule) or the new
#       version may take a moment to reach Firebase's CDN.
#
# How:  Requests the URL with curl up to 5 times, 3 seconds apart, keeping
#       only the status code. Stops at the first 200; fails with the last
#       status code if it never gets one.
wait_until_assetlinks_is_live() {
    log_step "Checking $ASSETLINKS_URL"
    local status=""
    for _ in 1 2 3 4 5; do
        status=$(curl -s --max-time 10 -o /dev/null -w "%{http_code}" "$ASSETLINKS_URL" || true)
        [ "$status" = "200" ] && break
        sleep 3
    done
    [ "$status" = "200" ] || fail "It returned $status"
    log_ok "Live"
}

# What: Makes a connected device/emulator check the domain again right away
#       and reports whether it's now verified.
#
# Why:  Android verifies the domain when the app is installed or updated. If
#       the app was installed before assetlinks.json existed, the device has
#       already recorded a failed verification. Re-verifying now lets you test
#       email links without reinstalling.
#
# How:  Skips (with a note) if no device with the app is connected. Otherwise
#       runs `pm verify-app-links --re-verify`, then polls
#       `pm get-app-links` up to 5 times, 2 seconds apart, until the domain
#       reads "verified". Warns instead of failing if it doesn't, since the
#       device may still be checking. Every adb call reads from /dev/null so it
#       can't swallow input meant for the guide menu.
reverify_app_links_on_connected_device() {
    log_step "Re-verifying $DOMAIN on a connected device"
    if ! is_app_installed_on_connected_device; then
        log_info "No device with the app installed. Android verifies on the next install."
        return
    fi

    if ! adb shell pm verify-app-links --re-verify "$PACKAGE_NAME" </dev/null; then
        log_warn "The connected device could not start App Links verification."
        return
    fi

    local state=""
    for _ in 1 2 3 4 5; do
        sleep 2
        if ! state=$(read_domain_verification_state); then
            log_warn "Could not read the connected device's App Links status."
            return
        fi
        [ "$state" = "verified" ] && break
    done

    if [ "$state" = "verified" ]; then
        log_ok "$DOMAIN: verified. Email links will open the app."
    else
        log_warn "$DOMAIN: ${state:-unknown}. Android may still be checking; run the guide's status check again."
    fi
}

# What: Returns success only if adb is installed, a device is connected and
#       com.tbd.testament is installed on it.
#
# Why:  Re-verifying is an optional extra. The deploy itself doesn't need a
#       device, so a missing device or app should skip that step, not fail the
#       script.
#
# How:  Chains three checks with &&: adb is on the PATH, `adb get-state`
#       succeeds (a device is attached), and `pm path` finds the package.
#       Output is discarded; only the exit code matters.
is_app_installed_on_connected_device() {
    command -v adb >/dev/null 2>&1 \
        && adb get-state >/dev/null 2>&1 </dev/null \
        && adb shell pm path "$PACKAGE_NAME" >/dev/null 2>&1 </dev/null
}

main "$@"
