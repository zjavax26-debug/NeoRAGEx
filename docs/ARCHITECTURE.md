# Architecture

## Guiding rule

Keep the emulation core, combo format and Android macro playback independent. A recorded combo should not depend on the screen layout or the phone that captured it.

## Layers

### 1. Android application

Owns the game library, file selection, configuration, game activity lifecycle, overlay permission flow and combo browser.

### 2. Neo Geo emulation runtime

A pinned MAME source revision will be configured for Android ARM64 first. The initial driver scope is Neo Geo only. SDL is the candidate platform layer for Android input, audio and display; the exact SDL version and integration point will be pinned when the native build is prototyped.

The Android app must not ship the full set of unrelated MAME systems.

### 3. Frame-based input recorder

At each emulated frame, capture the effective digital control state for Player 1 (and later Player 2). Store changes as compact events rather than writing an identical state for every frame.

A logical event contains:
- frame index relative to the beginning of the combo;
- button bitmask after the event;
- optional marker/name metadata kept outside the event stream.

### 4. Combo file and library

The first version should use a small, versioned JSON format for easy inspection and portability. A later binary format can be considered only if real files become too large.

The format must identify its schema version, game/system identifier, frame rate or timing metadata, player number and ordered input events. Unknown future fields should be safely ignored where possible.

### 5. Internal playback

Replay events at the emulation frame boundary. This path is intended to be deterministic relative to the emulator's own frame sequence. Manual physical input should cancel playback and release any injected buttons.

### 6. External Android playback

An AccessibilityService may dispatch timed gestures to screen coordinates in another application on Android 8.0 and newer. Each target app/control layout needs a calibration profile.

This path is timing-based, not frame-synchronous. Gesture dispatch requires an explicitly enabled accessibility service. Android documents that dispatching a gesture cancels gestures currently in progress; handling user-touch cancellation and multiple simultaneous controls therefore needs device-level testing before its UX is finalized.

## Future ROM-format adapter

Classic NeoRAGEx ROM packaging is a later loader/normalization layer. It should translate supported file naming/layout variants into the data representation expected by the selected Neo Geo runtime, without changing the combo format or the emulator UI.
