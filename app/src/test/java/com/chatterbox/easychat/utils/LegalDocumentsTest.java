package com.chatterbox.easychat.utils;

import com.chatterbox.easychat.R;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class LegalDocumentsTest {

    @Test
    public void picksTheBundledDocument() {
        assertEquals("privacy_policy.txt", LegalDocuments.asset(LegalDocuments.PRIVACY));
        assertEquals("terms_of_service.txt", LegalDocuments.asset(LegalDocuments.TERMS));
        assertEquals(R.string.privacy_policy, LegalDocuments.title(LegalDocuments.PRIVACY));
        assertEquals(R.string.terms_of_service, LegalDocuments.title(LegalDocuments.TERMS));
    }
}
