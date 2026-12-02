package com.neoragex.app.emu;

import android.os.Bundle;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.RelativeLayout;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class MameActivity extends SDLActivity {
    public static final String EXTRA_GAME_ID = "com.neoragex.app.extra.GAME_ID";

    private static final String TAG = "NeoRAGEx.MAME";
    private static final String PLUGIN_ASSET_ROOT = "neoragex-plugins";

    private VirtualGamepadView gamepadView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prepareDirectories();
        try {
            copyAssetTree(PLUGIN_ASSET_ROOT, new File(getFilesDir(), "plugins"));
        } catch (IOException exception) {
            Log.e(TAG, "Could not install the combo recorder plugin", exception);
        }
        super.onCreate(savedInstanceState);

        // Add the transparent controller above the SDL surface. It forwards
        // Android key codes to SDL, where MAME applies its standard bindings.
        if (!mBrokenLibraries && mLayout != null) {
            gamepadView = new VirtualGamepadView(this);
            RelativeLayout.LayoutParams overlayParams = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            mLayout.addView(gamepadView, overlayParams);
            // Keep the gamepad above the SDL surface and all native content.
            gamepadView.setElevation(12f * getResources().getDisplayMetrics().density);
            gamepadView.bringToFront();
            mLayout.invalidate();
        }
    }

    @Override
    protected void onPause() {
        if (gamepadView != null) {
            gamepadView.releaseAllKeys();
        }
        super.onPause();
    }

    @Override
    protected String[] getArguments() {
        File root = getFilesDir();
        File roms = childDirectory(root, "roms");
        File config = childDirectory(root, "config");
        File nvram = childDirectory(root, "nvram");
        File snapshots = childDirectory(root, "snapshots");
        File plugins = childDirectory(root, "plugins");

        String[] arguments = {
                "-rompath", roms.getAbsolutePath(),
                "-homepath", root.getAbsolutePath(),
                "-cfg_directory", config.getAbsolutePath(),
                "-nvram_directory", nvram.getAbsolutePath(),
                "-snapshot_directory", snapshots.getAbsolutePath(),
                "-pluginspath", plugins.getAbsolutePath(),
                "-plugins",
                "-plugin", "neoragexcombo",
                // MAME otherwise starts with UI controls disabled when the
                // emulated system exposes keyboard inputs.
                "-ui_active"
        };

        String gameId = getIntent().getStringExtra(EXTRA_GAME_ID);
        if (gameId == null || !gameId.matches("[a-z0-9][a-z0-9_-]*")) {
            return arguments;
        }

        String[] gameArguments = new String[arguments.length + 1];
        System.arraycopy(arguments, 0, gameArguments, 0, arguments.length);
        gameArguments[arguments.length] = gameId;
        return gameArguments;
    }

    private void prepareDirectories() {
        File root = getFilesDir();
        childDirectory(root, "roms");
        childDirectory(root, "config");
        childDirectory(root, "nvram");
        childDirectory(root, "snapshots");
        childDirectory(root, "plugins");
    }

    private static File childDirectory(File parent, String name) {
        File directory = new File(parent, name);
        if (!directory.exists() && !directory.mkdirs()) {
            Log.e(TAG, "Could not create directory: " + directory.getAbsolutePath());
        }
        return directory;
    }

    private void copyAssetTree(String assetPath, File destination) throws IOException {
        String[] children = getAssets().list(assetPath);
        if (children != null && children.length > 0) {
            if (!destination.exists() && !destination.mkdirs()) {
                throw new IOException("Could not create " + destination.getAbsolutePath());
            }
            for (String child : children) {
                copyAssetTree(assetPath + "/" + child, new File(destination, child));
            }
            return;
        }

        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create " + parent.getAbsolutePath());
        }

        try (InputStream input = getAssets().open(assetPath);
             FileOutputStream output = new FileOutputStream(destination, false)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            output.flush();
        }
    }
}
