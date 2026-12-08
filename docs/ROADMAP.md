# Roadmap

The order is intentionally conservative: prove the native emulator path before investing in the combo editor and external overlay.

## Phase 0 — Project foundation
- [x] Create the Android project shell.
- [x] Set Android 8.0 / API 26 as the minimum supported version.
- [x] Add a debug APK workflow.
- [x] Confirm the Android shell CI build succeeds.
- [ ] Install and test the shell on a device.
- [x] Add MAME ZIP import, a basic game library and Neo Geo BIOS recognition.
- [x] Pass a selected game short name to the MAME activity.

## Phase 1 — Neo Geo runtime and gameplay controls
- [x] Pin MAME 0.289 and SDL2 2.26.3 for the first ARM64 target.
- [x] Build and verify a Neo Geo-only ARM64 target, including the exported SDL entry point.
- [x] Add a conditional GitHub Actions workflow to package native libraries in an ARM64 debug APK after a successful native build.
- [x] Package the verified native runtime into an integrated ARM64 debug APK.
- [x] Launch several legally obtained Neo Geo ROMs and confirm video and audio on the user's Android device.
- [x] Add an initial on-screen controller using MAME's default Player 1 keyboard bindings.
- [x] Verify the original directional control, action buttons, Start and Coin in real gameplay on the device.
- [x] Replace the button D-pad with an eight-way virtual arcade joystick and arrange A, D, AD and CB touch controls.
- [ ] Verify the new joystick and A/D/AD/AB layout on the device.
- [ ] Measure APK size, memory use and performance on a real Android 8+ device.
- [x] Replace the bootstrap native runtime with the stripped ARM64 build and package a verified integrated debug APK (GitHub Actions artifact 15637340795, 2026-12-02).
- [x] Regression-test the optimized integrated package and confirm the touch controls work on the device.

## Phase 2 — Input and combo recording
- [x] Select MAME's frame-complete notifier and screen frame counter as the initial recording hook.
- [x] Add a MAME Lua frame-notifier recorder prototype.
- [x] Add a MENU/GAME toggle and OK/BACK navigation to the touch controller.
- [x] Bundle MAME 0.289's root `plugins/boot.lua` at the `pluginspath` root and enable `neoragexcombo` by default.
- [x] Distinguish the AES Select control from the MVS Coin input in the combo format and recorder.
- [ ] Verify that the recorder sees all four directions, A/B/C/D, Start, Select and Coin for actual gameplay.
- [ ] Verify that recorded event frame offsets and hold/release transitions match gameplay.
- [x] Add error reporting around plugin menu actions and frame sampling.
- [x] Add `-ui_active` to enable MAME UI controls over the emulated system.
- [x] Verify that MENU opens the MAME plugin system and the NeoRAGEx Combo Recorder menu on the device.
- [x] Change menu OK/BACK to short debounced key pulses to prevent repeated selections while touching.
- [x] Fix screen lookup to iterate MAME's screen device enumerator with `pairs()` instead of raw `next()`.
- [x] Surface the actual Start Recording exception in an on-screen diagnostic.
- [x] Verify Start Recording starts a session and changes the menu to Stop and Save Recording.
- [ ] Confirm **Plugin Options** appears in the MAME main menu and contains **NeoRAGEx Combo Recorder**.
- [x] Open the recorder menu from the touch interface and verify Start/Stop/Save works.
- [x] Expose the MAME plugin's `.ngcombo.json` files from the shared app-private folder in the Android combo browser.
- [x] Add a Combo Library screen showing saved sequence metadata, details and delete confirmation; refresh it when returning from gameplay.
- [x] Define the versioned combo file format and JSON codec.
- [x] Add private local save, load, list and delete storage APIs.
- [x] Add rename while preserving combo file IDs and AD/CB macro assignments.
- [x] Add user-facing `.ngcombo.json` import/export through Android's document picker.

## Phase 3 — Internal combo playback
- [x] Add a MAME plugin menu that lists saved combos for the currently running game.
- [x] Add frame-boundary playback using MAME I/O field programmatic values.
- [x] Restore regular input-field behaviour when playback ends or is cancelled.
- [x] Detect manual host input through the configured player input sequences and stop playback.
- [x] Verify internal playback moves the in-game character on the Android device.
- [x] Connect AD/CB touch buttons to saved per-game macro slots, with LEFT/RIGHT assignment in the MAME combo menu.
- [x] Verify direct AD/CB slot triggering on the Android device.
- [ ] Test repeatability across longer recordings, repeated runs and supported game variants.

## Phase 4 — External macro overlay (SAFETY PAUSED)
- [x] Prototype per-app touch calibration and a floating AD/CB/STOP panel.
- [x] Prototype timed touch replay using Android Accessibility gestures.
- [x] Record the user's report of full-device restarts immediately after external AD playback on a TECNO handset (three attempts).
- [x] Disable the Accessibility service and gesture-dispatch capability in the current Release build.
- [ ] Investigate the cause of the device restart before re-enabling any external touch injection.
- [ ] Redesign external replay with strict concurrency limits and an isolated test harness.
- [ ] Validate on a separate test target/device before any TECNO test.
- [ ] Verify manual-touch cancellation and orientation-specific profile reuse after the safety gate passes.

## Phase 5 — Classic NeoRAGEx ROM support
- [ ] Collect representative, legally usable classic NeoRAGEx ROM/archive examples.
- [ ] Document differences between classic NeoRAGEx packaging and MAME ROM sets.
- [ ] Implement a separate format adapter without changing the existing MAME ZIP import path.
- [ ] Test original games, known hacks and bootlegs individually.

## Release signing and delivery
- [x] Generate a permanent RSA release keystore for NeoRAGEx.
- [x] Configure Gradle's non-debug release variant to use the permanent keystore.
- [x] Replace debug APK workflows with one integrated signed ARM64 release APK workflow.
- [x] Keep the keystore and passwords outside the repository and load them from GitHub Actions secrets.
- [x] Add the four signing secrets to the repository and complete the first signed release build.
- [x] Complete the one-time migration from the debug-signed installation to the permanent signed release; the user chose to recreate combos after installation.

## Release principles
- Prefer compatibility with Android 8.0+ and low memory use.
- Keep optional features out of the base runtime until needed.
- Do not bundle ROMs or BIOS files.
- Do not claim compatibility for a game or external emulator until it has been tested.
