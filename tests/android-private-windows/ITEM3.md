# Item 3 — Private windows (Android 12+)
Source-confirmed: Chat set FLAG_SECURE only when the optional app lock was on,
Secretary set it on its own dialog, other app dialogs did not explicitly set it.
The activity now sets it regardless of app-lock preference. Every app-owned
Dialog/AlertDialog is opened via showSecure(), which sets the flag before show.
The two Spinner selectors now use explicitly secured choice dialogs. App-owned
dialogs are tracked by Chat so relocking closes nested windows as well.

On a phone, with App Lock OFF and ON (unlocked), attempt screenshot, screen
recording, and recent-app capture of: main chat, menu and history, model
settings/diagnostics, app settings, personality plus intelligence selector,
memory/rules and import selection, saved corrections and scope picker,
secretary, sales drafts and preview, all business tools and outputs, PDF
draft/editor, web search confirmation, voice and voice selection dialogs.
Expect blocked screenshot or blank private surface. Repeat after toggle,
rotation, restart, and while relocking. External system UI (keyboard,
Android share/document picker, browser and exported files) is outside this
app-window guarantee; physical cameras and compromised devices are not
prevented by FLAG_SECURE. Deliberate copy/share/export still works.
