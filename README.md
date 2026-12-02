# NeoRAGEx

A lightweight Android Neo Geo emulator project with frame-based combo recording and reusable macro playback.

> **Status:** The integrated ARM64 debug APK has been tested on an Android device: several Neo Geo ROMs launch and video/audio work. The original touch controls were also confirmed working. MAME's plugin bootstrap is bundled at the root of `pluginspath`, and the combo recorder is enabled by default. The controller now uses an arcade-style virtual joystick with A, D, AD and CB controls. AD sends A+D, while CB sends C+B; both are temporary chords until saved-macro playback is implemented. The in-game MAME menu still needs device verification.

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
| Android app | ROM ZIP import and library, BIOS recognition, game selection, settings, virtual gamepad, in-game MAME menu access and activity lifecycle |
| Neo Geo runtime | MAME-derived Neo Geo emulation, video, audio and controls |
| Combo recorder | Capture the effective Neo Geo input state on each emulated frame (MAME Lua prototype added) |
| Combo library | Store, name, import and export recorded sequences |
| Internal player | Replay a sequence at the emulation frame boundary |
| External macro overlay | Map recorded controls to touch locations in another app |

The internal recorder and player will use a device-independent format. The external overlay will translate that same sequence into timed Android gestures; it will not be frame-perfect because another app controls its own emulation clock.

## Build

The Android app uses Java and the Android Gradle Plugin. The native MAME/SDL runtime is built separately and is not stored in the repository.

Requirements:

- JDK 17
- Android SDK Platform 36
- Android Gradle Plugin 9.5.0 / Gradle 9.6

From the repository root, run:

```sh
gradle assembleDebug
```

The local debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`. This command builds the Android shell; it does not fetch or package the MAME native libraries.

GitHub Actions provides two distinct artifacts:

- **`NeoRAGEx-shell-debug`** — Android interface and ROM library only. It does not contain the MAME runtime, and the app warns instead of trying to launch a game.
- **`NeoRAGEx-debug-ARM64`** — the integrated debug APK, produced only after the ARM64 native build succeeds. It includes `libmain.so`, `libSDL2.so` and `libc++_shared.so`.

The native build uses MAME 0.289 and SDL2 2.26.3 for ARM64, with Android API 26 as the minimum. The integrated APK packages the stripped ARM64 runtime while preserving SDL's exported entry point. Several ROMs, video, audio and the complete touch-control set have been confirmed on one device.

## ROMs and BIOS

No game ROMs, BIOS images, or copyrighted game data are included. Users must supply files they are legally entitled to use.

The current library imports MAME-style ZIP archives using the game short name as the filename (for example, `kof2002.zip`). The Neo Geo BIOS archive must be named `neogeo.zip`. Files are copied into the app's private storage. The current import flow checks names and extensions; it does not verify archive contents or guarantee compatibility with every game, hack or bootleg.

## Important implementation notes

- The MAME source is fetched as a pinned upstream source revision during the native build rather than copied wholesale into this repository.
- The exact MAME 0.289 `plugins/boot.lua` bootstrap is bundled at `app/src/main/assets/neoragex-plugins/boot.lua`. It scans plugin manifests and starts enabled plugins; `neoragexcombo` is enabled by default and is also explicitly named with `-plugin neoragexcombo`.
- The combo recorder enumerates `manager.machine.screens` with `pairs()` as required by MAME's device-enumerator API; it must not use Lua's raw `next()` on that collection.
- The first native target is a minimal ARM64 Neo Geo build. Additional ABIs will be considered after device testing.
- The touch controller uses MAME's default Player 1 keyboard bindings. Its left virtual arcade stick sends eight-way directional input. The right cluster contains individual A/D controls and temporary AD/AB chord buttons. The **MENU/GAME** button holds Tab for the duration of the touch so the emulation loop can sample the key. In MAME menu mode, OK/BACK send short, debounced key pulses to prevent held Enter/Escape from repeating through multiple menu items. MAME is launched with `-ui_active` so UI controls are available over the emulated system. While menu mode is active, the Start and Coin positions become **OK** and **BACK** for menu navigation. The actual menu opening still needs device verification.
- Android's external macro feature will require the user's explicit Accessibility permission for gesture dispatch. The ability to reliably detect every manual touch made inside another app is a separate platform limitation and must be tested before promising universal cancel-on-touch behaviour.
- Combo recording uses MAME's documented frame-complete notifier and per-screen frame counter. Start/menu callback and per-frame input errors are caught, printed to the MAME log and surfaced in an on-screen diagnostic message instead of failing silently. Input mapping, file creation and timing still require real-gameplay validation.
- The combo model distinguishes the Neo Geo AES **SELECT** control from the arcade **COIN** input. MAME writes recordings into the same app-private `neoragex-combos` folder used by the Java combo library.
- Internal combo playback is not implemented yet.

## License

The project license and notices will be finalized after the exact upstream MAME/SDL components and any other dependencies have been selected.
