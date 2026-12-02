# NeoRAGEx

A lightweight Android Neo Geo emulator project with frame-based combo recording and reusable macro playback.

> **Status:** early prototype. The Android shell, combo data model/library, MAME Lua recording prototype and an ARM64 MAME native build are in place. The app does not launch games yet; runtime integration and on-device validation remain.

## Project goals

- Android 8.0 (API 26) and newer.
- Neo Geo first. Avoid loading unrelated MAME systems into the app.
- Keep the app small and responsive by separating the Android interface from the emulation core.
- Record combos during real gameplay as button states indexed by emulated frame.
- Reuse each recorded combo in two ways:
  1. Replay it inside the emulator with frame-level timing.
  2. Replay it in supported external Android emulators through a configurable touch overlay.
- Keep support for classic NeoRAGEx ROM layouts and additional bootlegs/hacks as a later, separately testable feature.

## Planned components

| Component | Responsibility |
| --- | --- |
| Android app | ROM/library UI, settings, game screen and lifecycle |
| Neo Geo runtime | MAME-derived Neo Geo emulation, video, audio and controls |
| Combo recorder | Capture the effective Neo Geo input state on each emulated frame (Android recorder model and MAME Lua prototype added) |
| Combo library | Store, name, import and export recorded sequences |
| Internal player | Replay a sequence at the emulation frame boundary |
| External macro overlay | Map recorded controls to touch locations in another app |

The internal recorder and player will use a device-independent format. The external overlay will translate that same sequence into timed Android gestures; it will not be frame-perfect because another app controls its own emulation clock.

## Build

The Android shell uses Java and the Android Gradle Plugin. The native MAME/SDL runtime is not integrated yet.

Requirements for the Android shell:

- JDK 17
- Android SDK Platform 36
- Android Gradle Plugin 9.5.0 / Gradle 9.6

From the repository root, run:

```sh
gradle assembleDebug
```

The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

A GitHub Actions workflow builds the shell and uploads the debug APK as an artifact.

## ROMs and BIOS

No game ROMs, BIOS images, or copyrighted game data are included. Users must supply files they are legally entitled to use. The BIOS and ROM loading requirements will be documented when the emulation core is integrated.

## Important implementation notes

- The MAME source is large; it will be fetched as a pinned upstream source revision during the native integration stage rather than copied wholesale into this repository.
- The first native milestone is a minimal ARM64 Neo Geo build. Additional ABIs will be considered after device testing.
- Android's external macro feature will require the user's explicit Accessibility permission for gesture dispatch. The ability to reliably detect every manual touch made inside another app is a separate platform limitation and must be tested before promising universal cancel-on-touch behaviour.

## License

The project license and notices will be finalized after the exact upstream MAME/SDL components and any other dependencies have been selected.
