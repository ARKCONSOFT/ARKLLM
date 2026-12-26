# Security review — Item 1 only: encrypted chat history

## Confirmed in v5.0.0 source and still present in v5.1.0 base

- `CompatibleHistory` selected the v2 `Vault` only when chat.db already had schema version 2. Missing / version 1 database used `History`, which created `turns(q,a,...)` and inserted plain strings.
- The old `Vault.onUpgrade` selected only q and a, combined rows into a single "Earlier conversations" thread and dropped turns without an authenticated comparison of the complete records.

## Changed

- One compatible Vault for all new/existing chats. AES-256-GCM/AndroidKeyStore uses the original `ark-v2` key alias and ciphertext layout.
- The v1 reader detects the 3-column and later extended schemas, retains original row ID, thread ID, question, answer, personality and update timestamp. Fields absent from early schemas are represented by their prior defaults. V2 books lacking per-turn metadata remain readable; no historical timestamps are invented.
- SQLiteOpenHelper's upgrade transaction writes and decrypts the encrypted Book, checks full object equality and reconstructs the original complete row sequence. Only then drop the old table. Any failure before commit rolls back. Invalid legacy data stops rather than being silently discarded.
- Use Android open parameters for DELETE journals and FULL synchronization, secure_delete, a persisted cleanup marker and a verified post-commit VACUUM. Interrupted cleanup is retried on open. Missing existing encryption key is an error; never create a replacement silently.
- Retain v2 titles, pins, settings, current selection and rows. New conversations and continuations retain row metadata. Remove the retired plaintext writer. No app ID, signing, manifest, model, R8, lock or screenshot changes.

## Other storage audit (not changed as part of this item)

| Data | Source | Actual storage |
|---|---|---|
| Active profile/memory/rules | Memory.kt, WorkTools.kt, Ark.kt | `shared_prefs/work.xml`, ordinary app-private SharedPreferences, not application-encrypted |
| Saved lessons/corrections | Learning.kt | `shared_prefs/lessons.xml`, plaintext JSON string |
| Personality settings | Persona.kt | `shared_prefs/persona.xml`, `persona2.xml`, ordinary SharedPreferences |
| Older v2 book profile, rules, notes and custom options | Vault.kt Options/Book | Already inside encrypted JSON if present, preserved; current work/lesson storage is separate |
| Sale calculations and templates | Business.kt, Sales.kt, Chat.kt | No independent sales database found; calculations/templates in memory/code, and saved chat inputs/replies go into chat history (encrypted by this fix) |
| PDF exports | PdfPlugin.kt | Temporary PDF in app cache and deliberate user-selected export, not app-encrypted |
| Selected conversation ID | Vault.kt | Voice SharedPreferences plus encrypted Book.current; not chat text |

App sandbox and OS-level encryption are not equivalent to app-level encryption. Existing plaintext remnants on flash, copied files or exported documents cannot be guaranteed erased. Whole-book serialization is retained for v2 compatibility; very large histories may need more free RAM/storage, and an error must leave the original/verified ciphertext recoverable.

## Verification

Host tests: `bash test.sh` after compiling; VaultCoreTest checks authenticated cipher format and tamper rejection, full metadata, verification order, v2 compatibility, 1201 rows without truncation, continuation, and transactional behavior simulated with SQLite in history_test.py.

The actual Android SQLiteOpenHelper + Keystore integration, process-death recovery, and raw-file check require the disposable instrumentation harness described in README.md. They are not certified by host tests. Do not deploy a signed production update until these device tests are passed.
