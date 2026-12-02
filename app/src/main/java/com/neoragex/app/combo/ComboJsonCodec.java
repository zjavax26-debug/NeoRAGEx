package com.neoragex.app.combo;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** JSON encoder/decoder for the versioned NeoRAGEx combo format. */
public final class ComboJsonCodec {
    private ComboJsonCodec() {
    }

    public static String encode(ComboSequence sequence) throws JSONException {
        if (sequence == null) {
            throw new IllegalArgumentException("sequence cannot be null");
        }

        JSONObject root = new JSONObject();
        root.put("format", ComboSequence.FORMAT_ID);
        root.put("schemaVersion", ComboSequence.SCHEMA_VERSION);
        root.put("system", ComboSequence.SYSTEM_ID);
        root.put("gameId", sequence.getGameId());
        root.put("name", sequence.getName());
        root.put("player", sequence.getPlayer());
        root.put("frameRateHz", sequence.getFrameRateHz());
        root.put("durationFrames", sequence.getDurationFrames());

        JSONArray events = new JSONArray();
        for (ComboSequence.Event event : sequence.getEvents()) {
            JSONObject item = new JSONObject();
            item.put("frame", event.getFrame());
            item.put("buttons", encodeButtons(event.getButtons()));
            events.put(item);
        }
        root.put("events", events);
        return root.toString(2);
    }

    public static ComboSequence decode(String json) throws JSONException {
        if (json == null || json.trim().isEmpty()) {
            throw new JSONException("Combo JSON is empty");
        }

        JSONObject root = new JSONObject(json);
        if (!ComboSequence.FORMAT_ID.equals(root.getString("format"))) {
            throw new JSONException("Not a NeoRAGEx combo file");
        }
        int version = root.getInt("schemaVersion");
        if (version != ComboSequence.SCHEMA_VERSION) {
            throw new JSONException("Unsupported combo schema version: " + version);
        }
        if (!ComboSequence.SYSTEM_ID.equals(root.getString("system"))) {
            throw new JSONException("Unsupported system: " + root.getString("system"));
        }

        JSONArray encodedEvents = root.getJSONArray("events");
        java.util.ArrayList<ComboSequence.Event> events =
                new java.util.ArrayList<>(encodedEvents.length());

        for (int i = 0; i < encodedEvents.length(); i++) {
            JSONObject item = encodedEvents.getJSONObject(i);
            events.add(new ComboSequence.Event(
                    item.getInt("frame"),
                    decodeButtons(item.getJSONArray("buttons"))));
        }

        try {
            return new ComboSequence(
                    root.getString("name"),
                    root.getString("gameId"),
                    root.getInt("player"),
                    root.getDouble("frameRateHz"),
                    root.getInt("durationFrames"),
                    events);
        } catch (IllegalArgumentException exception) {
            throw new JSONException("Invalid combo sequence: " + exception.getMessage());
        }
    }

    private static JSONArray encodeButtons(int mask) {
        JSONArray buttons = new JSONArray();
        addButton(buttons, mask, ComboSequence.UP, "UP");
        addButton(buttons, mask, ComboSequence.DOWN, "DOWN");
        addButton(buttons, mask, ComboSequence.LEFT, "LEFT");
        addButton(buttons, mask, ComboSequence.RIGHT, "RIGHT");
        addButton(buttons, mask, ComboSequence.A, "A");
        addButton(buttons, mask, ComboSequence.B, "B");
        addButton(buttons, mask, ComboSequence.C, "C");
        addButton(buttons, mask, ComboSequence.D, "D");
        addButton(buttons, mask, ComboSequence.START, "START");
        addButton(buttons, mask, ComboSequence.SELECT, "SELECT");
        addButton(buttons, mask, ComboSequence.COIN, "COIN");
        return buttons;
    }

    private static void addButton(JSONArray target, int mask, int bit, String name) {
        if ((mask & bit) != 0) {
            target.put(name);
        }
    }

    private static int decodeButtons(JSONArray buttons) throws JSONException {
        int mask = 0;
        for (int i = 0; i < buttons.length(); i++) {
            String button = buttons.getString(i);
            int bit;
            switch (button) {
                case "UP": bit = ComboSequence.UP; break;
                case "DOWN": bit = ComboSequence.DOWN; break;
                case "LEFT": bit = ComboSequence.LEFT; break;
                case "RIGHT": bit = ComboSequence.RIGHT; break;
                case "A": bit = ComboSequence.A; break;
                case "B": bit = ComboSequence.B; break;
                case "C": bit = ComboSequence.C; break;
                case "D": bit = ComboSequence.D; break;
                case "START": bit = ComboSequence.START; break;
                case "SELECT": bit = ComboSequence.SELECT; break;
                case "COIN": bit = ComboSequence.COIN; break;
                default: throw new JSONException("Unknown button name: " + button);
            }
            if ((mask & bit) != 0) {
                throw new JSONException("Duplicate button name: " + button);
            }
            mask |= bit;
        }
        return mask;
    }
}
