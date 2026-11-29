package com.chatterbox.easychat.utils;

/** Pure sizing math for chat images, kept free of Android classes for JVM tests. */
public final class ImageResizeMath {

    public static final int MAX_LONG_SIDE = 1600;
    public static final int THUMB_LONG_SIDE = 320;
    public static final int MIN_JPEG_QUALITY = 50;
    public static final int JPEG_QUALITY_STEP = 10;

    private ImageResizeMath() {
    }

    /** Largest power-of-two sample size that keeps the long side at or above maxSide. */
    public static int inSampleSize(int sourceWidth, int sourceHeight, int maxSide) {
        if (sourceWidth <= 0 || sourceHeight <= 0 || maxSide <= 0) {
            return 1;
        }
        int longSide = Math.max(sourceWidth, sourceHeight);
        int sample = 1;
        while (longSide / (sample * 2) >= maxSide) {
            sample *= 2;
        }
        return sample;
    }

    /** Dimensions after decoding with inSampleSize, then limiting the long side. */
    public static int[] decodeAndScale(int sourceWidth, int sourceHeight, int maxSide) {
        int sample = inSampleSize(sourceWidth, sourceHeight, maxSide);
        int width = Math.max(1, sourceWidth / sample);
        int height = Math.max(1, sourceHeight / sample);
        return scaleToLongSide(width, height, maxSide);
    }

    /** Preserves aspect ratio; never upscales. */
    public static int[] scaleToLongSide(int width, int height, int maxSide) {
        if (width <= 0 || height <= 0 || maxSide <= 0) {
            return new int[] { Math.max(1, width), Math.max(1, height) };
        }
        long longest = Math.max(width, height);
        if (longest <= maxSide) {
            return new int[] { width, height };
        }
        double ratio = (double) maxSide / longest;
        return new int[] {
                Math.max(1, (int) Math.round(width * ratio)),
                Math.max(1, (int) Math.round(height * ratio))
        };
    }

    /** Quality used after one failed size check; bounded so text stays legible. */
    public static int nextQuality(int quality) {
        return Math.max(MIN_JPEG_QUALITY, quality - JPEG_QUALITY_STEP);
    }

    /** Dimensions for a bubble whose width is already known in pixels. */
    public static int[] bubbleDimensions(int imageWidth, int imageHeight, int maxWidthPx,
                                         int minHeightPx, int maxHeightPx) {
        if (imageWidth <= 0 || imageHeight <= 0 || maxWidthPx <= 0) {
            return new int[] { maxWidthPx, Math.max(1, minHeightPx) };
        }
        int height = Math.max(1, (int) Math.round((double) maxWidthPx * imageHeight / imageWidth));
        height = Math.max(Math.max(1, minHeightPx), Math.min(height, Math.max(1, maxHeightPx)));
        return new int[] { maxWidthPx, height };
    }
}
