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

The first internal playback path is implemented in the MAME `neoragexcombo` plugin. Open **Plugin Options → NeoRAGEx Combo Recorder**, then select a saved combo listed for the currently running game. After selecting it, press the on-screen **GAME** button to dismiss the MAME menu and return to gameplay; MAME ignores emulated-game inputs while its menus are displayed. Playback advances on emulated frames after the menu is closed. Touch a game control while gameplay is running to cancel.

Playback uses MAME's frame-complete callback and the emulated system's digital I/O fields. The plugin applies the frame-zero state before the next game frame, applies subsequent state changes at their recorded frame offsets, and clears programmatic field values when playback completes or is stopped. A manual host input matching one of the selected player's configured controls cancels playback so the touch controller or physical controller takes over again.

Only combos matching the current MAME game short name are listed. The first implementation selects a combo from the MAME plugin menu; connecting the controller's AD/CB buttons to macro slots is still pending. Frame timing, cancellation and repeated playback still require validation on the Android device.

## Playback destinations

**Inside NeoRAGEx:** the intended path is to inject input events at emulation frame boundaries. This is the timing-accurate path.

**External Android apps:** the overlay converts frame intervals into timed touch gestures using a per-app control-layout profile. This is a best-effort time-based replay, not frame-synchronous TAS playback. The overlay must release active gestures on completion or cancellation. Universal detection of manual touches in arbitrary third-party apps still needs device-level validation.
