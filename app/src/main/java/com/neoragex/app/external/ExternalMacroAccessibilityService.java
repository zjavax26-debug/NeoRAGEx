package com.neoragex.app.external;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.neoragex.app.combo.ComboLibrary;
import com.neoragex.app.combo.ComboSequence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Explicitly user-enabled service for a floating external macro panel.
 * It reads only foreground package names, never window contents or screen text.
 */
public final class ExternalMacroAccessibilityService extends AccessibilityService {
    private static final long CHUNK_MS = 250L;
    private static final long MAX_COMBO_MS = 120_000L;
    private static final int PANEL_COLOR = 0xE91A2030;
    private static final int ACCENT = 0xFF2D8C74;

    private static final Control[] CONTROLS = {
            new Control("UP", ComboSequence.UP), new Control("DOWN", ComboSequence.DOWN),
            new Control("LEFT", ComboSequence.LEFT), new Control("RIGHT", ComboSequence.RIGHT),
            new Control("A", ComboSequence.A), new Control("B", ComboSequence.B),
            new Control("C", ComboSequence.C), new Control("D", ComboSequence.D),
            new Control("START", ComboSequence.START), new Control("SELECT", ComboSequence.SELECT),
            new Control("COIN", ComboSequence.COIN)
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windowManager;
    private String activePackage = "";
    private int activeOrientation = Configuration.ORIENTATION_LANDSCAPE;

    private CalibrationSession calibration;
    private View calibrationPanel;
    private TextView calibrationMarker;
    private WindowManager.LayoutParams calibrationPanelParams;
    private WindowManager.LayoutParams calibrationMarkerParams;
    private TextView calibrationInstruction;
    private Button calibrationBack;
    private Button calibrationNext;

    private View macroPanel;
    private WindowManager.LayoutParams macroPanelParams;
    private TextView macroStatus;
    private PlaybackSession playback;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) {
            info = new AccessibilityServiceInfo();
        }
        // Package-only foreground tracking. Do not request window-content access.
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.notificationTimeout = 120;
        info.packageNames = null;
        info.flags = 0;
        setServiceInfo(info);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence packageName = event.getPackageName();
        if (packageName == null || packageName.length() == 0) {
            return;
        }

        String foreground = packageName.toString();
        if (getPackageName().equals(foreground)) {
            // Accessibility overlay windows are also owned by NeoRAGEx.
            // Only treat an actual app Activity transition as returning to the
            // app; ignore window-state events from our small overlay widgets.
            CharSequence className = event.getClassName();
            String classValue = className == null ? "" : className.toString();
            if (classValue.endsWith("MainActivity")
                    || classValue.endsWith("ExternalMacroActivity")
                    || classValue.endsWith("MameActivity")) {
                activePackage = foreground;
                removeMacroPanel();
                if (calibration != null) {
                    cancelCalibration(false);
                }
            }
            return;
        }
        if (isSystemPackage(foreground)) {
            return;
        }

        activePackage = foreground;
        activeOrientation = getResources().getConfiguration().orientation;
        ExternalMacroProfileStore.setLastPackage(this, foreground);

        if (ExternalMacroProfileStore.isCalibrationPending(this)) {
            beginCalibration();
            return;
        }
        if (!ExternalMacroProfileStore.isEnabled(this)) {
            removeMacroPanel();
            return;
        }

