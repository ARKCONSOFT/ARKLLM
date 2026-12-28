#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ARK_KEYSTORE:?Set ARK_KEYSTORE to a private PKCS#12 release keystore}"
: "${ARK_KEYPASS_FILE:?Set ARK_KEYPASS_FILE to a private local file containing the password}"
: "${ANDROID_HOME:?Set ANDROID_HOME}"
apksigner="$ANDROID_HOME/build-tools/36.0.0/apksigner"
unsigned="build/ARK-ONE-5.3.3-unsigned.apk"
output="build/ARK-ONE-5.3.3.apk"
test -f "$unsigned"
test -f "$ARK_KEYSTORE"
test -f "$ARK_KEYPASS_FILE"
"$apksigner" sign --ks "$ARK_KEYSTORE" --ks-pass "file:$ARK_KEYPASS_FILE" --out "$output" "$unsigned"
cert=$("$apksigner" verify --print-certs "$output")
printf '%s\n' "$cert"
expected="fffed48b5404e0fa543a7abf0f2735fdc2cbad031e1e671b797efdcf9528ec52"
actual=$(printf '%s\n' "$cert" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | tr '[:upper:]' '[:lower:]')
if [[ "$actual" != "$expected" ]]; then
    rm -f "$output" "$output.idsig"
    echo "Signing certificate does not match the chosen release certificate. No upgrade APK produced." >&2
    exit 1
fi
"$apksigner" verify --verbose "$output"
echo "Verified release certificate. Signed APK: $output"

