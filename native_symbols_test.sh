#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# A real ELF (host architecture) with representative JNI exports, optimized + DWARF.
for method in open generate reset cancel close; do
  printf 'int Java_dev_arkcon_llm_GgufNative_%s(void) {return 0;}\n' "$method"
done > "$tmp/test.c"
cc -shared -fPIC -O3 -g -Wl,--build-id=sha1 "$tmp/test.c" -o "$tmp/unstripped.so"
LLVM_OBJCOPY=objcopy LLVM_STRIP=strip LLVM_READELF=readelf LLVM_NM=nm \
    bash split-native-symbols.sh "$tmp/unstripped.so" "$tmp/stripped.so" "$tmp/stripped.so.debug"
test "$(wc -c < "$tmp/stripped.so")" -lt "$(wc -c < "$tmp/unstripped.so")"
echo "Native symbol split host test passed"
