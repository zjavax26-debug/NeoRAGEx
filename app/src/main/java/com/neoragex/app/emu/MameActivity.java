package com.neoragex.app.emu;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * SDL host activity for the MAME Neo Geo runtime.
 *
 * The MAME native libraries are supplied by the dedicated native build
 * workflow. The normal Android launcher remains MainActivity.
 */
public final class MameActivity extends SDLActivity {
    private static final String TAG = "NeoRAGEx.MAME";
    private static final String PLUGIN_ASSET_ROOT = "neoragex-plugins";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prepareDirectories();
        try {
            copyAssetTree(PLUGIN_ASSET_ROOT, new File(getFilesDir(), "plugins"));
        } catch (IOException exception) {
            Log.e(TAG, "Could not install the combo recorder plugin", exception);
        }
        super.onCreate(savedInstanceState);
    }

    @Override
    protected String[] getArguments() {
        File root = getFilesDir();
        File roms = childDirectory(root, "roms");
        File home = childDirectory(root, "mame-home");
        File config = childDirectory(root, "config");
        File nvram = childDirectory(root, "nvram");
        File snapshots = childDirectory(root, "snapshots");
        File plugins = childDirectory(root, "plugins");

        return new String[] {
                "-rompath", roms.getAbsolutePath(),
                "-homepath", home.getAbsolutePath(),
                "-cfg_directory", config.getAbsolutePath(),
                "-nvram_directory", nvram.getAbsolutePath(),
                "-snapshot_directory", snapshots.getAbsolutePath(),
                "-pluginspath", plugins.getAbsolutePath(),
                "-plugins",
                "-plugin", "neoragexcombo"
        };
    }

    private void prepareDirectories() {
        File root = getFilesDir();
        childDirectory(root, "roms");
        childDirectory(root, "mame-home");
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
