#!/bin/bash
set -e

# --- CONFIGURATION ---
PROJECT_ID="testament-f6532"
PACKAGE_NAME="com.tbd.testament"
APP_DISPLAY_NAME="Testament Android App"

# Location of the shared debug.keystore
KEYSTORE_PATH="config/debug.keystore"
KEYSTORE_PASS="android"
KEY_ALIAS="androiddebugkey"

echo "🔑 Extracting SHA keys from shared keystore ($KEYSTORE_PATH)..."

if [ ! -f "$KEYSTORE_PATH" ]; then
    echo "❌ Error: Keystore file not found at $KEYSTORE_PATH"
    echo "Please ensure you have placed your shared debug.keystore in the config/ directory."
    exit 1
fi

# Extract SHA-1 and SHA-256 fingerprints automatically using keytool
SHA_1_HASH=$(keytool -list -v -keystore "$KEYSTORE_PATH" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" | grep "SHA1:" | awk '{print $2}')
SHA_256_HASH=$(keytool -list -v -keystore "$KEYSTORE_PATH" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" | grep "SHA256:" | awk '{print $2}')

echo "✅ Extracted SHA-1: $SHA_1_HASH"
echo "✅ Extracted SHA-256: $SHA_256_HASH"

echo "📱 Registering Android app in Firebase project: $PROJECT_ID..."

# Create the app
CREATE_OUTPUT=$(firebase apps:create ANDROID "$APP_DISPLAY_NAME" --package-name "$PACKAGE_NAME" --project "$PROJECT_ID")

# Extract App ID (Format: 1:PROJECT_NUMBER:android:HASH)
APP_ID=$(echo "$CREATE_OUTPUT" | grep -oE "1:[0-9]+:android:[a-f0-9]+")

if [ -z "$APP_ID" ]; then
    echo "⚠️  Could not automatically extract App ID. The app may already be registered."
else
    echo "✅ Registered app successfully. App ID: $APP_ID"

    # Automatically link the extracted SHA keys
    if [ -n "$SHA_1_HASH" ]; then
        echo "🔗 Linking SHA-1 fingerprint..."
        firebase apps:android:sha:create "$APP_ID" "$SHA_1_HASH" --project "$PROJECT_ID"
    fi

    if [ -n "$SHA_256_HASH" ]; then
        echo "🔗 Linking SHA-256 fingerprint..."
        firebase apps:android:sha:create "$APP_ID" "$SHA_256_HASH" --project "$PROJECT_ID"
    fi
    echo "🎉 Shared SHA keys successfully linked!"
fi
