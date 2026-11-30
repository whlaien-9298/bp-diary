package com.bpdiary.app;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Portable backup format:
 *   backup.json  (records, notes, image entry names)
 *   images/...   (original JPEG/PNG bytes)
 *
 * The archive is deliberately simple so a user can recover without this app's
 * database schema. It is a plain ZIP, not encrypted; the UI warns about that.
 */
public final class BackupManager {

    private static final String ENTRY_JSON = "backup.json";
    private static final String ENTRY_IMAGE_PREFIX = "images/";
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_JSON_BYTES = 8 * 1024 * 1024;
    private static final int MAX_IMAGE_BYTES = 25 * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 400L * 1024 * 1024;

    private BackupManager() {
    }

    public static final class Result {
        public final int records;
        public final int images;
        public final int skipped;

        Result(int records, int images, int skipped) {
            this.records = records;
            this.images = images;
            this.skipped = skipped;
        }
    }

    public static Result backup(Context context, ContentResolver resolver, Uri destination,
                                List<Reading> readings) throws Exception {
        OutputStream raw = resolver.openOutputStream(destination, "wt");
        if (raw == null) throw new IOException("Cannot open destination");
        try (OutputStream out = new BufferedOutputStream(raw)) {
            return backup(context, out, readings);
        }
    }

    static Result backup(Context context, OutputStream target, List<Reading> readings)
            throws Exception {
        JSONArray records = new JSONArray();
        Map<String, File> images = new HashMap<>();
        int imageIndex = 0;

        for (Reading reading : readings) {
            JSONObject item = new JSONObject();
            item.put("systolic", reading.systolic);
            item.put("diastolic", reading.diastolic);
            item.put("pulse", reading.pulse);
            item.put("measuredAt", reading.measuredAt);
            item.put("createdAt", reading.createdAt);
            item.put("note", reading.note);
            String entryName = null;
            if (reading.imagePath != null && !reading.imagePath.isEmpty()) {
                File image = new File(reading.imagePath);
                if (image.isFile() && image.length() > 0 && image.length() <= MAX_IMAGE_BYTES) {
                    entryName = ENTRY_IMAGE_PREFIX + imageIndex + imageExtension(image.getName());
                    images.put(entryName, image);
                    imageIndex++;
                }
            }
            if (entryName != null) item.put("image", entryName);
            records.put(item);
        }

        JSONObject root = new JSONObject();
        root.put("format", FORMAT_VERSION);
        root.put("app", "血压日记");
        root.put("exportedAt", System.currentTimeMillis());
        root.put("records", records);

        try (ZipOutputStream zip = new ZipOutputStream(target)) {
            zip.setLevel(6);
            zip.putNextEntry(new ZipEntry(ENTRY_JSON));
            zip.write(root.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();

            for (Map.Entry<String, File> image : images.entrySet()) {
                zip.putNextEntry(new ZipEntry(image.getKey()));
                try (InputStream in = new BufferedInputStream(new FileInputStream(image.getValue()))) {
                    copy(in, zip);
                }
                zip.closeEntry();
            }
        }
        return new Result(records.length(), images.size(), 0);
    }

    public static Result restore(Context context, ContentResolver resolver, Uri source)
            throws Exception {
        try (InputStream in = new BufferedInputStream(requireInput(resolver, source))) {
            return restore(context, in);
        }
    }

    static Result restore(Context context, InputStream source) throws Exception {
        File tempDir = new File(context.getCacheDir(), "restore_" + System.currentTimeMillis());
        if (!tempDir.mkdirs()) throw new IOException("Cannot create restore directory");

        JSONObject root = null;
        Map<String, File> images = new HashMap<>();
        long total = 0;
        int entries = 0;

        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(source))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > 12000) throw new IOException("Too many entries");
                String name = entry.getName();
                if (ENTRY_JSON.equals(name)) {
                    byte[] bytes = readLimited(zip, MAX_JSON_BYTES);
                    root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
                } else if (name.startsWith(ENTRY_IMAGE_PREFIX) && !entry.isDirectory()) {
                    File image = new File(tempDir, "image_" + images.size());
                    try (OutputStream out = new BufferedOutputStream(new FileOutputStream(image))) {
                        total += copyLimited(zip, out, MAX_IMAGE_BYTES);
                    }
                    if (total > MAX_TOTAL_BYTES) throw new IOException("Backup too large");
                    images.put(name, image);
                }
                zip.closeEntry();
            }
        }

        if (root == null) throw new IOException("Missing backup.json");
        if (root.optInt("format", 0) != FORMAT_VERSION) {
            throw new IOException("Unsupported backup format");
        }
        JSONArray records = root.optJSONArray("records");
        if (records == null) throw new IOException("Missing records");

        ReadingRepository repository = new ReadingRepository(context);
        int restored = 0;
        int skipped = 0;
        try {
            for (int i = 0; i < records.length(); i++) {
                JSONObject item = records.optJSONObject(i);
                if (item == null) continue;
                int sys = item.optInt("systolic", 0);
                int dia = item.optInt("diastolic", 0);
                int pulse = item.optInt("pulse", 0);
                long measuredAt = item.optLong("measuredAt", 0);
                if (sys < 60 || sys > 260 || dia < 30 || dia > 180
                        || pulse < 30 || pulse > 220 || sys <= dia || measuredAt <= 0) {
                    skipped++;
                    continue;
                }
                if (repository.hasDuplicate(measuredAt, sys, dia, pulse)) {
                    skipped++;
                    continue;
                }

                String imagePath = null;
                String imageEntry = item.optString("image", "");
                File image = images.get(imageEntry);
                if (image != null && image.isFile()) {
                    imagePath = ImageStore.copyIntoReadingStorage(context, image);
                }
                Reading reading = new Reading(0, sys, dia, pulse, measuredAt,
                        item.optString("note", ""), imagePath, item.optLong("createdAt", 0));
                long id = repository.insert(reading);
                if (id > 0) {
                    restored++;
                } else {
                    ImageStore.deleteQuietly(imagePath);
                    skipped++;
                }
            }
        } finally {
            repository.close();
        }

        for (File image : images.values()) {
            //noinspection ResultOfMethodCallIgnored
            image.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        tempDir.delete();
        return new Result(restored, images.size(), skipped);
    }

    private static String imageExtension(String name) {
        String lower = name.toLowerCase(Locale.US);
        if (lower.endsWith(".png")) return ".png";
        if (lower.endsWith(".webp")) return ".webp";
        return ".jpg";
    }

    private static InputStream requireInput(ContentResolver resolver, Uri uri) throws IOException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("Cannot open backup");
        return in;
    }

    private static byte[] readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        int read;
        int total = 0;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > max) throw new IOException("Entry too large");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static long copyLimited(InputStream in, OutputStream out, int max) throws IOException {
        byte[] buffer = new byte[32 * 1024];
        int read;
        long total = 0;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > max) throw new IOException("Entry too large");
            out.write(buffer, 0, read);
        }
        return total;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[32 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
    }
}
