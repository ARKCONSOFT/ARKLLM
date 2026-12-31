# ARK ONE. 5.4.1 — Crash fix

This update keeps package `dev.arkcon.llm`, the persistent signing identity, models, permissions and in-place upgrade data. Chat history stays readable if encrypted migration, Keystore access or post-upgrade cleanup cannot finish; original records are kept and the app remains open with a retry path. App Lock authentication errors, missing screen lock and cancel/back leave the activity running on the lock screen. About shows Version 5.4.1.

# ARK ONE. 5.4.0 — Stable release

This release consolidates the 5.3.0–5.3.8 stability work and keeps the same package, signing identity, storage schema, model pins and permissions. Upgrade in place over 5.3.8 and keep existing app data.

Nested menu Back now steps up one page at a time: Plugins returns to App Settings, a footer page returns to the menu root, and Back on the root closes the drawer. The previous Android 13+ dialog callback could dismiss the whole menu from a nested page. Saved-profile checks keep compound city and hometown values together, still handle up to eight claims, and remain read-only. Isolated requests continue to exclude saved profile, rules and lessons. Numbered language questionnaires that include a drafting task stay general requests.

No icons or visual design changed. Host checks cover menu back navigation, profile comparison, identity, outlined replies, prepaid orders and EC/template guards. Phone checks are still required for nested menu Back, installation over 5.3.8, retained chats and /memory, model switching, long replies, Continue, Stop, and offline reopen. Native generation and Android lifecycle behaviour need device testing.

# ARK ONE. 5.3.8 — Stability update

Saved-profile queries recognize narrative education and academic degree fields, compound location claims and additional read-only verification instructions. Typed prompts can resolve “in my primary language” and “in my work language” from a single unambiguous saved language. A numbered language questionnaire can include a drafting task without becoming a draft-only request. Isolated requests still exclude saved profile data.

The supported combined prepaid order question checks delivered quantities, matching units, deposit and prices before returning four calculations and a short customer draft. Other wording may still require clarification. No message is sent.

Automatic outlined answers budget remaining words across sections, cap generation per section, and give a requested conclusion bounded excerpts from accepted text. Diagnostics report the section and rejection category when a later section fails twice. Word targets remain approximate. A valid sentence can exceed its share. Phone checks are required for response time, language adherence, model output, installation over 5.3.7 and retained data. No changes to storage, models, package, permissions or UI.

# ARK ONE. 5.3.7 — ARKCON launcher icon

ARKCON and ARK ONE now share the red and white A with the red square. The original PNG is in app/src/main/res/drawable-nodpi/ark_logo.png. The adaptive launcher uses a vector foreground on black. No chat, inference or storage changes in this release.

# ARK ONE. 5.3.6 — Long replies and continuation

Automatic general text replies can now use up to four generation passes, including retries. Continue keeps the request for inputs up to 1320 UTF-8 bytes and streams provisional text. Rejected restarts or long matching passages can be rolled back. The app reports generation passes and the app's own result in Model Diagnostics. LiteRT fragment counts are not token counts or an engine stop reason.

With Automatic selected, explicit English outlines containing “sections” and 2–8 consecutive numbered headings (request up to 1000 UTF-8 bytes, headings up to 128 each) use one call per section and at most one retry per section. An explicit request to finish with a conclusion adds a final part. Each call gets the request and the active heading. Sections are composed independently. The app trims unfinished tails to the last sentence boundary and keeps accepted sections if a later section fails validation twice. Word counts are approximate. This path may take longer. A user stop cancels the pending turn as before. Fixed limits, model files, package and chat schema are unchanged.

Retest on an upgraded device with the six-section prompt in WindowTest.kt in Balanced and Advanced, Automatic. Check the final answer, time, repeated text, section order, conclusion, pass count, Stop, offline reopen, existing chats and manual Continue. Host checks use synthetic outputs and cannot establish device model quality.

# ARK ONE. 5.3.5 — Continuation and identity fixes

