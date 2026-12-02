package com.neoragex.app.combo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable, device-independent recording of Neo Geo button states by emulated frame.
 *
 * Events are snapshots: the listed buttons remain held until the next event changes
 * the state. A playback implementation must release all buttons after durationFrames.
 */
public final class ComboSequence {
    public static final String FORMAT_ID = "neoragex.combo";
    public static final int SCHEMA_VERSION = 1;
    public static final String SYSTEM_ID = "neogeo";

    public static final int UP = 1 << 0;
    public static final int DOWN = 1 << 1;
    public static final int LEFT = 1 << 2;
    public static final int RIGHT = 1 << 3;
    public static final int A = 1 << 4;
    public static final int B = 1 << 5;
    public static final int C = 1 << 6;
    public static final int D = 1 << 7;
    public static final int START = 1 << 8;
    public static final int SELECT = 1 << 9;
    public static final int COIN = 1 << 10;

    public static final int ALL_BUTTONS =
            UP | DOWN | LEFT | RIGHT | A | B | C | D | START | SELECT | COIN;

    private final String name;
    private final String gameId;
    private final int player;
    private final double frameRateHz;
    private final int durationFrames;
    private final List<Event> events;

    public ComboSequence(
            String name,
            String gameId,
            int player,
            double frameRateHz,
            int durationFrames,
            List<Event> events) {

        this.name = requireText(name, "name", 64);
        this.gameId = requireGameId(gameId);

        if (player != 1 && player != 2) {
            throw new IllegalArgumentException("player must be 1 or 2");
        }
        if (!Double.isFinite(frameRateHz) || frameRateHz <= 0.0 || frameRateHz > 1000.0) {
            throw new IllegalArgumentException("frameRateHz must be between 0 and 1000");
        }
        if (durationFrames < 1) {
            throw new IllegalArgumentException("durationFrames must be positive");
        }
        if (events == null) {
            throw new IllegalArgumentException("events cannot be null");
        }

        ArrayList<Event> copy = new ArrayList<>(events.size());
        int previousFrame = -1;
        for (Event event : events) {
            if (event == null) {
                throw new IllegalArgumentException("events cannot contain null entries");
            }
            if (event.getFrame() <= previousFrame) {
                throw new IllegalArgumentException("event frames must be strictly increasing");
            }
            if (event.getFrame() >= durationFrames) {
                throw new IllegalArgumentException("event frame is outside the sequence duration");
            }
            copy.add(event);
            previousFrame = event.getFrame();
        }

        this.player = player;
        this.frameRateHz = frameRateHz;
        this.durationFrames = durationFrames;
        this.events = Collections.unmodifiableList(copy);
    }

    public String getName() {
        return name;
    }

    public String getGameId() {
        return gameId;
    }

    public int getPlayer() {
        return player;
    }

    public double getFrameRateHz() {
        return frameRateHz;
    }

    public int getDurationFrames() {
        return durationFrames;
    }

    public List<Event> getEvents() {
        return events;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null) {
            throw new IllegalArgumentException(field + " cannot be null");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " must contain 1-" + maxLength + " characters");
        }
        return trimmed;
    }

    private static String requireGameId(String value) {
        String id = requireText(value, "gameId", 64);
        if (!id.matches("[a-z0-9][a-z0-9_-]*")) {
            throw new IllegalArgumentException("gameId must be a MAME-style lowercase short name");
        }
        return id;
    }

    /** One complete button-state snapshot at a frame offset from the recording start. */
    public static final class Event {
        private final int frame;
        private final int buttons;

        public Event(int frame, int buttons) {
            if (frame < 0) {
                throw new IllegalArgumentException("frame cannot be negative");
            }
            if ((buttons & ~ALL_BUTTONS) != 0) {
                throw new IllegalArgumentException("buttons contains unsupported bits");
            }
            this.frame = frame;
            this.buttons = buttons;
        }

        public int getFrame() {
            return frame;
        }

        public int getButtons() {
            return buttons;
        }
    }
}
