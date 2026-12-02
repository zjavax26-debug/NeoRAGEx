package com.neoragex.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {

    private final int backgroundColor = Color.rgb(17, 21, 29);
    private final int cardColor = Color.rgb(27, 33, 44);
    private final int primaryText = Color.rgb(242, 245, 250);
    private final int secondaryText = Color.rgb(166, 178, 196);
    private final int accentColor = Color.rgb(100, 190, 150);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(backgroundColor);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(32), dp(22), dp(28));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(primaryText);
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("A focused Neo Geo emulator project");
        subtitle.setTextColor(secondaryText);
        subtitle.setTextSize(15);
        LinearLayout.LayoutParams subtitleParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        subtitleParams.bottomMargin = dp(24);
        content.addView(subtitle, subtitleParams);

        addSection(content, "Emulation core",
                "Neo Geo runtime based on MAME. Integration has not started yet.",
                "PLANNED");
        addSection(content, "Combo recorder",
                "Capture button states while playing, indexed to emulated frames.",
                "PLANNED");
        addSection(content, "Combo library",
                "Save and organize reusable sequences independently of the emulator.",
                "PLANNED");
        addSection(content, "Macro overlay",
                "Map saved combos to on-screen controls in supported external apps.",
                "PLANNED");

        TextView notice = new TextView(this);
        notice.setText("Foundation build only — games cannot be launched yet.");
        notice.setTextColor(secondaryText);
        notice.setTextSize(13);
        notice.setPadding(dp(2), dp(14), dp(2), 0);
        content.addView(notice);

        scrollView.addView(content);
        setContentView(scrollView);
    }

    private void addSection(LinearLayout parent, String heading,
                            String description, String status) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));

        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(cardColor);
        cardBackground.setCornerRadius(dp(14));
        card.setBackground(cardBackground);

        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextColor(primaryText);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);

        TextView details = new TextView(this);
        details.setText(description);
        details.setTextColor(secondaryText);
        details.setTextSize(14);
        details.setPadding(0, dp(6), 0, dp(10));
        card.addView(details);

        TextView badge = new TextView(this);
        badge.setText(status);
        badge.setTextColor(accentColor);
        badge.setTextSize(11);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(badge);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        parent.addView(card, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
