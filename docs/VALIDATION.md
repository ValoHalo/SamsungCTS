# Validation

## Galaxy Tab S9+ — bottom-corner gesture (2026-12-10)

Tested on the Chinese-market SM-X810, CHN, Android 16 / One UI 8.5, firmware `X810ZCS6EZK1`.

- SamsungCTS 0.1.1 showed the gesture as enabled. The assistant and voice interaction components were set, swipe navigation was active (`navigation_mode=2`), and `navigationbar_splugin_flags=12`. The separate **Settings → Display → Navigation bar → 数字助手应用程序** switch was off (`assist_touch_gesture_enabled=0`).
- The switch was turned on in Samsung's navigation bar settings; ADB then reported `1`. The first corner invocation brought up Samsung's assistant chooser. Selecting Google replaced the SamsungCTS assistant component, so **Enable corner gesture** was selected again in SamsungCTS.
- A subsequent upward swipe from the lower-left corner of the navigation settings page sent `android.intent.action.ASSIST` from SystemUI to SamsungCTS. Google's `LensientActivity` then took focus.
- With 0.1.2 installed, the home screen showed the configured assistant, its Navigation bar settings button opened the system page, and swiping from each lower corner sent ASSIST to SamsungCTS and brought Google's circle selection UI to the foreground.

## 0.1.1 — Shizuku authorization (2026-11-01)

S23 SM-S9110 (CHC), Android 16 / One UI 8.5, firmware `S9110ZCS8FZG1`. The 0.1.0 baseline below was tested on the same phone on 2026-10-31.

- Debug and Release builds/Lint passed (0 errors, 19 non-blocking warnings each).
- Both APKs passed the module-artifact scan, now also checking `rikka.sui` and `libsui.so`. R8 `-checkdiscard` ensures the unused SDK backend is removed.
- On the same S23, started the installed Shizuku 13.6.0 in ADB mode; the server ran as shell UID 2000.
- Explicitly revoked SamsungCTS's existing WRITE_SECURE_SETTINGS grant. The app displayed the Shizuku authorization action and the real Shizuku consent dialog.
- After approval, the app's fixed user-service operation granted WRITE_SECURE_SETTINGS to SamsungCTS. Package manager inspection confirmed `granted=true`; the temporary grant process was no longer running.
- Repeated the grant with the final signed build. The stale pre-authorization error was cleared.
- Stopped the Shizuku server: the settings permission remained granted and the real corner gesture still opened Google Circle to Search. Shizuku was then restarted as requested.
- No generic shell-command interface is exposed. The service only grants the fixed permission to its own package, and only when running under ADB UID 2000.

Signed 0.1.1 release: 2,099,803 bytes; SHA-256:

```text
47c09c51d0f27338d68079c322ebf4535ecedf1da546a2090f2aea82d0873a5b
```

The provider follows the official Shizuku Binder handoff protocol but omits other backend initialization. The retained SDK and BinderContainer license is MIT, by RikkaW. Normal Shizuku client metadata is intentionally present; the artifact audit does not claim to hide that integration.

## 0.1.0 baseline

- `assembleDebug` and `lintDebug`: passed.
- `assembleRelease` and `lintRelease`: passed; 0 lint errors, 18 non-blocking warnings (dependency updates, style suggestions and existing icon guidance).
- Signed release APK: 2,079,251 bytes; no debuggable flag; APK signature verification passed.
- APK module-artifact audit: passed for both debug and signed release.
- Direct Binder launch from an ordinary app process: opened Google's Circle to Search before WRITE_SECURE_SETTINGS was granted to the debug app.
- Release installation, one-time settings grant, and Samsung Unrestricted background setting: passed.
- Independent corner gesture: opened Google search through `dev.valohalo.samsungcts`, without using the original MiCTS app.
- Restore action: restored the saved Google assistant component, empty voice interaction service and navigation flags 4. Re-enable applied this app's activity, Google VIS and flags 12.
- Restart: after unlocking, with no manual application or enable action, the boot receiver was delivered and the three settings were restored automatically. The finite recheck completed normally.
- Existing GMS policy helper remained at policy bits 0. No GMS override is included in SamsungCTS.

Signed release SHA-256:

```text
4252b40089e7124819765d53f1916b8cdfb3d58da2e02741e4b5db01c90e9d55
```

The private signing key is kept outside this repository. The original MiCTS app was not uninstalled; it is no longer part of this fork's invocation path. The previous standalone gesture helper was restored and disabled before migration.

Other models, account/server eligibility and later Google/system updates have not received equivalent runtime testing. Protocol inspection alone is not a device-compatibility guarantee.

## Binder protocol

`IVoiceInteractionManagerService.showSessionFromSession` is transaction 3 in AOSP Android 13–17 and the inspected Samsung S23 Android 16 / S24 Android 17 frameworks. The request contains the interface token, nullable session binder, typed Bundle and integer flags. Android 14+ appends the nullable attribution tag. The reply is an exception header followed by a boolean.

Sources:

- https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android13-release/core/java/com/android/internal/app/IVoiceInteractionManagerService.aidl
- https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/core/java/com/android/internal/app/IVoiceInteractionManagerService.aidl
- https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/com/android/internal/app/IVoiceInteractionManagerService.aidl
- https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/core/java/com/android/internal/app/IVoiceInteractionManagerService.aidl

Only ServiceManager.getService is reflected. The blocked interface method is not reflected, and no hidden-API exemption is requested. Unknown API levels fail closed rather than sending an unverified transaction.

## APK audit

Run `python scripts/check_apk.py app/build/outputs/apk/debug/app-debug.apk`. The check scans executable DEX, compiled XML/resources and metadata for removed module namespaces and entry points. This is a bounded artifact check, not a promise about how arbitrary third-party applications classify the device.
