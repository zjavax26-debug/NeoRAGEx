package com.neoragex.app.external;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.neoragex.app.combo.ComboLibrary;

import java.util.ArrayList;
import java.util.List;

public final class ExternalMacroActivity extends Activity {
    private final int background = Color.rgb(17, 21, 29);
    private final int card = Color.rgb(27, 33, 44);
    private final int primary = Color.rgb(242, 245, 250);
    private final int secondary = Color.rgb(166, 178, 196);
    private final int accent = Color.rgb(100, 190, 150);

    private Spinner adSpinner;
    private Spinner cbSpinner;
    private TextView serviceStatus;
    private TextView comboStatus;
    private ArrayAdapter<ComboChoice> adapter;
    private final List<ComboChoice> choices = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(background);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(28), dp(22), dp(28));

        TextView title = new TextView(this);
        title.setText("External Macro Overlay");
        title.setTextColor(primary);
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(title);

        TextView description = new TextView(this);
        description.setText(
                "PAUSED FOR DEVICE SAFETY. External touch replay caused repeated phone restarts "
                + "during TECNO testing. Keep the Accessibility service disabled. Internal "
                + "NeoRAGEx combo recording and playback are unaffected.");
        description.setTextColor(secondary);
        description.setTextSize(14);
        description.setPadding(0, dp(8), 0, dp(18));
        content.addView(description);

        addHeading(content, "Accessibility service");
        serviceStatus = new TextView(this);
        serviceStatus.setTextColor(secondary);
        serviceStatus.setTextSize(13);
        serviceStatus.setPadding(0, 0, 0, dp(8));
        content.addView(serviceStatus);

        Button settings = createButton("Accessibility Settings (keep service off)", false);
        settings.setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addButton(content, settings);

        addHeading(content, "Choose combos for the target app");
        addFieldLabel(content, "Macro AD");
        adSpinner = new Spinner(this);
        content.addView(adSpinner, matchWrap());
        addFieldLabel(content, "Macro CB");
        cbSpinner = new Spinner(this);
        content.addView(cbSpinner, matchWrap());

        comboStatus = new TextView(this);
        comboStatus.setTextColor(secondary);
        comboStatus.setTextSize(12);
        comboStatus.setPadding(0, dp(8), 0, dp(12));
        content.addView(comboStatus);

        Button calibrate = createButton("Calibration temporarily unavailable", true);
        calibrate.setEnabled(false);
        calibrate.setAlpha(0.5f);
        addButton(content, calibrate);

        Button showOverlay = createButton("External playback paused", false);
        showOverlay.setEnabled(false);
        showOverlay.setAlpha(0.5f);
        addButton(content, showOverlay);

        TextView note = new TextView(this);
        note.setText(
                "Please do not test AD/CB external replay again until a redesigned, "
                + "device-validated gesture engine is available. Your internal MAME combo "
                + "recorder, library and in-game AD/CB macros remain available.");
        note.setTextColor(secondary);
        note.setTextSize(12);
        note.setPadding(0, dp(12), 0, 0);
        content.addView(note);

        Button close = createButton("Back", false);
        close.setOnClickListener(view -> finish());
        LinearLayout.LayoutParams closeParams = matchWrap();
        closeParams.topMargin = dp(18);
        content.addView(close, closeParams);

        scroll.addView(content);
        setContentView(scroll);

        choices.add(new ComboChoice("", "Not assigned"));
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        adSpinner.setAdapter(adapter);
        cbSpinner.setAdapter(adapter);

        loadCombos();
        updateServiceStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateServiceStatus();
    }

    private void loadCombos() {
        comboStatus.setText("Loading saved combos…");
        Thread worker = new Thread(() -> {
            List<ComboChoice> loaded = new ArrayList<>();
            String error = null;
            try {
                List<ComboLibrary.Entry> entries =
                        new ComboLibrary(getApplicationContext()).list();
                for (ComboLibrary.Entry entry : entries) {
                    String label = entry.getSequence().getGameId().toUpperCase()
                            + " · " + entry.getSequence().getName();
                    loaded.add(new ComboChoice(entry.getId(), label));
                }
            } catch (Exception exception) {
                error = exception.getMessage();
                if (error == null || error.trim().isEmpty()) {
                    error = exception.getClass().getSimpleName();
                }
            }

            final String loadError = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (loadError != null) {
                    comboStatus.setText("Could not read Combo Library: " + loadError);
                    return;
                }
                choices.clear();
                choices.add(new ComboChoice("", "Not assigned"));
                choices.addAll(loaded);
                adapter.notifyDataSetChanged();
                comboStatus.setText(loaded.size() + " saved combo(s) available");
            });
        }, "NeoRAGEx-external-combo-picker");
        worker.start();
    }

    private void updateServiceStatus() {
        boolean enabled = isAccessibilityServiceEnabled();
        serviceStatus.setText(
                "External macro overlay is disabled in this build while the unexpected "
                + "device restart is investigated. Do not enable the service.");
    }

    private boolean isAccessibilityServiceEnabled() {
        AccessibilityManager manager =
                (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null) {
            return false;
        }
        for (AccessibilityServiceInfo info :
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (info.getResolveInfo() != null
                    && info.getResolveInfo().serviceInfo != null
                    && getPackageName().equals(info.getResolveInfo().serviceInfo.packageName)
                    && ExternalMacroAccessibilityService.class.getName()
                            .equals(info.getResolveInfo().serviceInfo.name)) {
                return true;
            }
        }
        return false;
    }

    private void beginCalibration() {
        Toast.makeText(this,
                "External macro calibration is paused for device safety.",
                Toast.LENGTH_LONG).show();
        return;
        /*
        if (!isAccessibilityServiceEnabled()) {
            new AlertDialog.Builder(this)
                    .setTitle("Accessibility service required")
                    .setMessage("Enable the NeoRAGEx External Macro Overlay service in Android Settings, then return here.")
                    .setPositiveButton("Open Settings", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        ComboChoice ad = (ComboChoice) adSpinner.getSelectedItem();
        ComboChoice cb = (ComboChoice) cbSpinner.getSelectedItem();
        String adId = ad == null ? "" : ad.id;
        String cbId = cb == null ? "" : cb.id;
        if (adId.isEmpty() && cbId.isEmpty()) {
            Toast.makeText(this, "Assign at least one combo to AD or CB.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        ExternalMacroProfileStore.requestCalibration(this, adId, cbId);
        Toast.makeText(this,
                "Switching back to the target emulator. Calibration will appear there.",
                Toast.LENGTH_LONG).show();
        moveTaskToBack(true);
        finish();
        */
    }

    private void showExistingOverlay() {
        Toast.makeText(this,
                "External macro playback is paused for device safety.",
                Toast.LENGTH_LONG).show();
        return;
        /*
        if (!isAccessibilityServiceEnabled()) {
            Toast.makeText(this, "Enable the accessibility service first.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        ExternalMacroProfileStore.setEnabled(this, true);
        Toast.makeText(this,
                "Switching back to the target app. Its saved overlay profile will be loaded.",
                Toast.LENGTH_LONG).show();
        moveTaskToBack(true);
        finish();
        */
    }

    private void addHeading(LinearLayout parent, String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextColor(primary);
        heading.setTextSize(17);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setPadding(0, dp(14), 0, dp(8));
        parent.addView(heading);
    }

    private void addFieldLabel(LinearLayout parent, String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(secondary);
        label.setTextSize(13);
        label.setPadding(dp(2), dp(9), 0, dp(3));
        parent.addView(label);
    }

    private Button createButton(String text, boolean important) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(important ? background : primary);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(important ? accent : card);
        drawable.setCornerRadius(dp(12));
        button.setBackground(drawable);
        button.setMinHeight(dp(48));
        return button;
    }

    private void addButton(LinearLayout parent, Button button) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(8);
        parent.addView(button, params);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class ComboChoice {
        final String id;
        final String label;

        ComboChoice(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
