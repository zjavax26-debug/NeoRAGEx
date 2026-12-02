package com.neoragex.app.emu;

import android.content.Context;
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
 * Lightweight, transparent Neo Geo touch controller.
 *
 * It sends MAME's documented default Player 1 keyboard bindings through
 * SDLActivity so the native MAME runtime receives normal SDL key events.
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

    private static final int[] ACTION_KEYS = { KEY_A, KEY_B, KEY_C, KEY_D };
    private static final String[] ACTION_LABELS = { "A", "B", "C", "D" };
    private static final float[] ACTION_X_RATIOS = { 0.65f, 0.75f, 0.85f, 0.95f };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SparseArray<Set<Integer>> pointerKeys = new SparseArray<>();
    private final Set<Integer> pressedKeys = new HashSet<>();
    private final Set<Integer> menuPointers = new HashSet<>();
    private boolean menuMode;

    public VirtualGamepadView(Context context) {
        super(context);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setClickable(true);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        if (width <= 0f || height <= 0f) {
            return;
        }

        float dpadX = width * 0.15f;
        float dpadY = height * 0.75f;
        float dpadOffset = height * 0.105f;
        float dpadRadius = Math.min(height * 0.073f, width * 0.05f);

        drawCircleButton(canvas, dpadX, dpadY - dpadOffset, dpadRadius, "▲", KEY_UP);
        drawCircleButton(canvas, dpadX, dpadY + dpadOffset, dpadRadius, "▼", KEY_DOWN);
        drawCircleButton(canvas, dpadX - dpadOffset, dpadY, dpadRadius, "◀", KEY_LEFT);
        drawCircleButton(canvas, dpadX + dpadOffset, dpadY, dpadRadius, "▶", KEY_RIGHT);

        float actionRadius = Math.min(height * 0.072f, width * 0.035f);
        float actionY = height * 0.75f;
        for (int i = 0; i < ACTION_KEYS.length; i++) {
            drawCircleButton(canvas, width * ACTION_X_RATIOS[i], actionY,
                    actionRadius, ACTION_LABELS[i], ACTION_KEYS[i]);
        }

        float utilityY = height * 0.91f;
        float utilityHeight = height * 0.064f;
        float utilityWidth = height * 0.16f;
        drawPillButton(canvas, width * 0.48f, utilityY,
                utilityWidth, utilityHeight, menuMode ? "OK" : "START",
                menuMode ? KEY_MENU_SELECT : KEY_START);
        drawPillButton(canvas, width * 0.59f, utilityY,
                utilityWidth, utilityHeight, menuMode ? "BACK" : "COIN",
                menuMode ? KEY_MENU_BACK : KEY_COIN);

        // Keep MENU in the upper-right black margin, clear of the Neo Geo HUD.
        drawMenuButton(canvas, menuButtonCenterX(width, height), height * 0.13f,
                menuButtonWidth(width, height), height * 0.085f);
    }

    private static float sideMargin(float width, float height) {
        return Math.max(0f, (width - height * (4f / 3f)) * 0.5f);
    }

    private static float menuButtonWidth(float width, float height) {
        float margin = sideMargin(width, height);
        if (margin >= height * 0.14f) {
            return Math.min(margin * 0.72f, height * 0.28f);
        }
        return Math.min(width * 0.14f, height * 0.18f);
    }

    private static float menuButtonCenterX(float width, float height) {
        float margin = sideMargin(width, height);
        return margin >= height * 0.14f ? width - margin * 0.5f : width * 0.90f;
    }

    private void drawMenuButton(Canvas canvas, float centerX, float centerY,
                                float width, float height) {
        RectF bounds = new RectF(centerX - width * 0.5f, centerY - height * 0.5f,
                centerX + width * 0.5f, centerY + height * 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(menuMode ? 0xEFFFFFFF : 0xB0000000);
        canvas.drawRoundRect(bounds, height * 0.45f, height * 0.45f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, height * 0.055f));
        paint.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(bounds, height * 0.45f, height * 0.45f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(height * 0.48f);
        paint.setColor(menuMode ? 0xFF202020 : 0xFFFFFFFF);
        String label = menuMode ? "GAME" : "MENU";
        float textY = centerY - (paint.ascent() + paint.descent()) * 0.5f;
        canvas.drawText(label, centerX - paint.measureText(label) * 0.5f, textY, paint);
    }

    private void drawCircleButton(Canvas canvas, float centerX, float centerY,
                                  float radius, String label, int keyCode) {
        boolean pressed = pressedKeys.contains(keyCode);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pressed ? 0xCFFFFFFF : 0x65000000);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, radius * 0.075f));
        paint.setColor(pressed ? 0xFFFFFFFF : 0xBFFFFFFF);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(radius * 0.9f);
        paint.setColor(pressed ? 0xFF202020 : 0xFFFFFFFF);
        float textY = centerY - (paint.ascent() + paint.descent()) * 0.5f;
        canvas.drawText(label, centerX - paint.measureText(label) * 0.5f, textY, paint);
    }

    private void drawPillButton(Canvas canvas, float centerX, float centerY,
                                float width, float height, String label, int keyCode) {
        boolean pressed = pressedKeys.contains(keyCode);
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
                } else {
                    updatePointer(pointerId, x, y);
                }
                break;
            }

            case MotionEvent.ACTION_MOVE:
                updateAllPointers(event, -1);
                break;

            case MotionEvent.ACTION_POINTER_UP: {
                int pointerId = event.getPointerId(actionIndex);
                pointerKeys.remove(pointerId);
                menuPointers.remove(pointerId);
                updateAllPointers(event, actionIndex);
                break;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                pointerKeys.clear();
                menuPointers.clear();
                break;

            default:
                break;
        }

        synchronizeNativeKeys();
        invalidate();
        return true;
    }

    private boolean isMenuButtonAt(float x, float y) {
        float width = getWidth();
        float height = getHeight();
        float hitWidth = menuButtonWidth(width, height) * 0.60f;
        float hitHeight = height * 0.07f;
        return isInsideRect(x, y, width * 0.90f, height * 0.13f,
                hitWidth, hitHeight);
    }

    private void updateAllPointers(MotionEvent event, int excludedIndex) {
        for (int i = 0; i < event.getPointerCount(); i++) {
            if (i == excludedIndex) {
                continue;
            }
            int pointerId = event.getPointerId(i);
            if (!menuPointers.contains(pointerId)) {
                updatePointer(pointerId, event.getX(i), event.getY(i));
            }
        }
    }

    private void updatePointer(int pointerId, float x, float y) {
        Set<Integer> keys = findKeysAt(x, y);
        if (keys.isEmpty()) {
            pointerKeys.remove(pointerId);
        } else {
            pointerKeys.put(pointerId, keys);
        }
    }

    private Set<Integer> findKeysAt(float x, float y) {
        Set<Integer> result = new HashSet<>();
        float width = getWidth();
        float height = getHeight();
        if (width <= 0f || height <= 0f) {
            return result;
        }

        // A circular directional zone supports diagonal directions as well.
        float dpadX = width * 0.15f;
        float dpadY = height * 0.75f;
        float deltaX = x - dpadX;
        float deltaY = y - dpadY;
        float dpadExtent = height * 0.19f;
        if ((deltaX * deltaX) + (deltaY * deltaY) <= dpadExtent * dpadExtent) {
            float threshold = height * 0.032f;
            if (Math.abs(deltaX) > threshold
                    && Math.abs(deltaX) >= Math.abs(deltaY) * 0.5f) {
                result.add(deltaX < 0f ? KEY_LEFT : KEY_RIGHT);
            }
            if (Math.abs(deltaY) > threshold
                    && Math.abs(deltaY) >= Math.abs(deltaX) * 0.5f) {
                result.add(deltaY < 0f ? KEY_UP : KEY_DOWN);
            }
        }

        float actionY = height * 0.75f;
        float actionRadius = Math.min(height * 0.072f, width * 0.035f) * 1.3f;
        for (int i = 0; i < ACTION_KEYS.length; i++) {
            float actionX = width * ACTION_X_RATIOS[i];
            if (isInsideCircle(x, y, actionX, actionY, actionRadius)) {
                result.add(ACTION_KEYS[i]);
            }
        }

        float utilityY = height * 0.91f;
        float utilityHeight = height * 0.064f;
        float utilityWidth = height * 0.16f;
        if (isInsideRect(x, y, width * 0.48f, utilityY,
                utilityWidth * 0.5f, utilityHeight * 0.65f)) {
            result.add(menuMode ? KEY_MENU_SELECT : KEY_START);
        }
        if (isInsideRect(x, y, width * 0.59f, utilityY,
                utilityWidth * 0.5f, utilityHeight * 0.65f)) {
            result.add(menuMode ? KEY_MENU_BACK : KEY_COIN);
        }

        return result;
    }

    private static boolean isInsideCircle(float x, float y, float centerX,
                                          float centerY, float radius) {
        float deltaX = x - centerX;
        float deltaY = y - centerY;
        return (deltaX * deltaX) + (deltaY * deltaY) <= radius * radius;
    }

    private static boolean isInsideRect(float x, float y, float centerX,
                                        float centerY, float halfWidth, float halfHeight) {
        return Math.abs(x - centerX) <= halfWidth
                && Math.abs(y - centerY) <= halfHeight;
    }

    private void toggleMenuMode() {
        releasePressedKeys();
        menuMode = !menuMode;
        if (!SDLActivity.mBrokenLibraries) {
            SDLActivity.onNativeKeyDown(KEY_MENU);
            SDLActivity.onNativeKeyUp(KEY_MENU);
        }
        invalidate();
    }

    private void synchronizeNativeKeys() {
        Set<Integer> nextPressedKeys = new HashSet<>();
        for (int i = 0; i < pointerKeys.size(); i++) {
            Set<Integer> pointerSet = pointerKeys.valueAt(i);
            if (pointerSet != null) {
                nextPressedKeys.addAll(pointerSet);
            }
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
        pointerKeys.clear();
        if (!SDLActivity.mBrokenLibraries) {
            for (Integer keyCode : pressedKeys) {
                SDLActivity.onNativeKeyUp(keyCode);
            }
        }
        pressedKeys.clear();
    }

    public void releaseAllKeys() {
        releasePressedKeys();
        menuPointers.clear();
        invalidate();
    }
}
