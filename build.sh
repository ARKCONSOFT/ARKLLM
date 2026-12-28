#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
if [[ -z "${ANDROID_HOME:-}" ]]; then
    echo "Android SDK required. Set ANDROID_HOME to an SDK containing platform 36 and Build Tools 36.0.0." >&2
    exit 2
fi
export PATH="$ANDROID_HOME/build-tools/36.0.0:$PATH"
android="$ANDROID_HOME/platforms/android-36/android.jar"
test -f "$android" && command -v aapt2 >/dev/null && command -v zipalign >/dev/null || {
    echo "Install Android platform 36 and Build Tools 36.0.0." >&2
    exit 2
}
mkdir -p build
if [[ "${ARK_SKIP_NATIVE:-0}" != 1 ]]; then
    bash build-native.sh
fi
cd build
mkdir -p deps
rm -rf dex bundle
mkdir -p dex bundle/lib/arm64-v8a
google=https://dl.google.com/dl/android/maven2
central=https://repo.maven.apache.org/maven2
fetch() {
    if [ ! -s "$2" ]; then
        curl -fsSL --retry 3 "$1" -o "$2.tmp"
        mv "$2.tmp" "$2"
    fi
}
for spec in org/jetbrains/kotlin/kotlin-{stdlib,reflect,compiler-embeddable}/2.4.0 org/jetbrains/kotlinx/kotlinx-coroutines-{android,core-jvm}/1.11.0 com/google/code/gson/gson/2.14.0 org/jetbrains/annotations/24.1.0; do
    name=$(basename "$(dirname "$spec")")-${spec##*/}.jar
    out=deps/$name
    if [[ $name == kotlin-compiler* ]]; then out=compiler.jar; fi
    fetch "$central/$spec/$name" "$out"
done
fetch "$google/com/android/tools/r8/9.6.3/r8-9.6.3.jar" r8.jar
fetch "$google/com/google/ai/edge/litertlm/litertlm-android/0.21.0/litertlm-android-0.21.0.aar" ai.aar
for name in litert-ynnpack litert-gpu litert-api; do
    fetch "$google/com/google/ai/edge/litert/$name/2.5.0/$name-2.5.0.aar" "$name.aar"
done
for name in ai litert-ynnpack litert-gpu litert-api; do
    unzip -jo "$name.aar" 'jni/arm64-v8a/*' -d bundle/lib/arm64-v8a
    unzip -p "$name.aar" classes.jar >deps/$name.jar
    unzip -p "$name.aar" LICENSE >bundle/$name-LICENSE
    unzip -p "$name.aar" THIRD_PARTY_NOTICE.txt >bundle/$name-NOTICE
done
for i in deps/*.jar; do
    unzip -qo "$i" 'META-INF/services/*' '*.kotlin_builtins' -d bundle 2>/dev/null || true
done
java -cp 'compiler.jar:deps/*' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -cp "$android:$(echo deps/*.jar|tr ' ' ':')" ../app/src/main/java -d code.jar
# This standalone build does not have AGP to collect AAR consumer rules.
r8_config=(--pg-conf ../r8-rules.pro)
for name in ai litert-ynnpack litert-gpu litert-api; do
    if unzip -Z1 "$name.aar" | grep -qx proguard.txt; then
        unzip -p "$name.aar" proguard.txt > "$name.pro"
        r8_config+=(--pg-conf "$name.pro")
    fi
done
mkdir -p symbols
java -Xmx3g -cp r8.jar com.android.tools.r8.R8 --release --min-api 31 \
    --lib "$android" --output dex --pg-map-output symbols/r8-mapping.txt \
    "${r8_config[@]}" code.jar deps/*.jar
python3 ../r8_mapping_test.py dex
cp dex/classes*.dex bundle/
if [[ -d dex/META-INF/services ]]; then rm -rf bundle/META-INF/services; mkdir -p bundle/META-INF/services; cp -R dex/META-INF/services/. bundle/META-INF/services/; fi
if [[ "${ARK_SKIP_NATIVE:-0}" != 1 ]]; then
    cp native-release/libarkgguf.so bundle/lib/arm64-v8a/
    cp llama.cpp/LICENSE bundle/llama.cpp-LICENSE
fi
sed 's/<manifest /<manifest package="dev.arkcon.llm" /' ../app/src/main/AndroidManifest.xml >AndroidManifest.xml
rm -rf release-res
cp -R ../app/src/main/res release-res
rm -f release-res/drawable-nodpi/ark_{splash,wordmark}.png
rm -f release-res/raw/ark_splash.mp4
aapt2 compile --dir release-res -o res.zip
aapt2 link -I "$android" --manifest AndroidManifest.xml --min-sdk-version 31 --target-sdk-version 36 --version-code 532 --version-name 5.3.2 -0 mp4 -o raw.apk res.zip
(cd bundle && zip -qr ../raw.apk .)
zipalign -f -P 16 4 raw.apk ARK-ONE-5.3.2-unsigned.apk
if [[ -n "${ARK_KEYSTORE:-}" && -n "${ARK_KEYPASS_FILE:-}" ]]; then
    bash ../sign-release.sh
else
    echo "Unsigned APK created. Do not install until it is signed with the persistent v1.3.0 certificate."
fi

