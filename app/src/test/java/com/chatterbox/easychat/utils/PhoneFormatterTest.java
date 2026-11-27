package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class PhoneFormatterTest {

    @Test
    public void nullAndBlankReturnNull() {
        assertNull(PhoneFormatter.format(null));
        assertNull(PhoneFormatter.format("   "));
        assertNull(PhoneFormatter.format("---"));
    }

    @Test
    public void tenDigitNumberIsGroupedThreeThreeFour() {
        assertEquals("987 654 3210", PhoneFormatter.format("9876543210"));
    }

    @Test
    public void internationalNumberKeepsPlusPrefix() {
        assertEquals("+91 987 654 3210", PhoneFormatter.format("+91-9876543210"));
    }

    @Test
    public void punctuationAndSpacesAreRemoved() {
        assertEquals("+1 415 555 2671", PhoneFormatter.format("+1 (415) 555-2671"));
    }

    @Test
    public void shortNumberUsesThreeDigitGroups() {
        assertEquals("123 45", PhoneFormatter.format("12345"));
    }
}
