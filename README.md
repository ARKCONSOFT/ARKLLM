# ARK ONE. 2.1.0 — Personal Intelligence

Install the signed main build over 2.0.1. Version code 210. Keep app storage intact.

## Teaching with typed messages
Tap Teach under the latest reply. Replace the answer with your preferred text and save. Repeat the exact request in a new chat to retrieve it. Keep each request self-contained because a short follow-up like “send it” could mean different things later. Clear the answer field to save just a rule. Corrections leave old chat entries untouched.

Choose WhatsApp, Email or General for a rule. Keep reusable preferences free of customer information. The three newest distinct rules for that category are considered within the prompt budget. Long prompts can leave too little room for the profile or rules. Manage entries under Saved corrections. Entries are stored in app-private preferences on the device. No model weights change. Voice conversations and PDF generation retain their own prompts.

EC Mode defaults to WhatsApp for typed drafts. Explicit email requests use an email format. The common nuts and washers price comparison wording uses a local sales template when there is no custom WhatsApp rule. Other variations go to Gemma. Check all figures and recipients before sending.

## New in 2.0.1
- A1. icon and responsive one-second splash.
- Use + to begin another chat. Open the menu to switch saved chats, toggle Speaker or access work tools and PDFs. Use the gear for voice settings.
- The original conversation remains in history. Test Continue after switching between chats. Verify the existing model, chat history, Malayalam and English speech after updating.

## Earlier releases

ARKCON's Android 12+ ARM64 offline AI assistant, using Gemma 4 E2B and the LiteRT-LM runtime.
Update the signed v1.3.0, v1.4.0, v1.4.1 or v1.5.0 installation in place (dev.arkcon.llm, code 201). Never uninstall or clear storage to resolve a signing mismatch.

## New in v1.5.1
- Compact tablet header, simplified chat and dark tool dialogs. Open gear → Voices to choose installed offline voices.
- Model loading overlaps the splash when unlocked. Streaming updates reuse chat rows and coalesce rapid chunks.
- Use Test Malayalam and Test English in airplane mode, then test Read aloud and Speaker. Speed is shared across languages and depends on engine support. Voice names come from Android and may omit gender.
- One engine handles each reply. Android receives the text for synthesis through the selected TTS provider. Only use providers you trust. No engine or third-party speech asset is bundled.
- Check saved voice choices after reopening and verify that existing chats and the downloaded Gemma model are still present.

## New in v1.4.1
- The status line shows 2K or 4K. Larger memory budgets allow up to 2048 text tokens, with up to 1024 on the smaller setting and 512 for voice.
- One automatic continuation for likely cutoffs uses stream event count and punctuation as hints. Continue extends the last reply using a shortened prompt and its ending. Check for overlap or missing context.
- Test speaker from EN/ML. Read aloud plays the latest reply once, even with automatic playback off. Playback uses media volume and installed offline voices, selecting Malayalam or English by script.
- After updating, check saved chats and offline model, test both speech languages, and try stopping and continuing a long reply. Reopen the app to verify that the extended answer was saved once.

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
