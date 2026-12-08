package com.neoragex.app.emu;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.SparseArray;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.libsdl.app.SDLActivity;

import java.util.HashSet;
import java.util.Set;

/**
 * Neo Geo touch controls.
 *
 * The left control is an eight-way virtual arcade stick. The right cluster
 * contains A and D plus two chord controls: AD and CB. The MAME combo plugin
 * recognizes those chords as the two saved-combo macro slots during gameplay.
 */
public final class VirtualGamepadView extends View {
    private static final int KEY_UP = KeyEvent.KEYCODE_DPAD_UP;
    private static final int KEY_DOWN = KeyEvent.KEYCODE_DPAD_DOWN;
    private static final int KEY_LEFT = KeyEvent.KEYCODE_DPAD_LEFT;
    private static final int KEY_RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT;

    private static final int KEY_A = KeyEvent.KEYCODE_CTRL_LEFT;
    private static final int KEY_B = KeyEvent.KEYCODE_ALT_LEFT;
    private static final int KEY_C = KeyEvent.KEYCODE_SPACE;
    private static final int KEY_D = KeyEvent.KEYCODE_SHIFT_LEFT;

    private static final int KEY_START = KeyEvent.KEYCODE_1;
    private static final int KEY_COIN = KeyEvent.KEYCODE_5;
    private static final int KEY_MENU = KeyEvent.KEYCODE_TAB;
    private static final int KEY_MENU_SELECT = KeyEvent.KEYCODE_ENTER;
    private static final int KEY_MENU_BACK = KeyEvent.KEYCODE_ESCAPE;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SparseArray<Set<Integer>> pointerKeys = new SparseArray<>();
    private final Set<Integer> pressedKeys = new HashSet<>();
    private final Set<Integer> joystickKeys = new HashSet<>();
    private static final long UI_KEY_PULSE_MS = 85L;
    private static final long UI_ACTION_DEBOUNCE_MS = 180L;

    private final Handler uiKeyHandler = new Handler(Looper.getMainLooper());
    private final Set<Integer> menuPointers = new HashSet<>();
    private final Set<Integer> menuActionPointers = new HashSet<>();

    private int pendingUiKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    private Runnable pendingUiKeyRelease;
    private long lastUiActionTimeMs;

    private int joystickPointerId = -1;
    private float joystickOffsetX;
    private float joystickOffsetY;
    private boolean menuMode;

    public VirtualGamepadView(Context context) {
        super(context);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(true);
        setWillNotDraw(false);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        if (width <= 0f || height <= 0f) {
            return;
        }

        drawArcadeJoystick(canvas);
        drawActionCluster(canvas);
        drawTopUtilityButtons(canvas);
        drawMenuButton(canvas);
    }