        if (ExternalMacroProfileStore.load(this, activePackage, activeOrientation) == null) {
            removeMacroPanel();
        } else {
            showMacroPanel();
        }
    }

    @Override
    public void onInterrupt() {
        stopPlayback("Playback interrupted.");
        cancelCalibration(false);
        removeMacroPanel();
    }

    @Override
    public void onDestroy() {
        stopPlayback("Playback stopped.");
        cancelCalibration(false);
        removeMacroPanel();
        super.onDestroy();
    }

    private boolean isSystemPackage(String name) {
        return name.equals("com.android.settings")
                || name.startsWith("com.android.settings.")
                || name.equals("com.android.systemui")
                || name.equals("com.android.launcher3")
                || name.equals("com.google.android.apps.nexuslauncher")
                || name.startsWith("com.android.permissioncontroller")
                || name.startsWith("com.google.android.permissioncontroller");
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private DisplayMetrics realMetrics() {
        DisplayMetrics metrics = new DisplayMetrics();
        windowManager.getDefaultDisplay().getRealMetrics(metrics);
        return metrics;
    }

    private WindowManager.LayoutParams overlayParams(int width, int height) {
        return new WindowManager.LayoutParams(
                width, height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
    }

    private GradientDrawable background(int fill, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(12));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String value) {
        Button view = new Button(this);
        view.setText(value);
        view.setAllCaps(false);
        view.setTextSize(12);
        view.setTextColor(Color.WHITE);
        view.setMinHeight(dp(40));
        view.setPadding(dp(6), 0, dp(6), 0);
        view.setBackground(background(ACCENT, 0xFFB8E6D7));
        return view;
    }

    // Calibration overlays contain only small, touchable windows. The rest of
    // the target app remains accessible between those windows.
    private void beginCalibration() {
        if (calibration != null || activePackage.isEmpty()) {
            return;
        }
        String adId = ExternalMacroProfileStore.prefs(this)
                .getString(ExternalMacroProfileStore.KEY_PENDING_AD, "");
        String cbId = ExternalMacroProfileStore.prefs(this)
                .getString(ExternalMacroProfileStore.KEY_PENDING_CB, "");
        if ((adId == null || adId.isEmpty()) && (cbId == null || cbId.isEmpty())) {
            ExternalMacroProfileStore.clearCalibrationRequest(this);
            return;
        }
        ExternalMacroProfileStore.clearCalibrationRequest(this);
        stopPlayback("Playback stopped for calibration.");
        removeMacroPanel();

        DisplayMetrics metrics = realMetrics();
        calibration = new CalibrationSession(activePackage, activeOrientation,
                metrics.widthPixels, metrics.heightPixels, adId, cbId);
        createCalibrationWindows();
        updateCalibrationStep();
    }

    private void createCalibrationWindows() {
        if (calibration == null) {
            return;
        }

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(background(PANEL_COLOR, 0xCCFFFFFF));

        calibrationInstruction = text("", 13, Color.WHITE);
        panel.addView(calibrationInstruction);

        TextView help = text(
                "Drag the marker onto this control in the target emulator.",
                11, 0xFFD5DCE8);
        LinearLayout.LayoutParams helpParams = new LinearLayout.LayoutParams(
                dp(276), LinearLayout.LayoutParams.WRAP_CONTENT);
        helpParams.topMargin = dp(4);
        panel.addView(help, helpParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        calibrationBack = button("Back");
        calibrationBack.setOnClickListener(view -> moveCalibration(-1));
        actions.addView(calibrationBack, new LinearLayout.LayoutParams(0, dp(40), 1f));

        calibrationNext = button("Next");
        calibrationNext.setOnClickListener(view -> moveCalibration(1));
        LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        nextParams.leftMargin = dp(6);
        actions.addView(calibrationNext, nextParams);

        Button cancel = button("Cancel");
        cancel.setOnClickListener(view -> cancelCalibration(true));
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        cancelParams.leftMargin = dp(6);
        actions.addView(cancel, cancelParams);

        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                dp(276), LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(8);
        panel.addView(actions, actionsParams);

        calibrationPanel = panel;
        calibrationPanelParams = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        calibrationPanelParams.gravity = Gravity.TOP | Gravity.START;
        calibrationPanelParams.x = dp(10);
        calibrationPanelParams.y = dp(28);

        TextView marker = text("UP", 12, Color.WHITE);
        marker.setGravity(Gravity.CENTER);
        marker.setTypeface(Typeface.DEFAULT_BOLD);
        marker.setBackground(background(0xE62C70B2, Color.WHITE));
        marker.setElevation(dp(5));
        marker.setOnTouchListener((view, event) -> dragCalibrationMarker(event));

        calibrationMarker = marker;
        calibrationMarkerParams = overlayParams(dp(58), dp(58));
        calibrationMarkerParams.gravity = Gravity.TOP | Gravity.START;
        calibrationMarkerParams.x = Math.max(0, calibration.screenWidth / 2 - dp(29));
        calibrationMarkerParams.y = Math.max(0, calibration.screenHeight / 2 - dp(29));

        try {
            windowManager.addView(calibrationPanel, calibrationPanelParams);
            windowManager.addView(calibrationMarker, calibrationMarkerParams);
        } catch (Exception exception) {
            removeCalibrationWindows();
            calibration = null;
            ExternalMacroProfileStore.setEnabled(this, false);
            Toast.makeText(this, "Could not show calibration: " + exception.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private boolean dragCalibrationMarker(MotionEvent event) {
        if (calibration == null || calibrationMarkerParams == null) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                calibration.downRawX = event.getRawX();
                calibration.downRawY = event.getRawY();
                calibration.downX = calibrationMarkerParams.x;
                calibration.downY = calibrationMarkerParams.y;
                return true;
            case MotionEvent.ACTION_MOVE:
                calibrationMarkerParams.x = clamp(
                        calibration.downX + Math.round(event.getRawX() - calibration.downRawX),
                        0, Math.max(0, calibration.screenWidth - dp(58)));
                calibrationMarkerParams.y = clamp(
                        calibration.downY + Math.round(event.getRawY() - calibration.downRawY),
                        0, Math.max(0, calibration.screenHeight - dp(58)));
                try {
                    windowManager.updateViewLayout(calibrationMarker, calibrationMarkerParams);
                } catch (Exception ignored) {
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                captureCalibrationPoint();
                return true;
            default:
                return true;
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void captureCalibrationPoint() {
        if (calibration == null || calibrationMarkerParams == null) {
            return;
        }
        String control = ExternalMacroProfileStore.CONTROLS[calibration.step];
        float centerX = calibrationMarkerParams.x + dp(29);
        float centerY = calibrationMarkerParams.y + dp(29);
        calibration.points.put(control, new ExternalMacroProfileStore.Point(
                centerX / Math.max(1, calibration.screenWidth),
                centerY / Math.max(1, calibration.screenHeight)));
    }

    private void moveCalibration(int direction) {
        if (calibration == null) {
            return;
        }
        captureCalibrationPoint();
        int next = calibration.step + direction;
        if (next < 0) {
            next = 0;
        }
        if (next >= ExternalMacroProfileStore.CONTROLS.length) {
            finishCalibration();
            return;
        }
        calibration.step = next;
        updateCalibrationStep();
    }

    private void updateCalibrationStep() {
        if (calibration == null || calibrationMarker == null) {
            return;
        }
        String control = ExternalMacroProfileStore.CONTROLS[calibration.step];
        calibrationInstruction.setText("Place " + control + "  ("
                + (calibration.step + 1) + "/" + ExternalMacroProfileStore.CONTROLS.length + ")");
        calibrationMarker.setText(control);
        calibrationBack.setEnabled(calibration.step > 0);
        calibrationBack.setAlpha(calibration.step > 0 ? 1f : 0.45f);
        calibrationNext.setText(
                calibration.step == ExternalMacroProfileStore.CONTROLS.length - 1
                        ? "Finish" : "Next");

        ExternalMacroProfileStore.Point point = calibration.points.get(control);
        if (point == null) {
            calibrationMarkerParams.x = Math.max(0, calibration.screenWidth / 2 - dp(29));
            calibrationMarkerParams.y = Math.max(0, calibration.screenHeight / 2 - dp(29));
        } else {
            calibrationMarkerParams.x = clamp(
                    Math.round(point.x * calibration.screenWidth) - dp(29),
                    0, Math.max(0, calibration.screenWidth - dp(58)));
            calibrationMarkerParams.y = clamp(
                    Math.round(point.y * calibration.screenHeight) - dp(29),
                    0, Math.max(0, calibration.screenHeight - dp(58)));
        }
        try {
            windowManager.updateViewLayout(calibrationMarker, calibrationMarkerParams);
        } catch (Exception ignored) {
        }
    }

    private void finishCalibration() {
        if (calibration == null) {
            return;
        }
        captureCalibrationPoint();
        if (calibration.points.size() != ExternalMacroProfileStore.CONTROLS.length) {
            Toast.makeText(this, "Calibrate every control before saving.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            ExternalMacroProfileStore.Profile profile =
                    new ExternalMacroProfileStore.Profile(
                            calibration.packageName, calibration.orientation,
                            calibration.screenWidth, calibration.screenHeight,
                            calibration.adId, calibration.cbId, calibration.points);
            ExternalMacroProfileStore.save(this, profile);
            calibration = null;
            removeCalibrationWindows();
            activePackage = profile.packageName;
            activeOrientation = profile.orientation;
            showMacroPanel();
            Toast.makeText(this, "Calibration saved for " + profile.packageName,
                    Toast.LENGTH_LONG).show();
        } catch (Exception exception) {
            Toast.makeText(this, "Could not save calibration: " + exception.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void cancelCalibration(boolean disable) {
        if (calibration == null && calibrationPanel == null && calibrationMarker == null) {
            return;
        }
        calibration = null;
        removeCalibrationWindows();
        if (disable) {
            ExternalMacroProfileStore.setEnabled(this, false);
        }
    }

    private void removeCalibrationWindows() {
        if (windowManager != null) {
            if (calibrationPanel != null) {
                try { windowManager.removeView(calibrationPanel); } catch (Exception ignored) { }
            }
            if (calibrationMarker != null) {
                try { windowManager.removeView(calibrationMarker); } catch (Exception ignored) { }
            }
        }
        calibrationPanel = null;
        calibrationMarker = null;
        calibrationPanelParams = null;
        calibrationMarkerParams = null;
        calibrationInstruction = null;
        calibrationBack = null;
        calibrationNext = null;
    }

    // ------------------------------------------------------------------
    // Macro launcher panel
    // ------------------------------------------------------------------

    private void showMacroPanel() {
        if (macroPanel != null || activePackage.isEmpty()
                || !ExternalMacroProfileStore.isEnabled(this)) {
            return;
        }
        if (ExternalMacroProfileStore.load(this, activePackage, activeOrientation) == null) {
            return;
        }

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(8), dp(10), dp(8));
        panel.setBackground(background(PANEL_COLOR, 0xCCFFFFFF));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView title = text("NeoRAGEx Macros", 12, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button close = button("×");
        close.setMinWidth(dp(42));
        close.setOnClickListener(view -> {
            stopPlayback("Playback stopped.");
            ExternalMacroProfileStore.setEnabled(this, false);
            removeMacroPanel();
        });
        header.addView(close);
        panel.addView(header);

        macroStatus = text("Tap AD or CB to play.", 11, 0xFFD5DCE8);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                dp(250), LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(5);
        panel.addView(macroStatus, statusParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button ad = button("AD");
        ad.setOnClickListener(view -> startMacroPlayback("AD"));
        actions.addView(ad, new LinearLayout.LayoutParams(0, dp(44), 1f));
        Button cb = button("CB");
        cb.setOnClickListener(view -> startMacroPlayback("CB"));
        LinearLayout.LayoutParams cbParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        cbParams.leftMargin = dp(6);
        actions.addView(cb, cbParams);
        Button stop = button("STOP");
        stop.setOnClickListener(view -> stopPlayback("Playback stopped manually."));
        LinearLayout.LayoutParams stopParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        stopParams.leftMargin = dp(6);
        actions.addView(stop, stopParams);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                dp(250), LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(7);
        panel.addView(actions, actionsParams);

        macroPanel = panel;
        macroPanelParams = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        macroPanelParams.gravity = Gravity.TOP | Gravity.START;
        macroPanelParams.x = dp(12);
        macroPanelParams.y = dp(120);
        header.setOnTouchListener((view, event) -> dragMacroPanel(event));
        try {
            windowManager.addView(macroPanel, macroPanelParams);
        } catch (Exception exception) {
            macroPanel = null;
            macroPanelParams = null;
            Toast.makeText(this, "Could not show macro panel: " + exception.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private float panelDownRawX;
    private float panelDownRawY;
    private int panelDownX;
    private int panelDownY;

    private boolean dragMacroPanel(MotionEvent event) {
        if (macroPanel == null || macroPanelParams == null) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                panelDownRawX = event.getRawX();
                panelDownRawY = event.getRawY();
                panelDownX = macroPanelParams.x;
                panelDownY = macroPanelParams.y;
                return true;
            case MotionEvent.ACTION_MOVE:
                macroPanelParams.x = Math.max(0,
                        panelDownX + Math.round(event.getRawX() - panelDownRawX));
                macroPanelParams.y = Math.max(0,
                        panelDownY + Math.round(event.getRawY() - panelDownRawY));
                try { windowManager.updateViewLayout(macroPanel, macroPanelParams); }
                catch (Exception ignored) { }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                return true;
            default:
                return true;
        }
    }

    private void removeMacroPanel() {
        if (playback != null) {
            stopPlayback("Playback stopped because the target app changed.");
        }
        if (windowManager != null && macroPanel != null) {
            try { windowManager.removeView(macroPanel); } catch (Exception ignored) { }
        }
        macroPanel = null;
        macroPanelParams = null;
        macroStatus = null;
    }

    private void setMacroStatus(String value) {
        if (macroStatus != null) {
            macroStatus.setText(value);
        }
    }

    // ------------------------------------------------------------------
    // Timed external touch replay
    // ------------------------------------------------------------------

    private void startMacroPlayback(String slot) {
        if (playback != null) {
            setMacroStatus("A macro is already playing. Press STOP first.");
            return;
        }
        ExternalMacroProfileStore.Profile profile =
                ExternalMacroProfileStore.load(this, activePackage, activeOrientation);
        if (profile == null) {
            setMacroStatus("Calibrate this app and screen orientation first.");
            return;
        }

        String id = "AD".equals(slot) ? profile.macroAdId : profile.macroCbId;
        if (id == null || id.isEmpty()) {
            setMacroStatus("Macro " + slot + " is not assigned.");
            return;
        }

        try {
            ComboSequence sequence = new ComboLibrary(this).load(id);
            List<PressInterval> intervals = buildIntervals(sequence, profile);
            long duration = Math.max(1L, Math.round(
                    sequence.getDurationFrames() * 1000.0 / sequence.getFrameRateHz()));
            if (duration > MAX_COMBO_MS) {
                setMacroStatus("External replay is limited to 120 seconds per combo.");
                return;
            }
            PlaybackSession session = new PlaybackSession(
                    slot, sequence.getName(), intervals, duration, SystemClock.uptimeMillis());
            playback = session;
            setMacroStatus("Playing " + slot + ": " + sequence.getName());
            dispatchNextChunk(session);
        } catch (Exception exception) {
            setMacroStatus("Could not play macro: " + exception.getMessage());
        }
    }

    private List<PressInterval> buildIntervals(
            ComboSequence sequence, ExternalMacroProfileStore.Profile profile) {
        List<PressInterval> result = new ArrayList<>();
        Map<String, Long> starts = new LinkedHashMap<>();
        int previousMask = 0;

        for (ComboSequence.Event event : sequence.getEvents()) {
            int mask = event.getButtons();
            for (Control control : CONTROLS) {
                boolean wasDown = (previousMask & control.bit) != 0;
                boolean isDown = (mask & control.bit) != 0;
                if (!wasDown && isDown) {
                    starts.put(control.name, (long) event.getFrame());
                } else if (wasDown && !isDown) {
                    Long start = starts.remove(control.name);
                    if (start != null) {
                        addInterval(result, control.name, start, event.getFrame(), sequence, profile);
                    }
                }
            }
            previousMask = mask;
        }

        for (Map.Entry<String, Long> entry : starts.entrySet()) {
            addInterval(result, entry.getKey(), entry.getValue(),
                    sequence.getDurationFrames(), sequence, profile);
        }
        return result;
    }

    private void addInterval(List<PressInterval> result, String control,
                             long startFrame, long endFrame, ComboSequence sequence,
                             ExternalMacroProfileStore.Profile profile) {
        if (endFrame <= startFrame) {
            return;
        }
        ExternalMacroProfileStore.Point point = profile.points.get(control);
        if (point == null) {
            throw new IllegalStateException("Calibration is missing " + control + ".");
        }
        DisplayMetrics metrics = realMetrics();
        long start = Math.round(startFrame * 1000.0 / sequence.getFrameRateHz());
        long end = Math.round(endFrame * 1000.0 / sequence.getFrameRateHz());
        if (end <= start) {
            end = start + 1;
        }
        result.add(new PressInterval(control, point.x * metrics.widthPixels,
                point.y * metrics.heightPixels, start, end));
    }

    private void dispatchNextChunk(PlaybackSession session) {
        if (playback != session || session.cancelled) {
            return;
        }
        if (session.nextChunkMs >= session.durationMs) {
            playback = null;
            setMacroStatus("Completed: " + session.comboName);
            return;
        }

        long base = session.nextChunkMs;
        long end = Math.min(base + CHUNK_MS, session.durationMs);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        Map<String, GestureDescription.StrokeDescription> nextContinuations = new HashMap<>();
        int strokes = 0;

        try {
            for (PressInterval interval : session.intervals) {
                if (interval.endMs <= base || interval.startMs >= end) {
                    continue;
                }
                long overlapStart = Math.max(interval.startMs, base);
                long overlapEnd = Math.min(interval.endMs, end);
                long duration = Math.max(1L, overlapEnd - overlapStart);
                boolean continues = interval.endMs > end;

                Path path = new Path();
                path.moveTo(interval.x, interval.y);

                GestureDescription.StrokeDescription stroke;
                if (interval.startMs < base) {
                    GestureDescription.StrokeDescription previous =
                            session.continuations.get(interval.control);
                    if (previous == null || !previous.willContinue()) {
                        throw new IllegalStateException(
                                "Could not continue the " + interval.control + " touch.");
                    }
                    stroke = previous.continueStroke(path, 0L, duration, continues);
                } else {
                    stroke = new GestureDescription.StrokeDescription(
                            path, Math.max(0L, overlapStart - base), duration, continues);
                }

                builder.addStroke(stroke);
                strokes++;
                if (continues) {
                    nextContinuations.put(interval.control, stroke);
                }
            }

            session.nextChunkMs = end;
            if (strokes == 0) {
                session.continuations.clear();
                scheduleNextChunk(session, end);
                return;
            }

            if (strokes > GestureDescription.getMaxStrokeCount()) {
                throw new IllegalStateException("Too many simultaneous touch points.");
            }

            boolean accepted = dispatchGesture(builder.build(),
                    new GestureResultCallback() {
                        @Override
                        public void onCompleted(GestureDescription gesture) {
                            if (playback != session || session.cancelled) {
                                return;
                            }
                            session.continuations.clear();
                            session.continuations.putAll(nextContinuations);
                            scheduleNextChunk(session, end);
                        }

                        @Override
                        public void onCancelled(GestureDescription gesture) {
                            if (playback == session) {
                                session.cancelled = true;
                                playback = null;
                                setMacroStatus("Playback cancelled by a touch or system gesture.");
                            }
                        }
                    }, handler);
            if (!accepted) {
                stopPlayback("Android could not dispatch the next touch gesture.");
            }
        } catch (Exception exception) {
            stopPlayback("External playback stopped: " + exception.getMessage());
        }
    }

    private void scheduleNextChunk(PlaybackSession session, long endMs) {
        if (playback != session || session.cancelled) {
            return;
        }
        long due = session.startUptimeMs + endMs;
        handler.postAtTime(() -> dispatchNextChunk(session),
                Math.max(SystemClock.uptimeMillis(), due));
    }

    private void stopPlayback(String message) {
        if (playback != null) {
            playback.cancelled = true;
            playback = null;
        }
        setMacroStatus(message);
    }

    private static final class Control {
        final String name;
        final int bit;

        Control(String name, int bit) {
            this.name = name;
            this.bit = bit;
        }
    }

    private static final class PressInterval {
        final String control;
        final float x;
        final float y;
        final long startMs;
        final long endMs;

        PressInterval(String control, float x, float y, long startMs, long endMs) {
            this.control = control;
            this.x = x;
            this.y = y;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private static final class PlaybackSession {
        final String slot;
        final String comboName;
        final List<PressInterval> intervals;
        final long durationMs;
        final long startUptimeMs;
        final Map<String, GestureDescription.StrokeDescription> continuations =
                new HashMap<>();
        long nextChunkMs;
        boolean cancelled;

        PlaybackSession(String slot, String comboName, List<PressInterval> intervals,
                        long durationMs, long startUptimeMs) {
            this.slot = slot;
            this.comboName = comboName;
            this.intervals = intervals;
            this.durationMs = durationMs;
            this.startUptimeMs = startUptimeMs;
        }
    }

    private static final class CalibrationSession {
        final String packageName;
        final int orientation;
        final int screenWidth;
        final int screenHeight;
        final String adId;
        final String cbId;
        final Map<String, ExternalMacroProfileStore.Point> points = new HashMap<>();
        int step;
        float downRawX;
        float downRawY;
        int downX;
        int downY;

        CalibrationSession(String packageName, int orientation, int screenWidth,
                           int screenHeight, String adId, String cbId) {
            this.packageName = packageName;
            this.orientation = orientation;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.adId = adId == null ? "" : adId;
            this.cbId = cbId == null ? "" : cbId;
        }
    }
}
