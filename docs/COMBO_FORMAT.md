# Combo file format

NeoRAGEx stores recordings as versioned JSON files using the `.ngcombo.json` extension.

## Format rules

- `format` is `neoragex.combo`; `schemaVersion` is currently `1`.
- A sequence identifies the Neo Geo game short name, player, emulated frame rate and total duration in frames.
- Events are ordered snapshots of the complete button state, not individual press/release commands.
- An event changes the active state at its frame. Buttons stay held until the next event.
- Multiple buttons can be held together in one event.
- `SELECT` represents the Neo Geo AES controller's Select input; `COIN` represents an arcade credit input. They are separate logical controls.
- MAME's first and second arcade coin slots are captured as Player 1 `COIN` and Player 2 `COIN`, respectively.
- Redundant states are omitted by the recorder. Playback starts with no buttons held and releases every button when the sequence ends.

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
    { "frame": 17, "buttons": ["RIGHT"] },
    { "frame": 14, "buttons": ["RIGHT", "A", "C"] },
    { "frame": 12, "buttons": ["RIGHT"] },
    { "frame": 20, "buttons": [] }
  ]
}
```

## Playback destinations

**Inside NeoRAGEx:** events are injected at emulation frame boundaries. This is the timing-accurate path.

**External Android apps:** the overlay converts frame intervals into timed touch gestures using a per-app control-layout profile. This is a best-effort time-based replay, not frame-synchronous TAS playback. The overlay must release active gestures on completion or cancellation. Universal detection of manual touches in arbitrary third-party apps still needs device-level validation.
