package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class ImageResizeMathTest {

    @Test
    public void inSampleSize_neverUpscalesAndUsesPowerOfTwo() {
        assertEquals(1, ImageResizeMath.inSampleSize(800, 600, 1600));
        assertEquals(2, ImageResizeMath.inSampleSize(3200, 2400, 1600));
        assertEquals(4, ImageResizeMath.inSampleSize(6400, 3600, 1600));
        assertEquals(2, ImageResizeMath.inSampleSize(4000, 1000, 1600));
        assertEquals(1, ImageResizeMath.inSampleSize(0, 100, 1600));
    }

    @Test
    public void decodeAndScale_keepsAspectRatioAndLongSideLimit() {
        assertArrayEquals(new int[] { 1600, 1200 },
                ImageResizeMath.decodeAndScale(4032, 3024, 1600));
        assertArrayEquals(new int[] { 800, 600 },
                ImageResizeMath.decodeAndScale(800, 600, 1600));
    }

    @Test
    public void scaleToLongSide_handlesPortraitAndInvalidInput() {
        assertArrayEquals(new int[] { 240, 320 },
                ImageResizeMath.scaleToLongSide(1200, 1600, 320));
        assertArrayEquals(new int[] { 1, 1 }, ImageResizeMath.scaleToLongSide(0, 0, 320));
    }

    @Test
    public void compressionQuality_hasAFloor() {
        assertEquals(70, ImageResizeMath.nextQuality(80));
        assertEquals(50, ImageResizeMath.nextQuality(50));
        assertEquals(50, ImageResizeMath.nextQuality(30));
    }

    @Test
    public void bubbleDimensions_preservesAspectWithBounds() {
        assertArrayEquals(new int[] { 300, 200 },
                ImageResizeMath.bubbleDimensions(1200, 800, 300, 80, 400));
        assertArrayEquals(new int[] { 300, 400 },
                ImageResizeMath.bubbleDimensions(100, 1000, 300, 80, 400));
    }
}
