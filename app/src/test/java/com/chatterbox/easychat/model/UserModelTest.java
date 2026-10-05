package com.chatterbox.easychat.model;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class UserModelTest {

    @Test
    public void defaultConstructor_createsEmptyModel() {
        UserModel model = new UserModel();
        assertNull(model.getPhone());
        assertNull(model.getUsername());
        assertNull(model.getCreatedTimestamp());
        assertNull(model.getUserId());
        assertNull(model.getFcmToken());
        assertNull(model.getProfilePic());
    }

    @Test
    public void constructorWithArgs_setsFields() {
        Timestamp ts = new Timestamp(new Date(1234567890000L));
        UserModel model = new UserModel("+1234567890", "testuser", ts, "user123");

        assertEquals("+1234567890", model.getPhone());
        assertEquals("testuser", model.getUsername());
        assertSame(ts, model.getCreatedTimestamp());
        assertEquals("user123", model.getUserId());
        assertEquals("profilePics/default_profile_pic.png", model.getProfilePic());
        assertNull(model.getFcmToken());
    }

    @Test
    public void setters_updateFields() {
        UserModel model = new UserModel();
        Timestamp ts = new Timestamp(new Date());

        model.setPhone("+0987654321");
        model.setUsername("newuser");
        model.setCreatedTimestamp(ts);
        model.setUserId("user456");
        model.setFcmToken("fcm_token_123");
        model.setProfilePic("custom_pic.jpg");

        assertEquals("+0987654321", model.getPhone());
        assertEquals("newuser", model.getUsername());
        assertSame(ts, model.getCreatedTimestamp());
        assertEquals("user456", model.getUserId());
        assertEquals("fcm_token_123", model.getFcmToken());
        assertEquals("custom_pic.jpg", model.getProfilePic());
    }

    @Test
    public void setters_acceptNullValues() {
        UserModel model = new UserModel("phone", "user", new Timestamp(new Date()), "id");
        model.setPhone(null);
        model.setUsername(null);
        model.setCreatedTimestamp(null);
        model.setUserId(null);
        model.setFcmToken(null);
        model.setProfilePic(null);

        assertNull(model.getPhone());
        assertNull(model.getUsername());
        assertNull(model.getCreatedTimestamp());
        assertNull(model.getUserId());
        assertNull(model.getFcmToken());
        assertNull(model.getProfilePic());
    }
}