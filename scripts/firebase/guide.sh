#!/bin/bash
# Menu that explains the Firebase setup scripts and runs them.
#
# Usage: scripts/firebase/guide.sh
set -euo pipefail
source "$(dirname "$0")/common.sh"

SCRIPTS_DIR="scripts/firebase"

main() {
    cd_to_repo_root
    print_header
    while true; do
        print_menu
        read_menu_choice
        handle_menu_choice
    done
}

print_header() {
    echo "Firebase setup for $PACKAGE_NAME (project $PROJECT_ID)"
}

print_menu() {
    cat <<EOF

────────────────────────────────────────────────────────────
  1) Register the app and its fingerprints with Firebase
  2) Publish assetlinks.json so email links open the app
  3) Check status (fingerprints file, live URL, device)
  4) Which step do I need?
  q) Quit
────────────────────────────────────────────────────────────
EOF
}

read_menu_choice() {
    read -rp "Choose: " CHOICE || exit 0   # exit on Ctrl-D
}

handle_menu_choice() {
    case "$CHOICE" in
        1) explain_and_run_register_app ;;
        2) explain_and_run_deploy_hosting ;;
        3) check_app_links_status ;;
        4) explain_when_to_run_each_step ;;
        q|Q) exit 0 ;;
        *) echo "Pick 1-4 or q." ;;
    esac
}

explain_and_run_register_app() {
    cat <<EOF

register-app.sh
  What:  Adds $PACKAGE_NAME to Firebase project $PROJECT_ID (if missing) and
         adds the SHA-1 and SHA-256 of $KEYSTORE_PATH to it.
  Why:   Firebase only trusts requests from apps whose fingerprints it knows
         (phone sign-in needs this).
  When:  First-time setup, or after changing the debug keystore.
         Safe to rerun: existing app and fingerprints are skipped.
  Args:  none
  Needs: Firebase login (opens a browser the first time)
EOF
    if confirm "Run it now?"; then
        run_script register-app.sh
    fi
}

explain_and_run_deploy_hosting() {
    cat <<EOF

deploy-hosting.sh
  What:  Writes $HOSTING_DIR/ (Hosting config + assetlinks.json) and deploys it,
         so $ASSETLINKS_URL is live.
         Then asks a connected device to re-verify the domain.
  Why:   Android only opens https://$DOMAIN links in the app
         after it finds the app's fingerprint in that file.
  When:  First-time setup, and whenever you add a signing key
         (release key, Play App Signing). Safe to rerun.
  Args:  --skip-deploy           only write the files, don't deploy
         EXTRA_SHA256="AA:..,BB:.."  (env) extra fingerprints to include
  Needs: Firebase login (unless --skip-deploy)
EOF
    confirm "Run it now?" || return 0

    local args=() extra=""
    confirm "Only write the files (skip deploy)?" && args+=(--skip-deploy)
    read -rp "Extra SHA-256 fingerprints, comma-separated (Enter for none): " extra || true
    EXTRA_SHA256="$extra" run_script deploy-hosting.sh "${args[@]}"
}

check_app_links_status() {
    echo
    print_local_assetlinks_status
    print_live_assetlinks_status
    print_device_verification_status
}

print_local_assetlinks_status() {
    if [ -f "$ASSETLINKS_PATH" ]; then
        log_ok "Local file: $ASSETLINKS_PATH"
    else
        log_warn "Local file missing: run step 2"
    fi
}

print_live_assetlinks_status() {
    local status
    status=$(curl -s --max-time 10 -o /dev/null -w "%{http_code}" "$ASSETLINKS_URL") || status="no connection"
    if [ "$status" = "200" ]; then
        log_ok "Live URL: $ASSETLINKS_URL (200)"
    else
        log_warn "Live URL returned $status: run step 2"
    fi
}

print_device_verification_status() {
    if ! command -v adb >/dev/null 2>&1 || ! adb get-state >/dev/null 2>&1 </dev/null; then
        log_info "Device: none connected"
        return
    fi
    if ! adb shell pm path "$PACKAGE_NAME" >/dev/null 2>&1 </dev/null; then
        log_info "Device: app not installed"
        return
    fi

    local state
    if ! state=$(read_domain_verification_state); then
        log_warn "Device: could not read App Links status"
        return
    fi
    if [ "$state" = "verified" ]; then
        log_ok "Device: $DOMAIN verified"
    else
        log_warn "Device: $DOMAIN is '${state:-unknown}' (1024 = not verified). Run step 2."
    fi
}

explain_when_to_run_each_step() {
    cat <<EOF

  New project or new machine setup ........ 1, then 2
  Email link opens the browser, not app ... 3 to see why, then 2
  Phone sign-in fails (app not authorized)  1
  Added a release / Play signing key ...... 1 (or add it in the Console),
                                            then 2 with EXTRA_SHA256
  Changed package name or project ......... edit $SCRIPTS_DIR/common.sh, then 1 and 2
EOF
}

# --- HELPERS ---

confirm() {
    local answer
    read -rp "$1 [y/N] " answer || return 1
    [[ "$answer" =~ ^[Yy]$ ]]
}

# Runs a sibling script; a failure returns to the menu instead of quitting
run_script() {
    local script="$1"; shift
    echo
    if "$SCRIPTS_DIR/$script" "$@"; then
        echo; log_ok "$script finished"
    else
        echo; log_warn "$script failed (see above)"
    fi
}

main "$@"
