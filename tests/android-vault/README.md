# Item 1: Android Vault migration acceptance tests

This self-targeted instrumentation APK has its own **dev.arkcon.llm.vaulttest** sandbox and disposable signing key. It runs the production Vault, VaultCore and Memory sources against Android SQLite and Keystore. The production package, release signing and the user's data are untouched. Use a disposable API 31+ emulator/test device. Do not clear the real app.

After a normal build stages the compiler and R8/D8 dependencies:

```sh
bash tests/android-vault/build.sh
adb install -r build/vault-device-test/ark-vault-device-test.apk
adb shell am instrument -w dev.arkcon.llm.vaulttest/dev.arkcon.llm.VaultDeviceTest
```

Expect `PASS: Android Vault tests (all)`. The test covers fresh write/read/reopen, absence of the unique phrase in database and sidecar bytes, both old v1 schemas, old encrypted v2 with current selection and pin/settings, and rollback after dropping the source table before commit. It verifies exact thread IDs, original row IDs, Unicode text, personality, timestamps, and active chat.

To simulate actual process death within the migration transaction, run these in order on the same device:

```sh
adb shell am instrument -w -e mode interrupt dev.arkcon.llm.vaulttest/dev.arkcon.llm.VaultDeviceTest
# The previous instrumentation is expected to report a killed/crashed process.
adb shell am instrument -w -e mode recover dev.arkcon.llm.vaulttest/dev.arkcon.llm.VaultDeviceTest
```

Expect `PASS: Android Vault tests (recover)`. This verifies the original v1 rows and schema survive process death after source DROP but before COMMIT, then verifies a successful retry. No backup or test keys are used from the production app. Optional cleanup: `adb uninstall dev.arkcon.llm.vaulttest`.

For acceptance of an eventual signed production update, separately test synthetic (non-sensitive) histories on fresh, signed v5.0.0/v5.1.0 plaintext and earlier encrypted installations. Confirm the installed app ID and signing certificate are unchanged, check all earlier threads and model files, reopen and extend a migrated conversation. Do not uninstall or clear storage for an upgrade. Android instrumentation results are required before calling this migration device-verified.
