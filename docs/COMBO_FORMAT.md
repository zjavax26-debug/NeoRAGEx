# Combo file format

NeoRAGEx stores recordings as versioned JSON files using the `.ngcombo.json` extension.

## Format rules

- `format` is `neoragex.combo`; `schemaVersion` is currently `1`.
- A sequence identifies the Neo Geo game short name, player, emulated frame rate and total duration in frames.
- Events are ordered snapshots of the complete button state, not individual press/release commands.
- An event changes the active state at its frame. Buttons stay held until the next event changes the state.
- Multiple buttons can be held together in one event.
- `SELECT` represents the Neo Geo AES controller's Select input; `COIN` represents an arcade credit input. They are separate logical controls.
- MAME's first and second arcade coin slots are captured as Player 1 `COIN` and Player 2 `COIN`, respectively.
- Redundant states are omitted by the recorder. Playback starts from the first event at frame zero and releases programmatically held buttons when the sequence ends or is cancelled.

## Example

```json
{
  "format": "neoragex.combo",
  "schemaVersion": 1,
  "system": "neogeo",
  "gameId": "kof2002",
  "name": "Example combo",
  "player": 1,
  "frameRateHz": 59.1856,
  "durationFrames": 22,
  "events": [
    { "frame": 0, "buttons": ["COIN"] },
    { "frame": 2, "buttons": [] },
    { "frame": 4, "buttons": ["DOWN"] },
    { "frame": 8, "buttons": ["DOWN", "RIGHT"] },
    { "frame": 12, "buttons": ["RIGHT", "A", "C"] },
    { "frame": 17, "buttons": ["RIGHT"] },
    { "frame": 20, "buttons": [] }
  ]
}
```

## Internal playback

Internal playback is implemented in the MAME `neoragexcombo` plugin and has been confirmed on the Android device. Open **Plugin Options → NeoRAGEx Combo Recorder** to select a saved combo. After selecting it, press the on-screen **GAME** button to dismiss the MAME menu and return to gameplay; MAME ignores emulated-game inputs while its menus are displayed. Playback then advances on emulated frames. Touch a game control while gameplay is running to cancel.

## AD and CB macro slots

The MAME plugin can assign two saved combos for direct activation during gameplay:

- Highlight a saved combo and press **LEFT** to assign it to the **AD** slot.
- Highlight a saved combo and press **RIGHT** to assign it to the **CB** slot.
- Select the **Macro AD** or **Macro CB** row to clear that slot.
- The assignments are stored per game in `neoragex-combos/macro-slots.json` and survive emulator restarts.
- During gameplay, tap the on-screen **AD** or **CB** chord button to launch its assigned combo. AD is recognized as Player 1 A+D held together; CB is Player 1 C+B held together.
- The chord that launches a macro is ignored by manual-input cancellation until those buttons are released. Other manual controller input can still cancel playback.

These direct touch triggers are implemented in plugin version 0.6.0 and have been confirmed working on the Android device.

Playback uses MAME's frame-complete callback and the emulated system's digital I/O fields. The plugin applies the frame-zero state before the next game frame, applies subsequent state changes at their recorded frame offsets, and clears programmatic field values when playback completes or is stopped. A manual host input matching one of the selected player's configured controls cancels playback so the touch controller or physical controller takes over again.

Only combos matching the current MAME game short name are listed in the MAME plugin menu. Direct AD/CB macro triggers are available during gameplay. Device testing has confirmed that a saved combo can be played and moves the in-game character; extended repeatability tests across games and long sequences remain useful.

## Playback destinations

**Inside NeoRAGEx:** the intended path is to inject input events at emulation frame boundaries. This is the timing-accurate path.

**External Android apps:** the overlay converts frame intervals into timed touch gestures using a per-app control-layout profile. This is a best-effort time-based replay, not frame-synchronous TAS playback. The overlay must release active gestures on completion or cancellation. Universal detection of manual touches in arbitrary third-party apps still needs device-level validation.


## Android Combo Library management

The Android Combo Library supports:
- Viewing sequence metadata.
- Renaming a sequence without changing its internal file ID. This preserves references held by MAME's per-game AD/CB macro assignments.
- Importing a valid version-1 `.ngcombo.json` file as a new library item.
- Exporting a saved sequence as a portable `.ngcombo.json` file.
- Deleting a sequence after confirmation.

Imports are limited to 8 MB and are validated by the same versioned JSON codec used by the library. Export and import use Android's document picker; no broad storage permission is required.


## External Android macro overlay

NeoRAGEx can replay a saved combo in another Android emulator through an explicitly user-enabled Accessibility service. The user selects AD and/or CB combos, switches back to the target emulator, and calibrates the screen by dragging a marker onto each control position (directions, A/B/C/D, Start, Select and Coin). Profiles are stored separately by target package and screen orientation using normalized coordinates.

The floating AD/CB/STOP panel dispatches touch strokes in short sequential chunks. Hold durations are derived from the combo's emulated frame offsets and frame rate. Calibration covers UP, DOWN, LEFT, RIGHT, A, B, C, D, START, SELECT and COIN. This is approximate replay, not frame-synchronous playback: dispatch timing and the target emulator's own frame pacing can differ. STOP provides explicit cancellation. The service handles Android's gesture-cancel callback, but reliable cancellation by touching the target game still needs device-level validation. The service reads only foreground package names and does not request access to window content or screen text.
