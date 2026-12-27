# Item 6 — R8 release shrinking
Confirmed source: standalone build.sh invoked D8 (no R8 shrinking).
Now release invokes R8 with conservative rules for every Gson-persisted
Book, Options, ThreadLog, Turn, TurnStamp, Lesson field, manifest entry
points, JNI bridge + callback, LiteRT/LiteRT-LM/TFLite classes and
ServiceLoader contracts. Extract AAR consumer ProGuard rules. The
optional, unused LiteRT ModelProvider/ModelSelector download bridge is
excluded and checked for removal (ARK uses its own Transfer service).
Only its unavailable optional dependency types and two annotation classes
are explicitly suppressed; no blanket warning suppression is used.
The CI retains R8 mapping separately for crash retracing.

Run the build and r8_mapping_test.py against the actual optimized DEX
directory. It checks the stored schema fields, Android component class
names, native method names and exact generate signature, TokenSink
callback implementation, and absence of the optional downloader.
Host behavioural tests run against the compiled Kotlin source, not
the shrunk DEX. A full Android smoke test on a signed build is required:
upgrade without clearing app data, open old encrypted and migrated chats,
save/reload memory and lessons, enable/disable lock, check capture
protection, load and generate on all three models, cancel generation,
test voice and PDF, network interruption/resume and low memory failures.