Automatic reply length allows one extra completion for likely truncated general text replies, with a bounded retry. Fixed length settings stay capped per request. Continue buffers the proposed ending before storing it, checks for repeated openings and headings, and preserves the original if a restart is detected twice. These checks are heuristic. Model identity uses the current selection. Recognised profile and identity questions can be resolved locally without changing saved lessons.

Upgrade over 5.3.4 with the same signing identity. Check existing chats, installed models and /memory before and after restart. On a test phone repeat the long personality question, try Continue after a mid-sentence cutoff and check for duplication after reopening. Compare automatic and fixed lengths. Repeat model identity after switching engines, then check primary and work languages separately. Native generation and Android lifecycle behaviour need device testing.

# ARK ONE. 5.3.3 — Application identity update

Recognised identity questions in normal chat now use local application constants and the active personality. The user’s names come from the profile. The application title stays together during rule selection. No saved profile or rule edits are required.

After updating from 5.3.2, check existing chats and /memory. Repeat both Module 3 prompts from MemoryTest.kt after restarting and switching models. Other phrasings may still use model generation.

## ARK ONE. 5.3.2 — Independent saved profile checks

A verification request can include up to eight claims. Each recognised field reports its own result. Missing facts, conflicting records, invalid values and unsupported labels have separate responses. University name, blood group and favourite colour are supported. The checker reads the saved profile only.

After updating from 5.3.1, compare /memory before and after the mixed and missing prompts in MemoryTest.kt. Reopen offline to check history and persistence.

## ARK ONE. 5.3.1 — Saved profile verification candidate

Checks labeled primary language, sentence lists and multiple claims with phone punctuation. Verification reads only the saved profile. Missing or conflicting facts stay unresolved. Run bash test.sh after compiling. MemoryTest.kt includes seven phone prompts and alternate profiles.

Device acceptance requires an in-place update from 5.3.0, restarting offline, comparing chats and /memory before and after the prompts, and repeating the two-field comma case with the original keyboard.

## ARK ONE. 5.3.0 — Stability and optimization candidate
Upgrade in place. Keep existing app data. Same three models, package and signing identity. Changes cover read-only profile verification, bounded retries for short downloads, retained verified files on failed installation, history allocation and preference writes, background streaming and release timers. No schema change.
Device validation pending. Compare cold launch, first output, switching, memory, power and temperature against 5.2.5 under matching conditions. Check offline history after restart, resume an interrupted model download, test all three engines and check the read-only profile prompt in MemoryTest.kt. Legacy migration and cleanup need a disposable test database.

# ARK ONE. 5.2.5 — Personal Intelligence
Expanded local English saved-profile verification. Recognized checks with unsupported claims report that verification was unavailable. Device testing pending. Upgrade in place from 5.2.3 without clearing app data.

# ARK ONE. 5.2.4 — Personal Intelligence
v5.2.4 adds read-only local comparisons for supported English saved-profile claims and ordered field lists. For example: "I live in London, my primary language is English, and I graduated in 2020. Check each claim against my saved profile." Only clear saved profile values are used. Missing or conflicting fields are flagged. Other phrasing can still use the model. No storage migration or change to signing identity. Device verification pending.

Upgrade in place from 5.0.0 with the same package and persistent release certificate; do not clear app data.
v5.2.3 is a startup stability hotfix: initialize a safe dark palette, apply the optional light theme after Activity creation, set secure window flags first, defer insets appearance until content is attached, and guard stale menu restoration. The reported crash requires device verification. No persisted data or model format changes.

v5.2.2 restores the original v5.1.6 navigation drawer and nested footer pages. The composer has a light-grey fill, black circular microphone/send controls and white icons in both themes. Choose Dark or Light via App Settings → Theme; preference is saved locally. The original dual CFD status glow and persistent signing certificate are retained. Device testing is still required.

v5.2.1 introduced a full-height 80% right-side menu with direct Work tools, Models, Settings, About and separate history; live busy-state guards, secure back navigation and page restoration; silver-grey circular microphone and send controls with the existing activity animation. The persistent signing certificate is unchanged.

