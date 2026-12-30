# Item 2 — App Lock device verification

Source-confirmed cause: Chat only read gate.lock (default false); no code
wrote it. The lock view was created only if the app was already locked when
the Activity started. Several nested dialogs were not dismissed on background.

Change: App Settings has a status row; tapping it asks Android BiometricPrompt
to enable or disable app lock. Strong biometrics or device credential are
allowed. No app-specific PIN is collected. The setting is updated only after
a current successful authentication and successful preference commit; errors
and cancellations leave the prior setting unchanged. The UI access gate is
reset on pause, and private dialogs are closed when locked. A successful native
authentication callback before onResume is consumed once on immediate resume
(up to five seconds), rather than granting ongoing access while backgrounded.
App lock protects access via the app UI; it does not bind the database encryption
key to the device credential. Item 3 will separately cover capture protection.

## On a real Android 12+ device (including Motorola Edge 60 Stylus)
Use an isolated test device/profile or a safely backed-up installation.
Do not uninstall the production app or replace its signing key. Test a build
with the original package/signature when upgrading existing data.

1. Fresh installation: App Lock should be Off. With neither device credential
   nor strong biometric enrolled, try to enable: clear error; still Off.
2. Set a device PIN. Open Menu > App Settings > App Lock: Off. Cancel the
   native authentication: still Off. Repeat and enter PIN: On.
3. Go Home, return via launcher or recents; chat must not be visible until
   successful authentication. Cancel and check private UI stays hidden.
4. Use fingerprint (if a strong enrolled biometric is available). Test device
   PIN/pattern/password fallback, incorrect credentials, platform lockout,
   and cancel. Retry via Unlock ARK ONE.
5. While unlocked, open history drawer, personality editor, memory/rules,
   memory import chooser, teaching dialog, sales preview, PDF editor and
   secretary individually. Press Home and reopen: each must be closed and
   no private UI accessible before authentication. Repeat with a screen off/on.
6. While unlocked, tap App Lock: On. Cancel: still On. Repeat and authenticate:
   Off. Go Home and return: no app-lock prompt.
7. Enable again, force-stop, relaunch, rotate, and recreate Activity; setting
   persists but session authorization does not. Check existing threads, memory,
   personality, lessons, and model files still present.
8. While authentication prompt is open, background/reopen app, cancel prompt,
   and retry. Test PIN fallback that may pause the Activity. No obsolete
   callback may clear the gate or toggle preferences. If the system credential
   becomes unavailable while enabled, verify access remains denied until
   device authentication is available again.

Host policy coverage: AppLockGateTest.kt (enable/disable, cancellation,
failed preference write, background, native result before resume, expiration,
recreation, and stale/duplicate callbacks). Run bash test.sh after Kotlin build.
Real-device tests are required before considering the feature verified.
