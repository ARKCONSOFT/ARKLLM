#!/usr/bin/env bash
set -euo pipefail
# Keep the unstripped linker output intact for incremental builds.
input="${1:?unstripped ELF}" 
output="${2:?packaged ELF}"
symbols="${3:?separate ELF debug symbols}"
objcopy="${LLVM_OBJCOPY:-llvm-objcopy}"
strip="${LLVM_STRIP:-llvm-strip}"
readelf="${LLVM_READELF:-llvm-readelf}"
nm="${LLVM_NM:-llvm-nm}"
mkdir -p "$(dirname "$output")" "$(dirname "$symbols")"
test -s "$input"
test "$input" != "$output"
test "$output" != "$symbols"
rm -f "$output" "$symbols"
"$objcopy" --only-keep-debug "$input" "$symbols"
cp "$input" "$output"
"$strip" --strip-unneeded "$output"
"$objcopy" --add-gnu-debuglink="$symbols" "$output"
# Refuse a broken symbol split: matching build ID, JNI names and debug info.
build_id() { "$readelf" -n "$1" | sed -n 's/.*Build ID: //p' | head -1; }
id=$(build_id "$input")
test -n "$id"
test "$id" = "$(build_id "$output")"
test "$id" = "$(build_id "$symbols")"
"$readelf" -SW "$symbols" > "$symbols.sections"
grep -q '\.debug_info' "$symbols.sections"
"$readelf" -SW "$output" > "$output.sections"
if grep -Eq '\.(debug_|zdebug_)' "$output.sections"; then
    echo "Debug sections still present in packaged native library" >&2; exit 1
fi
grep -q '\.gnu_debuglink' "$output.sections"
exports() { "$nm" -D --defined-only "$1" | awk '/Java_dev_arkcon_llm_GgufNative_/ {print $NF}' | sort; }
before=$(exports "$input")
after=$(exports "$output")
test "$before" = "$after"
for method in open generate reset cancel close; do
    grep -qx "Java_dev_arkcon_llm_GgufNative_$method" <<< "$after"
done
rm -f "$symbols.sections" "$output.sections"
echo "Native symbols verified: $id"
wc -c "$input" "$output" "$symbols"
