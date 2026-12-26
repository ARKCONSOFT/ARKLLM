#!/usr/bin/env bash
# Build only the disposable self-targeted instrumentation APK. Does not touch
# the production application ID, manifest, release key, version or build script.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_HOME:?Set ANDROID_HOME to Android platform 36 and build-tools 36.0.0}"
sdk="$ANDROID_HOME/build-tools/36.0.0"
android="$ANDROID_HOME/platforms/android-36/android.jar"
root="$PWD"
base="$root/build"
out="$base/vault-device-test"
src="$root/app/src/main/java/dev/arkcon/llm"
test -f "$base/compiler.jar" && test -f "$base/r8.jar" || {
    echo "Run the normal build once to stage public compiler dependencies."; exit 1;
}
mkdir -p "$out/dex"
rm -f "$out/dex/"*.dex
stdlib=$(find -L "$base/deps" -name 'kotlin-stdlib-*.jar' -print -quit)
gson=$(find -L "$base/deps" -name 'gson-*.jar' -print -quit)
test -n "$stdlib" && test -n "$gson"
java -cp "$base/compiler.jar:$base/deps/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 \
    -cp "$android:$stdlib:$gson" "$src/Vault.kt" "$src/VaultCore.kt" "$src/Memory.kt" tests/android-vault/VaultDeviceTest.kt -d "$out/code.jar"
java -cp "$base/r8.jar" com.android.tools.r8.D8 --min-api 31 --lib "$android" --output "$out/dex" "$out/code.jar" "$stdlib" "$gson"
rm -f "$out/raw.apk" "$out/aligned.apk" "$out/ark-vault-device-test.apk"
"$sdk/aapt2" link -I "$android" --manifest tests/android-vault/AndroidManifest.xml --min-sdk-version 31 --target-sdk-version 36 --version-code 1 --version-name 1 -o "$out/raw.apk"
(cd "$out/dex" && zip -q "$out/raw.apk" classes*.dex)
"$sdk/zipalign" -f -p 4 "$out/raw.apk" "$out/aligned.apk"
# Disposable test identity only. This is NOT the ARK release signing key.
test -f "$out/disposable-test.p12" || keytool -genkeypair -keystore "$out/disposable-test.p12" -storetype PKCS12 -alias test -storepass changeit -keypass changeit -keyalg RSA -keysize 2048 -validity 365 -dname "CN=ARK Vault Disposable Test"
"$sdk/apksigner" sign --ks "$out/disposable-test.p12" --ks-key-alias test --ks-pass pass:changeit --key-pass pass:changeit --out "$out/ark-vault-device-test.apk" "$out/aligned.apk"
"$sdk/apksigner" verify "$out/ark-vault-device-test.apk"
echo "$out/ark-vault-device-test.apk"
