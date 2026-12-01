package com.chatterbox.easychat.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OtpInputTest {

    @Test
    public void emptyInputIsEmptyAndIncomplete() {
        assertEquals("", OtpInput.normalize(""));
        assertEquals("", OtpInput.normalize(null));
        assertFalse(OtpInput.isComplete(""));
    }

    @Test
    public void partialInputKeepsDigitsAndIsIncomplete() {
        assertEquals("123", OtpInput.normalize("123"));
        assertFalse(OtpInput.isComplete("123"));
    }

    @Test
    public void pasteWithSpacesFillsAllBoxes() {
        assertEquals("123456", OtpInput.normalize("123 456"));
        assertTrue(OtpInput.isComplete(OtpInput.normalize("123 456")));
    }

    @Test
    public void pasteLongerThanSixIsTruncated() {
        assertEquals("123456", OtpInput.normalize("1234567890"));
        assertEquals("123456", OtpInput.append("12345", "67890"));
    }

    @Test
    public void nonDigitsAreStripped() {
        assertEquals("246", OtpInput.normalize("a2b4c6"));
        assertEquals("135", OtpInput.normalize("+1 (3) 5"));
    }

    @Test
    public void deleteRemovesLastDigitAndEmptyStaysEmpty() {
        assertEquals("12345", OtpInput.delete("123456"));
        assertEquals("", OtpInput.delete("1"));
        assertEquals("", OtpInput.delete(""));
        assertEquals("", OtpInput.delete(null));
    }

    @Test
    public void appendGrowsLeftToRight() {
        assertEquals("1", OtpInput.append("", "1"));
        assertEquals("12", OtpInput.append("1", "2"));
        assertEquals("123456", OtpInput.append("12345", "6"));
    }
}