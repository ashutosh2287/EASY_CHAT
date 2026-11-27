package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PhoneNumberUtilTest {

    @Test
    public void normalizeToE164_returnsNullForNullInput() {
        assertNull(PhoneNumberUtil.normalizeToE164(null, "91"));
    }

    @Test
    public void normalizeToE164_returnsNullForBlankInput() {
        assertNull(PhoneNumberUtil.normalizeToE164("   ", "91"));
    }

    @Test
    public void normalizeToE164_addsDefaultCountryCodeToTenDigitNumber() {
        assertEquals("+919876543210", PhoneNumberUtil.normalizeToE164("9876543210", "91"));
    }

    @Test
    public void normalizeToE164_stripsFormattingCharacters() {
        assertEquals("+19876543210", PhoneNumberUtil.normalizeToE164("(987) 654-3210", "1"));
    }

    @Test
    public void normalizeToE164_replacesLeadingZeroWithCountryCode() {
        assertEquals("+919876543210", PhoneNumberUtil.normalizeToE164("09876543210", "91"));
    }

    @Test
    public void normalizeToE164_keepsElevenDigitUsNumber() {
        assertEquals("+19876543210", PhoneNumberUtil.normalizeToE164("19876543210", "1"));
    }

    @Test
    public void normalizeToE164_keepsAlreadyInternationalNumber() {
        assertEquals("+919876543210", PhoneNumberUtil.normalizeToE164("+91 98765 43210", "1"));
    }

    @Test
    public void normalizeToE164_defaultOverloadUsesUsCountryCode() {
        assertEquals("+19876543210", PhoneNumberUtil.normalizeToE164("9876543210"));
    }

    @Test
    public void isValidE164_acceptsValidNumbers() {
        assertTrue(PhoneNumberUtil.isValidE164("+919876543210"));
        assertTrue(PhoneNumberUtil.isValidE164("+12"));
        assertTrue(PhoneNumberUtil.isValidE164("+123456789012345"));
    }

    @Test
    public void isValidE164_rejectsInvalidNumbers() {
        assertFalse(PhoneNumberUtil.isValidE164(null));
        assertFalse(PhoneNumberUtil.isValidE164(""));
        assertFalse(PhoneNumberUtil.isValidE164("9876543210"));
        assertFalse(PhoneNumberUtil.isValidE164("+09876543210"));
        assertFalse(PhoneNumberUtil.isValidE164("+1234567890123456"));
        assertFalse(PhoneNumberUtil.isValidE164("+91 98765 43210"));
    }
}
