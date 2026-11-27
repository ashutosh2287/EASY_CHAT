package com.chatterbox.easychat.utils;

public class PhoneNumberUtil {

    public static String normalizeToE164(String input, String defaultCountryCode) {
        if (input == null || input.trim().isEmpty()) {
            return null;
        }

        String digits = input.replaceAll("\\D", "");

        if (digits.startsWith("0")) {
            return "+" + defaultCountryCode + digits.substring(1);
        }

        if (digits.length() == 10) {
            return "+" + defaultCountryCode + digits;
        }

        if (digits.length() == 11 && digits.startsWith("1")) {
            return "+" + digits;
        }

        return "+" + digits;
    }

    public static String normalizeToE164(String input) {
        return normalizeToE164(input, "1");
    }

    public static boolean isValidE164(String phoneNumber) {
        if (phoneNumber == null) return false;
        return phoneNumber.matches("^\\+[1-9]\\d{1,14}$");
    }
}