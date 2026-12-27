#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Android SDK required}"
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-$ANDROID_HOME/ndk/27.2.12479018}}"
test -f "$ndk/build/cmake/android.toolchain.cmake"
mkdir -p build
if [[ ! -f build/llama.cpp/include/llama.h ]]; then
  git clone --depth 1 --branch b13716 https://github.com/ggml-org/llama.cpp.git build/llama.cpp
fi
cmake -S app/src/main/cpp -B build/native -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-31 -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DANDROID_STL=c++_static -DLLAMA_DIR="$PWD/build/llama.cpp"
cmake --build build/native --target arkgguf --parallel 4
test -f build/native/libarkgguf.so

llvm="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
for tool in llvm-objcopy llvm-strip llvm-readelf llvm-nm; do
    test -x "$llvm/$tool"
done
LLVM_OBJCOPY="$llvm/llvm-objcopy" LLVM_STRIP="$llvm/llvm-strip" \
LLVM_READELF="$llvm/llvm-readelf" LLVM_NM="$llvm/llvm-nm" \
    bash split-native-symbols.sh build/native/libarkgguf.so \
        build/native-release/libarkgguf.so build/symbols/libarkgguf.so.debug
