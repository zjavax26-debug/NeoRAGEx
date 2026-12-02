# Architecture

## Guiding rule

Keep the emulation core, combo format and Android macro playback independent. A recorded combo should not depend on the screen layout or the phone that captured it.

## Layers

### 1. Android application

Owns the game library, file selection, configuration, game activity lifecycle, eight-way virtual arcade stick, A/D and AD/CB controls, in-game MAME menu access, overlay permission flow and combo browser.

### 2. Neo Geo emulation runtime

The first runtime is built from pinned MAME 0.289 and SDL2 2.26.3 sources for Android ARM64, with Android API 26 as the minimum. The initial driver scope is Neo Geo only.

The Android app must not ship the full set of unrelated MAME systems. The launch arguments include `-ui_active` so MAME's UI keys remain active above an emulated keyboard. The app copies MAME 0.289's `plugins/boot.lua` to the root of `pluginspath`; MAME scans plugin manifests from that path and the bootstrap starts enabled plugins. The `neoragexcombo` manifest is enabled by default.

### 3. Frame-based input recorder

The MAME Lua prototype uses `emu.add_machine_frame_notifier` to sample the emulated input state once per completed machine frame. It reads the screen's `frame_number` as the event time base and uses the MAME I/O port manager to test logical input types. The exact sampling order and all input mappings still need gameplay validation.

A logical event contains:
- frame index relative to the beginning of the combo;
- complete button-state snapshot after the event;
- logical controls for directions, A/B/C/D, Start, AES Select and arcade Coin.

### 4. Combo file and library

The first version should use a small, versioned JSON format for easy inspection and portability. A later binary format can be considered only if real files become too large.

The format identifies its schema version, game/system identifier, frame rate, player number and ordered input events. The Java codec and private-storage library are implemented. MAME writes `.ngcombo.json` files under the same app-private `neoragex-combos` folder used by the Java library, so the missing work is to expose those files in the app's combo browser.

### 5. Internal playback

Replay events at the emulation frame boundary. This path is intended to be deterministic relative to the emulator's own frame sequence. Manual physical input should cancel playback and release any injected buttons.

### 6. External Android playback

An AccessibilityService may dispatch timed gestures to screen coordinates in another application on Android 8.0 and newer. Each target app/control layout needs a calibration profile.

This path is timing-based, not frame-synchronous. Gesture dispatch requires an explicitly enabled accessibility service. Android documents that dispatching a gesture cancels gestures currently in progress; handling user-touch cancellation and multiple simultaneous controls therefore needs device-level testing before its UX is finalized.

## Future ROM-format adapter

Classic NeoRAGEx ROM packaging is a later loader/normalization layer. It should translate supported file naming/layout variants into the data representation expected by the selected Neo Geo runtime, without changing the combo format or the emulator UI.
