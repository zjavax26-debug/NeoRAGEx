package com.neoragex.app.combo;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures button-state snapshots from a frame-synchronous emulation callback.
 *
 * The caller supplies the emulated frame number and the complete logical button
 * mask for the selected player. Only changes are stored; the first sampled state
 * is always stored at frame zero. This class performs no disk I/O.
 */
public final class ComboRecorder {
    public enum State {
        IDLE,
        RECORDING
    }

    private State state = State.IDLE;
    private String name;
    private String gameId;
    private int player;
    private double frameRateHz;

    private long firstFrame = -1;
    private long lastFrame = -1;
    private int lastButtons;
    private final ArrayList<ComboSequence.Event> events = new ArrayList<>();

    /** Start a fresh recording. The first emulated frame is set by recordFrame(). */
    public synchronized void start(
            String name,
            String gameId,
            int player,
            double frameRateHz) {

        if (state == State.RECORDING) {
            throw new IllegalStateException("A combo recording is already active");
        }

        // Validate metadata before gameplay begins.
        new ComboSequence(
                name,
                gameId,
                player,
                frameRateHz,
                1,
                java.util.Collections.singletonList(new ComboSequence.Event(0, 0)));

        this.name = name.trim();
        this.gameId = gameId;
        this.player = player;
        this.frameRateHz = frameRateHz;

        firstFrame = -1;
        lastFrame = -1;
        lastButtons = 0;
        events.clear();
        state = State.RECORDING;
    }

    /**
     * Submit the complete button state for one emulated frame.
     *
     * @return true when this sample added a state-change event, false when the
     *         held-button state is unchanged from the previous sampled frame.
     */
    public synchronized boolean recordFrame(long emulatedFrame, int buttons) {
        requireRecording();

        if (emulatedFrame < 0) {
            throw new IllegalArgumentException("emulatedFrame cannot be negative");
        }
        if ((buttons & ~ComboSequence.ALL_BUTTONS) != 0) {
            throw new IllegalArgumentException("buttons contains unsupported bits");
        }
        if (lastFrame >= 0 && emulatedFrame <= lastFrame) {
            throw new IllegalArgumentException("emulated frame numbers must increase");
        }

        if (firstFrame < 0) {
            firstFrame = emulatedFrame;
            lastButtons = buttons;
            lastFrame = emulatedFrame;
            events.add(new ComboSequence.Event(0, buttons));
            return true;
        }

        lastFrame = emulatedFrame;
        if (buttons == lastButtons) {
            return false;
        }

        long offset = emulatedFrame - firstFrame;
        if (offset > Integer.MAX_VALUE - 1L) {
            throw new IllegalStateException("Combo recording exceeds the supported frame duration");
        }

        events.add(new ComboSequence.Event((int) offset, buttons));
        lastButtons = buttons;
        return true;
    }

    /**
     * Finish the recording and return an immutable sequence.
     * The duration includes the last frame supplied to recordFrame().
     */
    public synchronized ComboSequence finish() {
        requireRecording();
        if (firstFrame < 0 || lastFrame < firstFrame) {
            throw new IllegalStateException("Cannot finish a recording with no captured frames");
        }

        long duration = lastFrame - firstFrame + 1L;
        if (duration > Integer.MAX_VALUE) {
            throw new IllegalStateException("Combo recording exceeds the supported frame duration");
        }

        ComboSequence result = new ComboSequence(
                name,
                gameId,
                player,
                frameRateHz,
                (int) duration,
                new ArrayList<>(events));

        clear();
        return result;
    }

    /** Discard the active recording without saving it. */
    public synchronized void cancel() {
        if (state == State.RECORDING) {
            clear();
        }
    }

    public synchronized State getState() {
        return state;
    }

    /** Number of emulated frames captured so far, or zero before the first frame. */
    public synchronized long getCapturedFrameCount() {
        if (firstFrame < 0 || lastFrame < firstFrame) {
            return 0;
        }
        return lastFrame - firstFrame + 1L;
    }

    /** Number of state changes stored so far. */
    public synchronized int getEventCount() {
        return events.size();
    }

    private void requireRecording() {
        if (state != State.RECORDING) {
            throw new IllegalStateException("No combo recording is active");
        }
    }

    private void clear() {
        state = State.IDLE;
        name = null;
        gameId = null;
        player = 0;
        frameRateHz = 0.0;
        firstFrame = -1;
        lastFrame = -1;
        lastButtons = 0;
        events.clear();
    }
}
