package com.neoragex.app.combo;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Small private-storage library for saved combo sequences. */
public final class ComboLibrary {
    private static final String FILE_SUFFIX = ".ngcombo.json";
    private static final int BUFFER_SIZE = 4096;

    private final File directory;

    public ComboLibrary(Context context) throws IOException {
        if (context == null) {
            throw new IllegalArgumentException("context cannot be null");
        }
        directory = new File(context.getFilesDir(), "neoragex-combos");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Could not create combo library directory");
        }
        if (!directory.isDirectory()) {
            throw new IOException("Combo library path is not a directory");
        }
    }

    /** Save atomically and return the opaque ID used to load or delete the sequence. */
    public String save(ComboSequence sequence) throws IOException, JSONException {
        if (sequence == null) {
            throw new IllegalArgumentException("sequence cannot be null");
        }

        String id = UUID.randomUUID().toString().replace("-", "");
        AtomicFile file = new AtomicFile(fileFor(id));
        FileOutputStream output = file.startWrite();
        try {
            byte[] data = ComboJsonCodec.encode(sequence).getBytes(StandardCharsets.UTF_8);
            output.write(data);
            file.finishWrite(output);
            return id;
        } catch (IOException | JSONException | RuntimeException exception) {
            file.failWrite(output);
            throw exception;
        }
    }

    /**
     * Rename a sequence without changing its file ID. MAME macro-slot assignments
     * refer to the file name, so preserving the ID keeps those assignments valid.
     */
    public void rename(String id, String newName) throws IOException, JSONException {
        ComboSequence original = load(id);
        ComboSequence renamed = new ComboSequence(
                newName,
                original.getGameId(),
                original.getPlayer(),
                original.getFrameRateHz(),
                original.getDurationFrames(),
                original.getEvents());

        AtomicFile file = new AtomicFile(fileFor(id));
        FileOutputStream output = file.startWrite();
        try {
            byte[] data = ComboJsonCodec.encode(renamed).getBytes(StandardCharsets.UTF_8);
            output.write(data);
            file.finishWrite(output);
        } catch (IOException | JSONException | RuntimeException exception) {
            file.failWrite(output);
            throw exception;
        }
    }

    public ComboSequence load(String id) throws IOException, JSONException {
        AtomicFile file = new AtomicFile(fileFor(id));
        try (FileInputStream input = file.openRead();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return ComboJsonCodec.decode(new String(output.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    public void delete(String id) {
        new AtomicFile(fileFor(id)).delete();
    }

    /** Return saved sequences newest-first. The returned list is immutable. */
    public List<Entry> list() throws IOException, JSONException {
        File[] files = directory.listFiles((parent, name) -> name.endsWith(FILE_SUFFIX));
        if (files == null || files.length == 0) {
            return Collections.emptyList();
        }

        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        ArrayList<Entry> entries = new ArrayList<>(files.length);
        for (File file : files) {
            String fileName = file.getName();
            String id = fileName.substring(0, fileName.length() - FILE_SUFFIX.length());
            entries.add(new Entry(id, load(id)));
        }
        return Collections.unmodifiableList(entries);
    }

    private File fileFor(String id) {
        if (id == null || !id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,127}")) {
            throw new IllegalArgumentException("Invalid combo ID");
        }
        return new File(directory, id + FILE_SUFFIX);
    }

    public static final class Entry {
        private final String id;
        private final ComboSequence sequence;

        private Entry(String id, ComboSequence sequence) {
            this.id = id;
            this.sequence = sequence;
        }

        public String getId() {
            return id;
        }

        public ComboSequence getSequence() {
            return sequence;
        }
    }
}
