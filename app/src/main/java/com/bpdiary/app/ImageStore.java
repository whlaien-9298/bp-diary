package com.bpdiary.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Random;

public final class ImageStore {

    private static final int MAX_OCR_SIDE = 1800;

    private ImageStore() {
    }

    public static File createCaptureFile(Context context) throws IOException {
        File dir = captureDir(context);
        return new File(dir, "capture_" + System.currentTimeMillis() + ".jpg");
    }

    public static String copyToCache(Context context, Uri uri) throws IOException {
        File dir = captureDir(context);
        File target = new File(dir, "import_" + System.currentTimeMillis() + ".jpg");
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(target)) {
            if (in == null) throw new IOException("Cannot open image");
            byte[] buffer = new byte[32 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        return target.getAbsolutePath();
    }

    private static File captureDir(Context context) throws IOException {
        File dir = new File(context.getCacheDir(), "captures");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create capture directory");
        }
        return dir;
    }

    public static Bitmap decode(String path, int maxSide) throws IOException {
        if (path == null || path.isEmpty()) throw new IOException("Empty image path");
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Invalid image");
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        int sample = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / sample > maxSide * 2) {
            sample *= 2;
        }
        options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeFile(path, options);
        if (bitmap == null) throw new IOException("Cannot decode image");

        bitmap = applyExifRotation(path, bitmap);
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int largest = Math.max(w, h);
        if (largest > maxSide) {
            float ratio = maxSide / (float) largest;
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.max(1, Math.round(w * ratio)),
                    Math.max(1, Math.round(h * ratio)), true);
            if (scaled != bitmap) bitmap.recycle();
            bitmap = scaled;
        }
        return bitmap;
    }

    public static Bitmap decodeForOcr(String path) throws IOException {
        return decode(path, MAX_OCR_SIDE);
    }

    private static Bitmap applyExifRotation(String path, Bitmap bitmap) {
        try {
            ExifInterface exif = new ExifInterface(path);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(90);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(180);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(270);
                    break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                    matrix.postScale(-1, 1);
                    break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                    matrix.postScale(1, -1);
                    break;
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    matrix.postRotate(90);
                    matrix.postScale(-1, 1);
                    break;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    matrix.postRotate(270);
                    matrix.postScale(-1, 1);
                    break;
                default:
                    return bitmap;
            }
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0,
                    bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (IOException | RuntimeException e) {
            return bitmap;
        }
    }

    public static String saveReadingImage(Context context, Bitmap bitmap) throws IOException {
        File dir = new File(context.getFilesDir(), "readings");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create image directory");
        String name = String.format(Locale.US, "reading_%d_%04d.jpg",
                System.currentTimeMillis(), new Random().nextInt(10000));
        File target = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(target)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) {
                throw new IOException("Cannot encode image");
            }
        }
        return target.getAbsolutePath();
    }

    public static String copyIntoReadingStorage(Context context, File source) throws IOException {
        File dir = new File(context.getFilesDir(), "readings");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create image directory");
        String name = String.format(Locale.US, "restored_%d_%04d%s",
                System.currentTimeMillis(), new Random().nextInt(10000),
                extension(source.getName()));
        File target = new File(dir, name);
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[32 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        return target.getAbsolutePath();
    }

    private static String extension(String name) {
        String lower = name.toLowerCase(Locale.US);
        if (lower.endsWith(".png")) return ".png";
        if (lower.endsWith(".webp")) return ".webp";
        return ".jpg";
    }

    public static void deleteQuietly(String path) {
        if (path == null || path.isEmpty()) return;
        try {
            File file = new File(path);
            if (file.exists()) file.delete();
        } catch (RuntimeException ignored) {
        }
    }
}