    private void drawArcadeJoystick(Canvas canvas) {
        float centerX = joystickCenterX();
        float centerY = getHeight() * 0.72f;
        float radius = joystickRadius();

        // Outer metal rim and dark socket.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x65000000);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, radius * 0.045f));
        paint.setColor(0xD9FFFFFF);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStrokeWidth(Math.max(1f, radius * 0.018f));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(centerX, centerY, radius * 0.78f, paint);

        // The blue cap follows the finger but remains inside the socket.
        float capX = centerX + joystickOffsetX;
        float capY = centerY + joystickOffsetY;
        float capRadius = radius * 0.53f;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xA62B75B9);
        canvas.drawCircle(capX, capY, capRadius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, radius * 0.035f));
        paint.setColor(0xD9D7EDFF);
        canvas.drawCircle(capX, capY, capRadius, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x3DFFFFFF);
        canvas.drawCircle(capX - capRadius * 0.24f, capY - capRadius * 0.28f,
                capRadius * 0.24f, paint);
    }

    private void drawActionCluster(Canvas canvas) {
        float centerX = actionClusterCenterX();
        float radius = actionButtonRadius();
        float middleY = getHeight() * 0.62f;
        float sideOffset = radius * 1.58f;

        // AD and CB are displayed as chord controls. The combo plugin watches
        // their simultaneous key states and launches the assigned macro slots.
        drawActionButton(canvas, centerX, getHeight() * 0.45f, radius,
                "AD", isChordPressed(KEY_A, KEY_D));
        drawActionButton(canvas, centerX - sideOffset, middleY, radius,
                "A", pressedKeys.contains(KEY_A));
        drawActionButton(canvas, centerX + sideOffset, middleY, radius,
                "D", pressedKeys.contains(KEY_D));
        drawActionButton(canvas, centerX, getHeight() * 0.79f, radius,
                "CB", isChordPressed(KEY_C, KEY_B));
    }

    private void drawActionButton(Canvas canvas, float centerX, float centerY,
                                  float radius, String label, boolean pressed) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pressed ? 0xA84F9CE8 : 0x65000000);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, radius * 0.055f));
        paint.setColor(pressed ? 0xFFFFFFFF : 0xCCFFFFFF);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(radius * (label.length() == 1 ? 0.82f : 0.58f));
        paint.setColor(0xFFFFFFFF);
        float textY = centerY - (paint.ascent() + paint.descent()) * 0.5f;
        canvas.drawText(label, centerX - paint.measureText(label) * 0.5f, textY, paint);
    }

    private void drawMenuButton(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        float centerX = menuButtonCenterX();
        float centerY = menuButtonCenterY();
        float buttonWidth = menuButtonWidth();
        float buttonHeight = menuButtonHeight();
        RectF bounds = new RectF(centerX - buttonWidth * 0.5f,
                centerY - buttonHeight * 0.5f,
                centerX + buttonWidth * 0.5f,
                centerY + buttonHeight * 0.5f);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(menuMode ? 0xEFFFFFFF : 0xB0000000);
        canvas.drawRoundRect(bounds, buttonHeight * 0.45f,
                buttonHeight * 0.45f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, buttonHeight * 0.055f));
        paint.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(bounds, buttonHeight * 0.45f,
                buttonHeight * 0.45f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(buttonHeight * 0.48f);
        paint.setColor(menuMode ? 0xFF202020 : 0xFFFFFFFF);
        String label = menuMode ? "GAME" : "MENU";
        float textY = centerY - (paint.ascent() + paint.descent()) * 0.5f;
        canvas.drawText(label, centerX - paint.measureText(label) * 0.5f, textY, paint);
    }

    private void drawPillButton(Canvas canvas, float centerX, float centerY,
                                float width, float height, String label, int keyCode) {
        boolean pressed = pressedKeys.contains(keyCode) || pendingUiKeyCode == keyCode;
        RectF bounds = new RectF(centerX - width * 0.5f, centerY - height * 0.5f,
                centerX + width * 0.5f, centerY + height * 0.5f);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pressed ? 0xCFFFFFFF : 0x65000000);
        canvas.drawRoundRect(bounds, height * 0.45f, height * 0.45f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, height * 0.06f));
        paint.setColor(pressed ? 0xFFFFFFFF : 0xBFFFFFFF);
        canvas.drawRoundRect(bounds, height * 0.45f, height * 0.45f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(height * 0.43f);
        paint.setColor(pressed ? 0xFF202020 : 0xFFFFFFFF);
        float textY = centerY - (paint.ascent() + paint.descent()) * 0.5f;
        canvas.drawText(label, centerX - paint.measureText(label) * 0.5f, textY, paint);
    }

    private float joystickRadius() {
        return Math.min(getHeight() * 0.135f, getWidth() * 0.095f);
    }

    private float joystickCenterX() {
        float width = getWidth();
        float height = getHeight();
        float gameWidth = Math.min(width, height * (4f / 3f));
        float leftMargin = (width - gameWidth) * 0.5f;
        float radius = joystickRadius();
        float proposed = leftMargin + gameWidth * 0.06f;
        return Math.max(radius + 8f, Math.min(proposed, width * 0.32f));
    }

    private float actionButtonRadius() {
        float height = getHeight();
        float gameWidth = Math.min(getWidth(), height * (4f / 3f));
        float rightMargin = (getWidth() - gameWidth) * 0.5f;
        float desired = height * 0.078f;
        if (rightMargin > 0f) {
            return Math.min(desired, Math.max(height * 0.043f, rightMargin * 0.19f));
        }
        return Math.min(desired, height * 0.07f);
    }

    private float actionClusterCenterX() {
        float width = getWidth();
        float height = getHeight();
        float gameWidth = Math.min(width, height * (4f / 3f));
        float rightMargin = (width - gameWidth) * 0.5f;
        return rightMargin >= height * 0.10f
                ? width - rightMargin * 0.52f
                : width * 0.86f;
    }

    private float leftSideMargin() {
        float width = getWidth();
        float gameWidth = Math.min(width, getHeight() * (4f / 3f));
        return (width - gameWidth) * 0.5f;
    }

    private float utilityButtonWidth() {
        float margin = leftSideMargin();
        float height = getHeight();
        return margin >= height * 0.10f
                ? Math.min(height * 0.18f, margin * 0.42f)
                : Math.min(height * 0.16f, getWidth() * 0.12f);
    }

    private float utilityButtonCenterX(boolean coin) {
        float margin = leftSideMargin();
        if (margin >= getHeight() * 0.10f) {
            return margin * (coin ? 0.70f : 0.22f);
        }
        return getWidth() * (coin ? 0.23f : 0.10f);
    }

    private float utilityButtonCenterY() {
        return getHeight() * 0.13f;
    }

    private void drawTopUtilityButtons(Canvas canvas) {
        float buttonWidth = utilityButtonWidth();
        float buttonHeight = getHeight() * 0.062f;
        float centerY = utilityButtonCenterY();
        drawPillButton(canvas, utilityButtonCenterX(false), centerY,
                buttonWidth, buttonHeight, menuMode ? "OK" : "START",
                menuMode ? KEY_MENU_SELECT : KEY_START);
        drawPillButton(canvas, utilityButtonCenterX(true), centerY,
                buttonWidth, buttonHeight, menuMode ? "BACK" : "COIN",
                menuMode ? KEY_MENU_BACK : KEY_COIN);
    }

    private float menuButtonWidth() {
        // Match the top utility buttons so the menu toggle fits in the
        // letterboxed side area instead of covering MAME pop-up messages.
        return utilityButtonWidth();
    }

    private float menuButtonHeight() {
        return getHeight() * 0.062f;
    }

    private float menuButtonCenterX() {
        float margin = leftSideMargin();
        if (margin >= getHeight() * 0.10f) {
            // Mirror the right-side utility-button position.
            return getWidth() - margin * 0.70f;
        }
        // On screens without a useful side margin, keep it inside the
        // upper-right corner with a small edge inset.
        return getWidth() * 0.90f;
    }

    private float menuButtonCenterY() {
        return utilityButtonCenterY();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int actionIndex = event.getActionIndex();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int pointerId = event.getPointerId(actionIndex);
                float x = event.getX(actionIndex);
                float y = event.getY(actionIndex);

                if (isMenuButtonAt(x, y)) {
                    boolean alreadyPressed = !menuPointers.isEmpty();
                    menuPointers.add(pointerId);
                    pointerKeys.remove(pointerId);
                    if (!alreadyPressed) {
                        toggleMenuMode();
                    }
                } else if (menuMode && isUtilityButtonAt(x, y, false)) {
                    menuActionPointers.add(pointerId);
                    pulseUiKey(KEY_MENU_SELECT);
                } else if (menuMode && isUtilityButtonAt(x, y, true)) {
                    menuActionPointers.add(pointerId);
                    pulseUiKey(KEY_MENU_BACK);
                } else if (joystickPointerId == -1 && isJoystickTouchAt(x, y)) {
                    joystickPointerId = pointerId;
                    updateJoystick(x, y);
                } else {
                    updateButtonPointer(pointerId, x, y);
                }
                break;
            }

            case MotionEvent.ACTION_MOVE:
                updateAllPointers(event, -1);
                break;

            case MotionEvent.ACTION_POINTER_UP: {
                int pointerId = event.getPointerId(actionIndex);
                releasePointer(pointerId);
                updateAllPointers(event, actionIndex);
                break;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                releaseAllPointers();
                break;

            default:
                break;
        }

        synchronizeNativeKeys();
        invalidate();
        return true;
    }

    private boolean isMenuButtonAt(float x, float y) {
        float centerX = menuButtonCenterX();
        float centerY = menuButtonCenterY();
        float halfWidth = menuButtonWidth() * 0.62f;
        float halfHeight = menuButtonHeight() * 0.85f;
        return isInsideRect(x, y, centerX, centerY, halfWidth, halfHeight);
    }

    private boolean isUtilityButtonAt(float x, float y, boolean coin) {
        float centerX = utilityButtonCenterX(coin);
        float centerY = utilityButtonCenterY();
        float halfWidth = utilityButtonWidth() * 0.58f;
        float halfHeight = getHeight() * 0.062f * 0.70f;
        return isInsideRect(x, y, centerX, centerY, halfWidth, halfHeight);
    }

    private boolean isJoystickTouchAt(float x, float y) {
        return isInsideCircle(x, y, joystickCenterX(), getHeight() * 0.72f,
                joystickRadius() * 1.18f);
    }

    private void updateAllPointers(MotionEvent event, int excludedIndex) {
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (i == excludedIndex) {
                continue;
            }
            int pointerId = event.getPointerId(i);
            if (pointerId == joystickPointerId) {
                updateJoystick(event.getX(i), event.getY(i));
            } else if (!menuPointers.contains(pointerId)
                    && !menuActionPointers.contains(pointerId)) {
                updateButtonPointer(pointerId, event.getX(i), event.getY(i));
            }
        }
    }

    private void updateJoystick(float x, float y) {
        float dx = x - joystickCenterX();
        float dy = y - getHeight() * 0.72f;
        float maxOffset = joystickRadius() * 0.42f;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);

        if (distance > maxOffset && distance > 0f) {
            float scale = maxOffset / distance;
            dx *= scale;
            dy *= scale;
            distance = maxOffset;
        }

        joystickOffsetX = dx;
        joystickOffsetY = dy;
        joystickKeys.clear();

        float deadZone = joystickRadius() * 0.20f;
        if (distance <= deadZone) {
            return;
        }

        // Eight-way arcade directions with a small neutral dead zone.
        if (Math.abs(dx) >= Math.abs(dy) * 0.48f) {
            joystickKeys.add(dx < 0f ? KEY_LEFT : KEY_RIGHT);
        }
        if (Math.abs(dy) >= Math.abs(dx) * 0.48f) {
            joystickKeys.add(dy < 0f ? KEY_UP : KEY_DOWN);
        }
    }

    private void updateButtonPointer(int pointerId, float x, float y) {
        Set<Integer> keys = findButtonsAt(x, y);
        if (keys.isEmpty()) {
            pointerKeys.remove(pointerId);
        } else {
            pointerKeys.put(pointerId, keys);
        }
    }

    private Set<Integer> findButtonsAt(float x, float y) {
        Set<Integer> keys = new HashSet<>();
        float centerX = actionClusterCenterX();
        float radius = actionButtonRadius();
        float middleY = getHeight() * 0.62f;
        float sideOffset = radius * 1.58f;

        if (isInsideCircle(x, y, centerX, getHeight() * 0.45f, radius * 1.18f)) {
            keys.add(KEY_A);
            keys.add(KEY_D);
        }
        if (isInsideCircle(x, y, centerX - sideOffset, middleY, radius * 1.18f)) {
            keys.add(KEY_A);
        }
        if (isInsideCircle(x, y, centerX + sideOffset, middleY, radius * 1.18f)) {
            keys.add(KEY_D);
        }
        if (isInsideCircle(x, y, centerX, getHeight() * 0.79f, radius * 1.18f)) {
            keys.add(KEY_C);
            keys.add(KEY_B);
        }

        float utilityY = utilityButtonCenterY();
        float utilityHeight = getHeight() * 0.062f;
        float utilityWidth = utilityButtonWidth();
        if (!menuMode) {
            if (isInsideRect(x, y, utilityButtonCenterX(false), utilityY,
                    utilityWidth * 0.58f, utilityHeight * 0.70f)) {
                keys.add(KEY_START);
            }
            if (isInsideRect(x, y, utilityButtonCenterX(true), utilityY,
                    utilityWidth * 0.58f, utilityHeight * 0.70f)) {
                keys.add(KEY_COIN);
            }
        }
        return keys;
    }

    private void releasePointer(int pointerId) {
        pointerKeys.remove(pointerId);
        menuPointers.remove(pointerId);
        menuActionPointers.remove(pointerId);
        if (pointerId == joystickPointerId) {
            joystickPointerId = -1;
            joystickOffsetX = 0f;
            joystickOffsetY = 0f;
            joystickKeys.clear();
        }
    }

    private void releaseAllPointers() {
        pointerKeys.clear();
        menuPointers.clear();
        menuActionPointers.clear();
        joystickPointerId = -1;
        joystickOffsetX = 0f;
        joystickOffsetY = 0f;
        joystickKeys.clear();
    }

    /**
     * Send one short key pulse for MAME UI actions. Holding Enter/Escape while
     * a finger remains down can auto-repeat through several menu rows.
     */
    private void pulseUiKey(int keyCode) {
        if (SDLActivity.mBrokenLibraries) {
            return;
        }

        long now = SystemClock.uptimeMillis();
        if (lastUiActionTimeMs != 0L
                && now - lastUiActionTimeMs < UI_ACTION_DEBOUNCE_MS) {
            return;
        }
        lastUiActionTimeMs = now;

        cancelPendingUiKeyPulse();
        SDLActivity.onNativeKeyDown(keyCode);
        pendingUiKeyCode = keyCode;

        pendingUiKeyRelease = () -> {
            if (!SDLActivity.mBrokenLibraries) {
                SDLActivity.onNativeKeyUp(keyCode);
            }
            if (pendingUiKeyCode == keyCode) {
                pendingUiKeyCode = KeyEvent.KEYCODE_UNKNOWN;
                pendingUiKeyRelease = null;
            }
            invalidate();
        };
        uiKeyHandler.postDelayed(pendingUiKeyRelease, UI_KEY_PULSE_MS);
        invalidate();
    }

    private void cancelPendingUiKeyPulse() {
        if (pendingUiKeyRelease != null) {
            uiKeyHandler.removeCallbacks(pendingUiKeyRelease);
            if (!SDLActivity.mBrokenLibraries) {
                SDLActivity.onNativeKeyUp(pendingUiKeyCode);
            }
        }
        pendingUiKeyRelease = null;
        pendingUiKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    }

    private void toggleMenuMode() {
        // Release held game controls but keep the MENU pointer registered until
        // the finger is lifted, preventing a second toggle during multi-touch.
        pointerKeys.clear();
        joystickPointerId = -1;
        joystickOffsetX = 0f;
        joystickOffsetY = 0f;
        joystickKeys.clear();
        releasePressedKeys();

        // The MENU key is deliberately not pulsed here. synchronizeNativeKeys()
        // keeps TAB down for the full MENU touch, so MAME can sample it on a
        // frame instead of missing an immediate down/up pair.
        menuMode = !menuMode;
        invalidate();
    }

    private boolean isChordPressed(int first, int second) {
        return pressedKeys.contains(first) && pressedKeys.contains(second);
    }

    private void synchronizeNativeKeys() {
        Set<Integer> nextPressedKeys = new HashSet<>(joystickKeys);
        for (int i = 0; i < pointerKeys.size(); i++) {
            Set<Integer> keys = pointerKeys.valueAt(i);
            if (keys != null) {
                nextPressedKeys.addAll(keys);
            }
        }

        // Treat MENU exactly like a held virtual key. It is released when the
        // last finger leaves the MENU hit area (ACTION_POINTER_UP/ACTION_UP).
        if (!menuPointers.isEmpty()) {
            nextPressedKeys.add(KEY_MENU);
        }

        if (!SDLActivity.mBrokenLibraries) {
            for (Integer keyCode : pressedKeys) {
                if (!nextPressedKeys.contains(keyCode)) {
                    SDLActivity.onNativeKeyUp(keyCode);
                }
            }
            for (Integer keyCode : nextPressedKeys) {
                if (!pressedKeys.contains(keyCode)) {
                    SDLActivity.onNativeKeyDown(keyCode);
                }
            }
        }

        pressedKeys.clear();
        pressedKeys.addAll(nextPressedKeys);
    }

    private void releasePressedKeys() {
        if (!SDLActivity.mBrokenLibraries) {
            for (Integer keyCode : pressedKeys) {
                SDLActivity.onNativeKeyUp(keyCode);
            }
        }
        pressedKeys.clear();
    }

    private void releaseActiveKeys() {
        releaseAllPointers();
        releasePressedKeys();
    }

    private static boolean isInsideCircle(float x, float y, float centerX,
                                          float centerY, float radius) {
        float dx = x - centerX;
        float dy = y - centerY;
        return dx * dx + dy * dy <= radius * radius;
    }

    private static boolean isInsideRect(float x, float y, float centerX, float centerY,
                                        float halfWidth, float halfHeight) {
        return Math.abs(x - centerX) <= halfWidth
                && Math.abs(y - centerY) <= halfHeight;
    }

    public void releaseAllKeys() {
        cancelPendingUiKeyPulse();
        releaseActiveKeys();
        invalidate();
    }
}
