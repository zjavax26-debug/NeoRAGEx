package com.neoragex.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.neoragex.app.combo.ComboLibrary;
import com.neoragex.app.combo.ComboSequence;
import com.neoragex.app.emu.MameActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_IMPORT_ROM = 1001;

    private final int backgroundColor = Color.rgb(17, 21, 29);
    private final int cardColor = Color.rgb(27, 33, 44);
    private final int primaryText = Color.rgb(242, 245, 250);
    private final int secondaryText = Color.rgb(166, 178, 196);
    private final int accentColor = Color.rgb(100, 190, 150);

    private LinearLayout romList;
    private TextView libraryStatus;
    private Button importButton;

    private LinearLayout comboList;
    private TextView comboLibraryStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(backgroundColor);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(30), dp(22), dp(28));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(primaryText);
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Neo Geo emulator");
        subtitle.setTextColor(secondaryText);
        subtitle.setTextSize(15);
        subtitle.setPadding(0, dp(3), 0, dp(24));
        content.addView(subtitle);

        addSectionTitle(content, "ROM Library");
        TextView instructions = new TextView(this);
        instructions.setText(
                "Import MAME ZIP archives from your device. The Neo Geo BIOS must be named neogeo.zip.");
        instructions.setTextColor(secondaryText);
        instructions.setTextSize(14);
        instructions.setPadding(0, 0, 0, dp(14));
        content.addView(instructions);

        importButton = createButton("Import ROM ZIP", true);
        importButton.setOnClickListener(view -> openRomPicker());
        addButtonTo(content, importButton);

        Button frontendButton = createButton("Open MAME frontend", false);
        frontendButton.setOnClickListener(view -> launchMame(null));
        addButtonTo(content, frontendButton);

        libraryStatus = new TextView(this);
        libraryStatus.setTextColor(secondaryText);
        libraryStatus.setTextSize(13);
        libraryStatus.setPadding(0, dp(12), 0, dp(10));
        content.addView(libraryStatus);

        romList = new LinearLayout(this);
        romList.setOrientation(LinearLayout.VERTICAL);
        content.addView(romList);

        addSectionTitle(content, "Combo Recorder");
        addInfoCard(content,
                "Frame-based recording",
                "While a game is running, open MAME's menu and choose NeoRAGEx Combo Recorder to record or save a button sequence.");

        addSectionTitle(content, "Combo Library");
        Button refreshComboButton = createButton("Refresh Combo Library", false);
        refreshComboButton.setOnClickListener(view -> refreshComboLibrary());
        addButtonTo(content, refreshComboButton);

        comboLibraryStatus = new TextView(this);
        comboLibraryStatus.setTextColor(secondaryText);
        comboLibraryStatus.setTextSize(13);
        comboLibraryStatus.setPadding(0, dp(4), 0, dp(10));
        content.addView(comboLibraryStatus);

        comboList = new LinearLayout(this);
        comboList.setOrientation(LinearLayout.VERTICAL);
        content.addView(comboList);

        TextView legalNote = new TextView(this);
        legalNote.setText("ROMs and BIOS files are not included. Import only files you are legally entitled to use.");
        legalNote.setTextColor(secondaryText);
        legalNote.setTextSize(12);
        legalNote.setPadding(dp(2), dp(8), dp(2), 0);
        content.addView(legalNote);

        scrollView.addView(content);
        setContentView(scrollView);

        refreshRomLibrary();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // MAME writes recordings while its activity is in the foreground.
        // Refresh when returning here so newly saved combos appear immediately.
        refreshComboLibrary();
    }

    private void refreshComboLibrary() {
        if (comboList == null || comboLibraryStatus == null) {
            return;
        }

        comboLibraryStatus.setText("Loading saved combos…");
        Thread worker = new Thread(() -> {
            List<ComboLibrary.Entry> entries = null;
            String error = null;
            try {
                ComboLibrary library = new ComboLibrary(getApplicationContext());
                entries = library.list();
            } catch (Exception exception) {
                error = exception.getMessage();
                if (error == null || error.trim().isEmpty()) {
                    error = exception.getClass().getSimpleName();
                }
            }

            final List<ComboLibrary.Entry> loadedEntries = entries;
            final String loadError = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                comboList.removeAllViews();
                if (loadError != null) {
                    comboLibraryStatus.setText("Could not load saved combos.");
                    addInfoCard(comboList, "Combo Library unavailable", loadError);
                    return;
                }

                int count = loadedEntries == null ? 0 : loadedEntries.size();
                comboLibraryStatus.setText(count + " saved combo(s)");
                if (count == 0) {
                    addInfoCard(comboList, "No saved combos yet",
                            "Record a sequence during gameplay and choose Stop and Save Recording. It will appear here when you return from the game.");
                    return;
                }

                for (ComboLibrary.Entry entry : loadedEntries) {
                    addComboRow(entry);
                }
            });
        }, "NeoRAGEx-combo-library");
        worker.start();
    }

    private void addComboRow(ComboLibrary.Entry entry) {
        ComboSequence sequence = entry.getSequence();
        LinearLayout card = createCard();

        TextView title = new TextView(this);
        title.setText(sequence.getName());
        title.setTextColor(primaryText);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);

        double durationSeconds =
                sequence.getDurationFrames() / sequence.getFrameRateHz();
        String details = sequence.getGameId().toUpperCase(Locale.ROOT)
                + " • Player " + sequence.getPlayer()
                + " • " + sequence.getDurationFrames() + " frames"
                + " • " + String.format(Locale.US, "%.2f s", durationSeconds);
        TextView metadata = new TextView(this);
        metadata.setText(details);
        metadata.setTextColor(secondaryText);
        metadata.setTextSize(12);
        metadata.setPadding(0, dp(5), 0, 0);
        card.addView(metadata);

        TextView eventCount = new TextView(this);
        eventCount.setText(sequence.getEvents().size() + " input changes");
        eventCount.setTextColor(secondaryText);
        eventCount.setTextSize(12);
        eventCount.setPadding(0, dp(3), 0, 0);
        card.addView(eventCount);

        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(view -> showComboDetails(entry));
        addCardTo(comboList, card);
    }

    private void showComboDetails(ComboLibrary.Entry entry) {
        ComboSequence sequence = entry.getSequence();
        double durationSeconds =
                sequence.getDurationFrames() / sequence.getFrameRateHz();
        String details = "Game: " + sequence.getGameId()
                + "\\nPlayer: " + sequence.getPlayer()
                + "\\nDuration: " + sequence.getDurationFrames() + " frames"
                + " (" + String.format(Locale.US, "%.2f s", durationSeconds) + ")"
                + "\\nFrame rate: " + String.format(Locale.US, "%.3f Hz",
                        sequence.getFrameRateHz())
                + "\\nInput changes: " + sequence.getEvents().size();

        new AlertDialog.Builder(this)
                .setTitle(sequence.getName())
                .setMessage(details)
                .setPositiveButton("Delete", (dialog, which) ->
                        confirmDeleteCombo(entry))
                .setNegativeButton("Close", null)
                .show();
    }

    private void confirmDeleteCombo(ComboLibrary.Entry entry) {
        new AlertDialog.Builder(this)
                .setTitle("Delete combo?")
                .setMessage("This will permanently delete " + entry.getSequence().getName() + ".")
                .setPositiveButton("Delete", (dialog, which) -> deleteCombo(entry))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteCombo(ComboLibrary.Entry entry) {
        Thread worker = new Thread(() -> {
            try {
                ComboLibrary library = new ComboLibrary(getApplicationContext());
                library.delete(entry.getId());
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Toast.makeText(this, "Combo deleted.", Toast.LENGTH_SHORT).show();
                    refreshComboLibrary();
                });
            } catch (Exception exception) {
                String message = exception.getMessage();
                final String error = (message == null || message.trim().isEmpty())
                        ? exception.getClass().getSimpleName() : message;
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Could not delete combo: " + error,
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "NeoRAGEx-combo-delete");
        worker.start();
    }

    private void addSectionTitle(LinearLayout parent, String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextColor(primaryText);
        heading.setTextSize(18);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setPadding(0, dp(8), 0, dp(10));
        parent.addView(heading);
    }

    private void addInfoCard(LinearLayout parent, String heading, String description) {
        LinearLayout card = createCard();
        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextColor(primaryText);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);

        TextView details = new TextView(this);
        details.setText(description);
        details.setTextColor(secondaryText);
        details.setTextSize(13);
        details.setPadding(0, dp(6), 0, 0);
        card.addView(details);
        addCardTo(parent, card);
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));

        GradientDrawable background = new GradientDrawable();
        background.setColor(cardColor);
        background.setCornerRadius(dp(14));
        card.setBackground(background);
        return card;
    }

    private Button createButton(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? backgroundColor : primaryText);
        button.setMinHeight(dp(48));
        button.setPadding(dp(16), dp(8), dp(16), dp(8));

        GradientDrawable background = new GradientDrawable();
        background.setColor(primary ? accentColor : cardColor);
        background.setCornerRadius(dp(12));
        button.setBackground(background);
        return button;
    }

    private void addButtonTo(LinearLayout parent, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(9);
        parent.addView(button, params);
    }

    private void addCardTo(LinearLayout parent, LinearLayout card) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        parent.addView(card, params);
    }

    private void openRomPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                "application/zip",
                "application/x-zip-compressed",
                "application/octet-stream"
        });
        startActivityForResult(intent, REQUEST_IMPORT_ROM);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_ROM || resultCode != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }

        Uri uri = data.getData();
        String fileName = queryDisplayName(uri);
        if (fileName == null) {
            Toast.makeText(this, "Could not read the selected file name.", Toast.LENGTH_LONG).show();
            return;
        }

        fileName = fileName.substring(fileName.lastIndexOf('/') + 1);
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".zip")
                || !fileName.substring(0, fileName.length() - 4)
                        .matches("(?i)[a-z0-9][a-z0-9_-]*")) {
            Toast.makeText(this,
                    "Choose a ZIP named with its MAME short name, for example kof2002.zip.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        // MAME ROM set names are lowercase; Android file paths are case-sensitive.
        fileName = fileName.toLowerCase(Locale.ROOT);
        File target = new File(getRomDirectory(), fileName);
        if (target.exists()) {
            final String selectedName = fileName;
            new AlertDialog.Builder(this)
                    .setTitle("Replace ROM archive?")
                    .setMessage(selectedName + " is already in your library. Replace it?")
                    .setPositiveButton("Replace", (dialog, which) -> copyRomArchive(uri, target))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            copyRomArchive(uri, target);
        }
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    return cursor.getString(index);
                }
            }
        } catch (Exception ignored) {
        }

        String fallback = uri.getLastPathSegment();
        if (fallback != null && fallback.contains(":")) {
            fallback = fallback.substring(fallback.lastIndexOf(':') + 1);
        }
        return fallback;
    }

    private File getRomDirectory() {
        File directory = new File(getFilesDir(), "roms");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("Could not create the ROM directory.");
        }
        return directory;
    }

    private void copyRomArchive(Uri uri, File target) {
        importButton.setEnabled(false);
        libraryStatus.setText("Importing " + target.getName() + "…");

        Thread worker = new Thread(() -> {
            File temporary = new File(target.getParentFile(), target.getName() + ".importing");
            boolean success = false;
            String message;

            try (InputStream input = getContentResolver().openInputStream(uri);
                 FileOutputStream output = new FileOutputStream(temporary, false)) {
                if (input == null) {
                    throw new IOException("The selected file could not be opened.");
                }

                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
                output.flush();

                if (temporary.length() == 0) {
                    throw new IOException("The selected ZIP file is empty.");
                }

                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                success = true;
                message = "Imported " + target.getName() + ".";
            } catch (Exception exception) {
                temporary.delete();
                message = "Import failed: " + exception.getMessage();
            }

            final boolean imported = success;
            final String resultMessage = message;
            runOnUiThread(() -> {
                importButton.setEnabled(true);
                libraryStatus.setText(resultMessage);
                Toast.makeText(this, resultMessage, Toast.LENGTH_LONG).show();
                if (imported) {
                    refreshRomLibrary();
                }
            });
        }, "NeoRAGEx-ROM-import");
        worker.start();
    }

    private void refreshRomLibrary() {
        romList.removeAllViews();

        File[] archives = getRomDirectory().listFiles((directory, name) ->
                name.toLowerCase(Locale.ROOT).endsWith(".zip"));
        if (archives == null) {
            archives = new File[0];
        }
        Arrays.sort(archives, Comparator.comparing(
                File::getName, String.CASE_INSENSITIVE_ORDER));

        File bios = null;
        int gameCount = 0;
        for (File archive : archives) {
            if (archive.getName().equalsIgnoreCase("neogeo.zip")) {
                bios = archive;
            } else {
                gameCount++;
            }
        }

        libraryStatus.setText(gameCount + " game archive(s) • "
                + (bios == null ? "Neo Geo BIOS not imported" : "Neo Geo BIOS ready"));

        if (bios != null) {
            addRomRow(bios, true);
        }
        for (File archive : archives) {
            if (!archive.getName().equalsIgnoreCase("neogeo.zip")) {
                addRomRow(archive, false);
            }
        }

        if (archives.length == 0) {
            addInfoCard(romList, "No ROM archives yet",
                    "Use Import ROM ZIP to add a game archive and the required neogeo.zip BIOS file.");
        } else if (gameCount == 0) {
            addInfoCard(romList, "No games imported yet",
                    "Your BIOS is ready. Import a Neo Geo game ZIP archive to start playing.");
        }
    }

    private void addRomRow(File archive, boolean bios) {
        LinearLayout card = createCard();

        TextView title = new TextView(this);
        title.setText(bios ? "NEO GEO BIOS" : archive.getName());
        title.setTextColor(primaryText);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(title);

        TextView details = new TextView(this);
        details.setText(bios ? archive.getName() : "Tap to launch this game");
        details.setTextColor(secondaryText);
        details.setTextSize(12);
        details.setPadding(0, dp(5), 0, 0);
        card.addView(details);

        if (!bios) {
            String gameId = archive.getName()
                    .substring(0, archive.getName().length() - 4)
                    .toLowerCase(Locale.ROOT);
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(view -> launchGame(gameId));
        }
        addCardTo(romList, card);
    }

    private void launchGame(String gameId) {
        File bios = new File(getRomDirectory(), "neogeo.zip");
        if (!bios.isFile()) {
            new AlertDialog.Builder(this)
                    .setTitle("Neo Geo BIOS required")
                    .setMessage("Import the neogeo.zip BIOS archive before launching a game.")
                    .setPositiveButton("Import BIOS", (dialog, which) -> openRomPicker())
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        launchMame(gameId);
    }

    private void launchMame(String gameId) {
        File nativeDirectory = new File(getApplicationInfo().nativeLibraryDir);
        String[] requiredLibraries = { "libmain.so", "libSDL2.so", "libc++_shared.so" };
        for (String library : requiredLibraries) {
            if (!new File(nativeDirectory, library).isFile()) {
                new AlertDialog.Builder(this)
                        .setTitle("MAME runtime not installed")
                        .setMessage("This APK contains the NeoRAGEx interface only. Install the ARM64 runtime build to launch games.")
                        .setPositiveButton("OK", null)
                        .show();
                return;
            }
        }

        Intent intent = new Intent(this, MameActivity.class);
        if (gameId != null) {
            intent.putExtra(MameActivity.EXTRA_GAME_ID, gameId);
        }
        startActivity(intent);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