v5.1.6 adds synchronized upper and lower composer CFD glows: matching status colors, opacity and symmetric center-out reveal on one canvas. The 5.1.5 release adds direct decimal arithmetic for recognized revised-price advance questions and explicit calculation expressions, plus additional saved-rule and identity recall queries. Signing workflow and model pins unchanged.
Release candidate for device verification: six security/optimization items completed in source. Not a production-tested release.
- Normal arithmetic and information questions do not activate customer quotation templates just because they contain prices.
- EC mode is activated by explicit drafting requests, not questions about EC rules. Saved assistant directives are included in drafting prompts. Unknown-name salutations are cleaned and other unfilled placeholders trigger a retry rather than a ready-to-send message.
- Distinct user profile and assistant rule sections and a reserved context budget protect identity facts. Explicit supported memory-verification queries read saved facts and rules directly; unspecified data is marked as not saved.
- Existing preferences, personality, chats and model files are retained. Legacy plaintext chat migration encrypts and validates the original threads before deleting legacy records; on-device migration, restart and inference checks remain required.
- The three-line button opens a full-height 80%-wide right drawer. New chat and compact chat history are directly accessible; three footer icons open nested Model Settings, App Settings and About pages, matching v5.1.6. Center-Fade Dividers separate groups and glow above and beneath the composer during model activity.
- Two independent local personality profiles; slot 1 retains the user's saved name, traits, level and tone. New slots default to ONE., with the N and period in red. Saved messages retain the personality name when known; old messages without a stored name show the currently selected name.
- Gemma 4 E2B (LiteRT-LM), LFM2.5 1.2B Instruct (official LiquidAI GGUF), and SmolLM3 3B Instruct (ggml-org GGUF of Hugging Face model). Previously installed model files remain on disk; earlier selections fall back to Gemma. Model downloads are opt-in, resumable and SHA-256 checked, and inference remains local. Models are publisher-sourced or upstream GGUF conversions; behavior and language quality vary.
- GGUF runs on the ARM64 CPU using pinned llama.cpp b13716, mmap, bounded context, batched prefill, and token streaming; Gemma continues using LiteRT-LM GPU with CPU fallback. Fast/Balanced/Advanced preferences and diagnostics are local. Native runtime is bundled in the release APK, not downloaded separately.
- Verify on-device: install over v4.2.x without uninstalling; confirm prior chats, memory and rules; switch each model, download and verify, test short/long replies, stop mid-generation, check first output, errors, rotation and thermal behavior; confirm actual Android layout and speech/PDF workflows.
- Approved replacement checkpoints: https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF (LFM Open License v1.0; commercial threshold) and https://huggingface.co/ggml-org/SmolLM3-3B-GGUF (Apache 2.0; original HuggingFaceTB model). llama.cpp MIT license included in the APK. Model weights are downloaded by the device rather than redistributed in the APK.
- No actual device benchmarking is assumed; test on the target phone/tablet before relying on any speed claims.

## Training from scratch

ARK ONE runs pretrained models such as Gemma 4 E2B. You can teach the app your preferences from a blank profile. Training a new language model from random weights is a separate project outside the Android app.

### Start personalizing Gemma

1. Load Gemma 4 E2B and open a new chat.
2. Try a self-contained request such as “Write a WhatsApp update saying 10 of 25 sheets were delivered.”
3. Tap **Teach** under the reply. Save a preferred answer such as “We delivered 10 of the 25 sheets. The remaining 15 are pending.”
4. Repeat the same request in a new chat to check recall. To teach a reusable preference, save a WhatsApp rule such as “Include the delivered and pending quantities.” Test it with different numbers, for example 12 of 20 sheets delivered. Check that the reply says 8 are pending.

An exact match can retrieve a saved answer. A new example tests how well the model follows the rule. Neither step changes Gemma’s weights.

### Pretrain a new model outside the app

1. **Prepare the data.** Choose text you have permission to use, remove private information and duplicates, and reserve separate documents for validation and testing.
2. **Build a small baseline.** Train a tokenizer on the training split, define a small transformer, and initialize its weights randomly. Starting from a released Gemma checkpoint would be fine-tuning.
3. **Train and evaluate.** Train the model to predict the next token. Save checkpoints, track validation loss, and use the held-out test set for the final evaluation.
4. **Check Android compatibility.** Confirm that a runtime supports the architecture and tokenizer before converting the checkpoint. Compare outputs before and after conversion, then measure memory use and response time on the target device.

