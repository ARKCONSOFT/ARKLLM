# Item 4 — Native release debug symbols
The signed 5.1.0 baseline artifact was independently inspected: its arm64 libarkgguf.so contained .debug_info, .debug_line, .debug_loc, .symtab and other sections (about 61 MiB uncompressed).

Source-confirmed: build-native.sh compiled the Release target then build.sh
copied the linker output directly into the APK; no strip step or symbols
artifact was configured. Optimized Release does not necessarily contain DWARF,
but it can contain non-dynamic symbol information. CMake now adds debug info
without changing its optimization level. The script creates an ELF debug
companion, strips a copy of the native library, preserves its build ID, adds
a debug link, and verifies all five JNI exports. The debug file is uploaded
separately as the CI native-crash-symbols artifact; only the smaller stripped
library is bundled. No model or native inference implementation is changed.

Run bash native_symbols_test.sh for host ELF split verification. CI builds the
actual arm64 target using the NDK; compare the build ID, section list and JNI
exports, and retain the symbols for matching builds. On device load each GGUF
model, send requests, cancel generation and close/reopen to confirm JNI linkage.
