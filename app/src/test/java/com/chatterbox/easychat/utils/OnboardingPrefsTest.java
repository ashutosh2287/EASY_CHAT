package com.chatterbox.easychat.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class OnboardingPrefsTest {

    @Test
    public void loggedInAlwaysGoesToMain() {
        assertEquals(OnboardingPrefs.DEST_MAIN, OnboardingPrefs.nextDestination(true, false));
        assertEquals(OnboardingPrefs.DEST_MAIN, OnboardingPrefs.nextDestination(true, true));
    }

    @Test
    public void firstRunGoesToOnboarding() {
        assertEquals(OnboardingPrefs.DEST_ONBOARDING, OnboardingPrefs.nextDestination(false, false));
    }

    @Test
    public void completedOnboardingGoesToLogin() {
        assertEquals(OnboardingPrefs.DEST_LOGIN, OnboardingPrefs.nextDestination(false, true));
    }
}
