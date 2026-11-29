package com.chatterbox.easychat.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class InviteLinkTest {

    private static final String UID = "alice_123";
    private static final String CODE = "ABCDEF1234567890abcdef";

    @Test
    public void generatedCodeIsUnpaddedBase64UrlOfSixteenBytes() {
        String code = InviteLink.generateCode();
        assertTrue(InviteLink.isValidCode(code));
        assertEquals(22, code.length());
        assertFalse(code.contains("="));
        assertFalse(code.equals(InviteLink.generateCode()));
    }

    @Test
    public void fullLinkRoundTripsWithOwner() {
        InviteLink.Parsed parsed = InviteLink.parse(InviteLink.build(UID, CODE));
        assertNotNull(parsed);
        assertEquals(UID, parsed.uid);
        assertEquals(CODE, parsed.code);
    }

    @Test
    public void bareCodeParsesWithoutOwner() {
        InviteLink.Parsed parsed = InviteLink.parse("  " + CODE + "  ");
        assertNotNull(parsed);
        assertNull(parsed.uid);
        assertEquals(CODE, parsed.code);
    }

    @Test
    public void malformedInputsAreRejected() {
        assertNull(InviteLink.parse(null));
        assertNull(InviteLink.parse(""));
        assertNull(InviteLink.parse("short"));
        assertNull(InviteLink.parse("https://u/" + UID + "/" + CODE));
        assertNull(InviteLink.parse("easychat://other/" + UID + "/" + CODE));
        assertNull(InviteLink.parse("easychat://u/" + UID + "/" + CODE + "/extra"));
        assertNull(InviteLink.parse("easychat://u/" + UID + "/" + CODE + "?x=1"));
        assertNull(InviteLink.parse("easychat://u/" + UID + "/short"));
        assertNull(InviteLink.parse("easychat://u/bad uid/" + CODE));
    }
}
