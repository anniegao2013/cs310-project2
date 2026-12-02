package com.team8.splitsmart.expense;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;

import com.team8.splitsmart.ValidationException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads picked images, shrinks them, and converts between bitmaps and the stored base64 text. */
public final class ReceiptImage {
    private static final int MAX_DIMENSION = 1600;
    private static final int JPEG_QUALITY = 80;

    private ReceiptImage() {
    }

    /** Reads an image from a content URI and returns a base64 JPEG, downsampled to a sensible size. */
    public static String encode(ContentResolver resolver, Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = resolver.openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("Could not open the image");
                }
                BitmapFactory.decodeStream(in, null, bounds);
            }

            int sampleSize = 1;
            while (bounds.outWidth / sampleSize > MAX_DIMENSION || bounds.outHeight / sampleSize > MAX_DIMENSION) {
                sampleSize *= 2;
            }

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize;
            Bitmap bitmap;
            try (InputStream in = resolver.openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("Could not open the image");
                }
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            if (bitmap == null) {
                throw new IOException("That file is not a readable image");
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
            bitmap.recycle();
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (IOException | SecurityException e) {
            throw new ValidationException("Could not read that image: " + e.getMessage());
        }
    }

    /** Decodes stored base64 image text; returns null for missing or unreadable data. */
    public static Bitmap decode(String imageData) {
        return decode(imageData, MAX_DIMENSION);
    }

    /** Decodes stored base64 image text, downsampling so the largest side is at most {@code maxDimension}. */
    public static Bitmap decode(String imageData, int maxDimension) {
        if (imageData == null || imageData.isEmpty()) {
            return null;
        }
        try {
            byte[] bytes = Base64.decode(imageData, Base64.DEFAULT);

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            int sampleSize = 1;
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2;
            }

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleSize;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Best-effort display name for a picked content URI. */
    public static String fileName(ContentResolver resolver, Uri uri) {
        String name = null;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    name = cursor.getString(index);
                }
            }
        } catch (RuntimeException ignored) {
            // Some providers do not expose a display name; fall back to a generated one.
        }
        return name == null || name.trim().isEmpty()
                ? "receipt-" + System.currentTimeMillis() + ".jpg"
                : name.trim();
    }
}
