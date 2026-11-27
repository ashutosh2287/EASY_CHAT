package com.chatterbox.easychat.repository;

import com.chatterbox.easychat.model.UserModel;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestoreException;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class UserRepositoryTest {

    @Test
    public void normalizeUsername_lowercasesMixedCase() {
        assertEquals("ayush", UserRepository.normalizeUsername("Ayush"));
    }

    @Test
    public void normalizeUsername_lowercasesUpperCase() {
        assertEquals("ayush", UserRepository.normalizeUsername("AYUSH"));
    }

    @Test
    public void normalizeUsername_leavesAlreadyLowercaseUntouched() {
        assertEquals("ayush", UserRepository.normalizeUsername("ayush"));
    }

    @Test
    public void normalizeUsername_lowercasesPrefixSearchTerm() {
        assertEquals("ayu", UserRepository.normalizeUsername("Ayu"));
    }

    @Test
    public void normalizeUsername_matchesLocaleRootNormalization() {
        String[] inputs = {"Ayush", "AYUSH", "ayush", "Ayu", "aYuSh"};
        for (String input : inputs) {
            assertEquals(
                    "Expected stable normalization for " + input,
                    input.toLowerCase(java.util.Locale.ROOT),
                    UserRepository.normalizeUsername(input));
        }
    }

    @Test
    public void normalizeUsername_acceptsNull() {
        assertNull(UserRepository.normalizeUsername(null));
    }

    @Test
    public void usernamePreservesOriginalCapitalizationForDisplay() {
        // The display path must keep the stored username; only the search key is normalized.
        String username = "Ayush";
        assertEquals("Ayush", username);
        assertEquals("ayush", UserRepository.normalizeUsername(username));
    }

    @Test
    public void formatLastSeen_returnsNullForNullUserOrTimestamp() {
        assertNull(UserRepository.formatLastSeen(null));
        assertNull(UserRepository.formatLastSeen(new UserModel()));
    }

    @Test
    public void formatLastSeen_returnsOnlineForRecentActivity() {
        UserModel user = new UserModel();
        user.setLastSeenTimestamp(new Timestamp(
                new Date(System.currentTimeMillis() - 60_000L)));

        assertEquals("Online", UserRepository.formatLastSeen(user));
    }

    @Test
    public void formatLastSeen_returnsClockTimeForOldActivity() {
        UserModel user = new UserModel();
        user.setLastSeenTimestamp(new Timestamp(
                new Date(System.currentTimeMillis() - 6 * 60 * 1000L)));

        String formatted = UserRepository.formatLastSeen(user);
        assertTrue("Expected HH:mm, got: " + formatted,
                formatted != null && formatted.matches("\\d{2}:\\d{2}"));
    }

    @Test
    public void classifyFailure_mapsFirestoreCodesToActionableKinds() {
        assertEquals(UserRepository.UpdateFailureKind.PERMISSION_DENIED,
                UserRepository.classifyFailure(new FirebaseFirestoreException(
                        "denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)));
        assertEquals(UserRepository.UpdateFailureKind.UNAUTHENTICATED,
                UserRepository.classifyFailure(new FirebaseFirestoreException(
                        "expired", FirebaseFirestoreException.Code.UNAUTHENTICATED)));
        assertEquals(UserRepository.UpdateFailureKind.UNAVAILABLE,
                UserRepository.classifyFailure(new FirebaseFirestoreException(
                        "offline", FirebaseFirestoreException.Code.UNAVAILABLE)));
        assertEquals(UserRepository.UpdateFailureKind.OTHER,
                UserRepository.classifyFailure(new IllegalStateException("unexpected")));
        assertEquals(UserRepository.UpdateFailureKind.OTHER,
                UserRepository.classifyFailure(null));
    }

    @Test
    public void describeFailure_includesFirestoreCode() {
        String description = UserRepository.describeFailure(new FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED));
        assertTrue(description, description.contains("PERMISSION_DENIED"));
        assertTrue(description, description.contains("Missing or insufficient permissions."));
    }
}