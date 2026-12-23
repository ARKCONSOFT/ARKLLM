# ARK LLM 1.4.0 — Standalone

ARKCON's Android 12+ ARM64 offline AI assistant, using Gemma 4 E2B and the LiteRT-LM runtime.
Update the signed v1.3.0 installation in place (dev.arkcon.llm, code 140). Never uninstall or clear storage to resolve a signing mismatch.

## New in v1.4.0
- Speaker defaults off and remembers your choice. Switch on for completed chat replies using the selected offline EN or ML voice. Typed prompts never start the microphone. Switch off to stop playback. Hands-free requires Speaker.
- Plugins > Work tools & memory includes decimal math, VAT, commission, quotes, statements, prepaid orders, material consolidation and saved instructions. Use these forms for deterministic calculations. Ordinary chat still uses Gemma.
- Create PDF opens an empty document. Use last reply or /pdf to export a previous reply. New PDF prompts run without chat history.
- The main workflow verifies the v1.3.0 signing certificate before publishing the signed APK.


## New in v1.3.0
- Black/white/crimson ARK LLM. wordmark; the second L, dot and lowercase arkcon's c are red.
- New launcher icon and matching chat header.
- Bundled silent 0.5-second splash video; plays on cold start with a fallback if video decoding fails.
- Built-in Plugins menu with offline PDF generation.
- Create A4 PDFs from the latest completed AI reply or manually entered content; edit the document title and body before saving. Use /pdf followed by a request to draft a document with Gemma.
- Multi-page wrapping and page numbers; user-selected destination via Android's document picker. No broad storage permission; no executable third-party plugins.

## Install and first run
On a fresh install the package keeps its own chat history and model files. The model (~2.48 GB) must download once to this installation; allow at least 4 GB free. Use Wi-Fi, then wait for Offline. Existing ARK LLM editions can remain installed and their data is not modified.
English/Malayalam voice input and spoken answers use local Android speech services (offline voice/language packs are required). Hands-free mode listens after each reply and stops when the app leaves the foreground.

## Build
The included GitHub Actions workflow runs build.sh/test.sh using JDK 21 and Android SDK platform 36 + Build Tools 36.0.0. The workflow creates an unsigned release APK and public Android signing tools as artifacts. Install only the signed artifact.
To compile and sign locally, configure ANDROID_HOME and private signing paths ARK_KEYSTORE and ARK_KEYPASS_FILE, then run build.sh. The private release signing key must never enter the repository. The sign-release.sh helper verifies the configured release certificate. For future versions preserve the package ID, increment version code, and use the same private key.

## Test plan
1. Install and open: video appears, then chat opens; repeat after closing and reopening.
2. Plugins > Create PDF, enter multilingual text, export using the Android document picker in airplane mode, and open the resulting PDF; test long text and cancellation.
3. Verify logo rendering on phone/tablet and launcher masks.
4. Download model, test normal prompt, /pdf prompt, stopping generation and offline voice in both languages.
5. Verify chat history survives relaunch. This fresh package does not import the older application's model or chats.
