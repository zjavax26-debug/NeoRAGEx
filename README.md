# NeoRAGEx

A lightweight Android Neo Geo emulator project with frame-based combo recording and reusable macro playback.

> **Status:** The integrated ARM64 MAME runtime has been tested on an Android device: several Neo Geo ROMs launch and video/audio work. The touch controller and MENU/GAME navigation are working. The MAME Lua combo recorder saves frame-based recordings without errors, the Android Combo Library displays them, and internal combo playback has been confirmed to move the in-game character. AD and CB touch controls can launch per-game macro slots on the device. The Android library supports rename, JSON import/export, details and deletion. The first external macro overlay prototype caused repeatable full-device restarts during testing on a TECNO handset. External gesture dispatch is now disabled by default and removed from the active Release build while the input path is redesigned. Internal MAME playback remains confirmed and unaffected.

## Project goals

- Android 8.0 (API 26) and newer.
- Neo Geo first. Avoid loading unrelated MAME systems into the app.
- Keep the app small and responsive by separating the Android interface from the emulation core.
- Provide a touch controller and support physical controllers through SDL.
- Record combos during real gameplay as button states indexed by emulated frame.
- Reuse each recorded combo in two ways:
  1. Replay it inside the emulator with frame-level timing.
  2. Replay it in supported external Android emulators through a configurable touch overlay.
- Keep support for classic NeoRAGEx ROM layouts and additional bootlegs/hacks as a later, separately testable feature.

## Planned components

| Component | Responsibility |
| --- | --- |
| Android app | ROM ZIP import and library, BIOS recognition, game selection, settings, virtual gamepad, in-game MAME menu access and combo browser |
| Neo Geo runtime | MAME-derived Neo Geo emulation, video, audio and controls |
| Combo recorder | Capture the effective Neo Geo input state on each emulated frame |
| Combo library | Store, rename, inspect, import, export and delete recorded sequences |
| Internal player | Replay a sequence at the emulation frame boundary; in-game playback and AD/CB macro slots confirmed on Android |
| External macro overlay | Calibrate another app's touch controls and replay saved combos as Accessibility gestures; first implementation added, target-app testing pending |

The internal recorder and player use a device-independent format. The external overlay will translate that same sequence into timed Android gestures; it will not be frame-perfect because another app controls its own emulation clock.

## Build and signed releases

The Android app uses Java and the Android Gradle Plugin. The native MAME/SDL runtime is built separately and is packaged into the final APK.

Requirements:

- JDK 17
- Android SDK Platform 36
- Android Gradle Plugin 9.5.0 / Gradle 9.6

### GitHub Actions release pipeline

The repository produces **one installable application artifact only**:

- **`NeoRAGEx-Release-ARM64`** — integrated ARM64 release APK, signed with the permanent NeoRAGEx release keystore. The APK is built with the Gradle `release` variant and is not debuggable.

The old shell-debug and integrated-debug APK workflows have been removed. The native MAME workflow may still publish an internal ARM64 shared-library artifact; that is a build dependency, not a second Android app.

Before the first signed build, add these repository Actions secrets:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 text of the permanent `NeoRAGEx-release.keystore` file |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | `neoragex-release` |
| `ANDROID_KEY_PASSWORD` | Private-key password |

The signing key is restored only in the GitHub Actions runner's temporary directory. It must never be committed to the repository. Keep an offline backup of the keystore and both passwords; losing them means future APKs cannot update installations signed with this key.

After the secrets are saved, use **Actions → Android signed release APK with MAME runtime → Run workflow** to create the first signed APK. Later changes on `main` to app/build files automatically trigger the same release pipeline. A successful new MAME native-runtime build also triggers APK packaging.

The workflow assigns a monotonically increasing Android `versionCode` from its GitHub Actions run number. The same application ID, package name and signing key are retained for subsequent updates.

For a local signed release build, set the same four signing environment variables (with `ANDROID_KEYSTORE_PATH` pointing to the local JKS file) and run:

```sh
gradle --no-daemon clean assembleRelease
```

The APK is created at `app/build/outputs/apk/release/app-release.apk`. A release build intentionally fails when its signing configuration is missing.

### Native runtime

The native build uses MAME 0.289 and SDL2 2.26.3 for ARM64, with Android API 26 as the minimum. The integrated APK packages the stripped ARM64 runtime while preserving SDL's exported entry point.

The native runtime workflow is `.github/workflows/mame-android-arm64.yml`; the signed APK workflow is `.github/workflows/android-release.yml`.

## ROMs and BIOS

No game ROMs, BIOS images, or copyrighted game data are included. Users must supply files they are legally entitled to use.

The current library imports MAME-style ZIP archives using the game short name as the filename (for example, `kof2002.zip`). The Neo Geo BIOS archive must be named `neogeo.zip`. Files are copied into the app's private storage. The current import flow checks names and extensions; it does not verify archive contents or guarantee compatibility with every game, hack or bootleg.

## Important implementation notes

- The MAME source is fetched as a pinned upstream source revision during the native build rather than copied wholesale into this repository.
- MAME 0.289's root `plugins/boot.lua` bootstrap is bundled at the `pluginspath` root. It starts the enabled `neoragexcombo` plugin, and MAME's JSON library is bundled for combo-file saving.
- The combo recorder samples logical controls on completed machine frames and saves `.ngcombo.json` files under the app-private `neoragex-combos` folder.
- The Android Combo Library reads the same folder and refreshes when returning from gameplay. It shows sequence metadata and details and supports rename, delete, and portable `.ngcombo.json` import/export. Renaming preserves the internal file ID so existing AD/CB slot references remain valid.
- The touch controller uses MAME's default Player 1 keyboard bindings. Its left virtual arcade stick sends eight-way directional input. The right cluster contains individual A/D controls and temporary AD/CB chord buttons. The **MENU/GAME** button toggles MAME's UI menu; in menu mode, OK/BACK send short debounced key pulses.
- External macro overlay is currently safety-paused. During real-device testing on a TECNO handset, starting external AD playback was followed by a full device restart on three attempts. The current Release build disables the Accessibility service and removes the gesture-dispatch capability. Do not re-enable or test external playback until a redesigned input engine has passed device validation. This pause does not affect the internal MAME combo recorder/player or the native AD/CB macro slots.
- The combo model distinguishes the Neo Geo AES **SELECT** control from the arcade **COIN** input.
- The release keystore and passwords are signing credentials. They are never stored in the repository; only GitHub Actions secrets are used to sign release APKs.

## License

The project license and notices will be finalized after the exact upstream MAME/SDL components and any other dependencies have been selected.
