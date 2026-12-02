# Roadmap

The order is intentionally conservative: prove the native emulator path before investing in the combo editor and external overlay.

## Phase 0 — Project foundation
- [x] Create the Android project shell.
- [x] Set Android 8.0 / API 26 as the minimum supported version.
- [x] Add a debug APK workflow.
- [ ] Confirm the first CI build succeeds and install the shell on a device.

## Phase 1 — Neo Geo runtime feasibility
- [ ] Pin an upstream MAME release and record its license/notices.
- [ ] Build the smallest Neo Geo-only ARM64 target using the current MAME Android build path.
- [ ] Package the native runtime into the Android application.
- [ ] Open a legally obtained Neo Geo game and verify video, audio and controls.
- [ ] Measure APK size, memory use and performance on a real Android 8+ device.

## Phase 2 — Input and combo recording
- [ ] Identify the correct frame-synchronous input hook in the integrated runtime.
- [x] Add a MAME Lua frame-notifier recorder prototype.\n- [ ] Verify input mapping and recording against real Neo Geo gameplay before connecting it to the Android library.
- [x] Define the versioned combo file format and JSON codec.
- [x] Add private local save, load, list and delete storage APIs.\n- [ ] Add rename and user-facing import/export.

## Phase 3 — Internal combo playback
- [ ] Replay saved input events at frame boundaries.
- [ ] Stop playback on manual input and release injected buttons.
- [ ] Test repeatability across repeated runs and supported game variants.

## Phase 4 — External macro overlay
- [ ] Add a per-app touch-layout calibration profile.
- [ ] Implement the floating overlay and gesture scheduler.
- [ ] Request Accessibility permission only when the feature is enabled.
- [ ] Test cancellation when the user touches the game manually.
- [ ] Document timing limitations and compatible target apps.

## Phase 5 — Classic NeoRAGEx ROM support
- [ ] Collect representative, legally usable ROM-layout test cases.
- [ ] Document differences between classic NeoRAGEx packaging and MAME sets.
- [ ] Implement a separate format adapter.
- [ ] Test original games, known hacks and bootlegs individually.

## Release principles
- Prefer compatibility with Android 8.0+ and low memory use.
- Keep optional features out of the base runtime until needed.
- Do not bundle ROMs or BIOS files.
- Do not claim compatibility for a game or external emulator until it has been tested.
