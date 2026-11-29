package com.chatterbox.easychat.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Decodes, downscales and JPEG-compresses a picked photo without storing EXIF. */
public final class ChatImageCompressor {

    public static final int MAX_BYTES = ImageCompressionPlanner.TARGET_BYTES;

    private ChatImageCompressor() {
    }

    public static final class Result {
        public final byte[] full;
        public final byte[] thumbnail;
        public final int width;
        public final int height;

        Result(byte[] full, byte[] thumbnail, int width, int height) {
            this.full = full;
            this.thumbnail = thumbnail;
            this.width = width;
            this.height = height;
        }
    }

    /** Raised when even the smallest attempt is over the safe upload size. */
    public static final class TooLargeException extends IOException {
        TooLargeException(int bytes) {
            super("Compressed image is still " + bytes + " bytes");
        }
    }

    /** Runs on a background thread; Photo Picker Uris need no storage permission. */
    @SuppressWarnings("deprecation")
    public static Result compress(Context context, Uri uri) throws IOException {
        int rotation = readRotation(context, uri);

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(stream, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Image could not be decoded");
        }

        int sample = ImageResizeMath.inSampleSize(
                bounds.outWidth, bounds.outHeight, ImageResizeMath.MAX_LONG_SIDE);
        int[] target = ImageResizeMath.decodeAndScale(
                bounds.outWidth, bounds.outHeight, ImageResizeMath.MAX_LONG_SIDE);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            decoded = BitmapFactory.decodeStream(stream, null, options);
        }
        if (decoded == null) {
            throw new IOException("Image could not be decoded");
        }

        Bitmap scaled = Bitmap.createScaledBitmap(decoded, target[0], target[1], true);
        if (decoded != scaled) {
            decoded.recycle();
        }
        Bitmap oriented = rotate(scaled, rotation);
        Bitmap finalBitmap = oriented;
        Bitmap thumb = null;
        try {
            byte[] full = null;
            int attempt = 0;
            while (true) {
                int[] size = ImageResizeMath.scaleToLongSide(
                        oriented.getWidth(), oriented.getHeight(),
                        ImageCompressionPlanner.longSide(attempt));
                Bitmap candidate = size[0] == oriented.getWidth() && size[1] == oriented.getHeight()
                        ? oriented
                        : Bitmap.createScaledBitmap(oriented, size[0], size[1], true);
                byte[] bytes = compress(candidate, ImageCompressionPlanner.quality(attempt));
                if (ImageCompressionPlanner.isUnderTarget(bytes.length)
                        || attempt == ImageCompressionPlanner.attemptCount() - 1) {
                    full = bytes;
                    finalBitmap = candidate;
                    break;
                }
                if (candidate != oriented) {
                    candidate.recycle();
                }
                attempt = ImageCompressionPlanner.nextAttempt(attempt, bytes.length);
            }
            if (ImageCompressionPlanner.isTooLarge(full.length)) {
                throw new TooLargeException(full.length);
            }

            int[] thumbSize = ImageResizeMath.scaleToLongSide(
                    finalBitmap.getWidth(), finalBitmap.getHeight(), ImageResizeMath.THUMB_LONG_SIDE);
            thumb = Bitmap.createScaledBitmap(finalBitmap, thumbSize[0], thumbSize[1], true);
            byte[] thumbnail = compress(thumb, 80);
            return new Result(full, thumbnail, finalBitmap.getWidth(), finalBitmap.getHeight());
        } finally {
            if (finalBitmap != oriented) {
                finalBitmap.recycle();
            }
            if (oriented != scaled) {
                oriented.recycle();
            }
            scaled.recycle();
            if (thumb != null) {
                thumb.recycle();
            }
        }
    }

    private static int readRotation(Context context, Uri uri) {
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) {
                return 0;
            }
            ExifInterface exif = new ExifInterface(stream);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) {
                return 90;
            }
            if (orientation == ExifInterface.ORIENTATION_ROTATE_180) {
                return 180;
            }
            if (orientation == ExifInterface.ORIENTATION_ROTATE_270) {
                return 270;
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // Missing EXIF just means the photo is already upright.
        }
        return 0;
    }

    private static Bitmap rotate(Bitmap bitmap, int degrees) {
        if (degrees == 0) {
            return bitmap;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(),
                matrix, true);
        return rotated;
    }

    private static byte[] compress(Bitmap bitmap, int quality) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
            throw new IOException("JPEG encoding failed");
        }
        return output.toByteArray();
    }
}
