# ARK LLM 1.3.0 — Standalone

ARKCON's Android 12+ ARM64 offline AI assistant, using Gemma 4 E2B and the LiteRT-LM runtime.
This is a **new independent installation** (`dev.arkcon.llm`, version code 130), not an update to the old linked or standalone packages. TASKS AI linking and its exported activity are removed.

## New in v1.3.0
- Black/white/crimson ARK LLM. wordmark; the second L, dot and lowercase arkcon's c are red.
- New launcher icon and matching chat header.
- Bundled silent 0.5-second splash video; plays on cold start with a fallback if video decoding fails.
- Built-in Plugins menu with offline PDF generation.
- Create A4 PDFs from the latest completed AI reply or manually entered content; edit the document title and body before saving. Use /pdf followed by a request to draft a document with Gemma.
- Multi-page wrapping and page numbers; user-selected destination via Android's document picker. No broad storage permission; no executable third-party plugins.

## Install and first run
The new package keeps its own chat history and model files. The model (~2.48 GB) must download once to this installation; allow at least 4 GB free. Use Wi-Fi, then wait for Offline. Existing ARK LLM editions can remain installed and their data is not modified.
English/Malayalam voice input and spoken answers use local Android speech services (offline voice/language packs are required). Hands-free mode listens after each reply and stops when the app leaves the foreground.

## Build
The included GitHub Actions workflow runs build.sh/test.sh using JDK 21 and Android SDK platform 36 + Build Tools 36.0.0. The workflow creates an unsigned release APK and public Android signing tools as artifacts. The APK must be signed before installation.
To compile and sign locally, configure ANDROID_HOME and private signing paths ARK_KEYSTORE and ARK_KEYPASS_FILE, then run build.sh. The private release signing key must never enter the repository. The sign-release.sh helper verifies the configured release certificate. For future versions preserve the package ID, increment version code, and use the same private key.

## Test plan
1. Install and open: video appears, then chat opens; repeat after closing and reopening.
2. Plugins > Create PDF, enter multilingual text, export using the Android document picker in airplane mode, and open the resulting PDF; test long text and cancellation.
3. Verify logo rendering on phone/tablet and launcher masks.
4. Download model, test normal prompt, /pdf prompt, stopping generation and offline voice in both languages.
5. Verify chat history survives relaunch. This fresh package does not import the older application's model or chats.