ARK ONE 5.2.3 includes no pretraining pipeline or custom checkpoint importer. A new model would need a separate integration and device testing.

# ARK ONE. 4.0.1 • Personal Secretary

Open ⋮ → Personal Secretary → Paste a message. Draft with local Gemma or use a template. Review and copy or share the reply. Choose WhatsApp and check the recipient there. The Android share sheet receives the reply when you tap Share. No notification listener, contact access, automatic messaging or call handling. Dismissal clears the editor. Check commitments and sensitive details yourself.

# ARK ONE. 3.0.0 — Personal Intelligence

Install the signed main build over 2.3.2. Version code 300. Keep the existing app data and local model intact; do not uninstall or reset storage.

## Version 3
- Persistent one-line assistant status with green (loaded/running), yellow (initializing or downloading), and red (not loaded or attention needed) indicators. The name follows Personality settings; tap the wordmark for technical model details.
- A black right-side floating settings panel (Chat, Assistant and System), with a separate compact history view, local previews, fixed footer icons, back/close, and swipe-right dismissal. Tap outside to dismiss. The existing sales, memory, PDF, voice and correction tools are preserved.
- Web Search is OFF on a fresh installation/update. Enable it in System settings to reveal the globe icon and open an explicit browser search. Search only sends the separate query entered into the search dialog on confirmation. Web results are viewed in the browser; they are not automatically inserted into Gemma prompts. Local model inference, histories, lessons and profiles do not use the search provider.
- Start directly in chat or the existing unlock flow rather than playing an extra launch video. Model loading and the existing idle release and streaming optimizations remain in place. Actual startup, temperature and battery behavior depend on the device.
- Check startup, local inference in airplane mode, status and renamed assistant, history reopening, settings, microphone/speaker, PDFs and signed in-place upgrade on both phone and tablet.


Long-press a reply icon for its label. The pencil teaches a correction, the overlapping pages copy, the speaker reads aloud and the clockwise arrow continues the reply. The ⋮ button opens the floating menu.

Tap ARK ONE. for model details. The yellow rings show microphone activity and generation. Tap the square to stop.

Open ⋮ → Voice chat settings (6) or Personality settings (7). The default name is Emma. Name, characteristics, intelligence level and personality are stored locally. The levels change response instructions, with a shorter output budget in Quick mode. The model stays the same. Sales calculations and exact saved replies retain their own formatting.

## Sales drafts
Open ⋮ → Sales drafts. Select an example, replace all sample details, then tap Preview. Edit returns to the notes and Copy places only the customer preview on the clipboard. This screen works without model generation and does not save the preview to chat. Regular chat entries, including internal costs in your prompt, remain in your local history.

The same calculator handles recognized English notes in chat before saved answers or model generation. Use the examples as input patterns. For these cases, fixed wording protects the figures. To change them, send the complete revised request. A saved correction does not override the calculated result. General messages continue to use Gemma.

- Single-item quotation in AED. Round the marked-up unit price to two decimals, multiply by quantity, then calculate VAT on the subtotal. Round half up. Customer output omits purchase cost and markup.
- Deliveries. Separate the quantity already delivered from today’s delivery. This calculates a single update, without maintaining an order ledger.
- Payment allocation. Start from the original outstanding amount or invoice total, subtract the listed payments and sales returns, and distinguish credit from an amount owed.
- Revised prepaid price. Use a fully prepaid quantity at the old price. Limit the supplied quantity to the order, calculate remaining credit and the extra needed for the full order. For earlier partial deliveries use the Prepaid order form.
- For different wording, multiple items, fees, partial advances or other currencies, review each figure manually. Unrecognized chat requests can still reach Gemma. The forms are under ☰ → Tools, memory & PDFs → Work tools & memory. Review all drafts before sharing.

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


