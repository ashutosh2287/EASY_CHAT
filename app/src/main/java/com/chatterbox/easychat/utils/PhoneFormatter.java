package com.chatterbox.easychat.utils;

/**
 * Small, dependency-free phone formatter used by the contact information screen.
 * It preserves an international "+" prefix and groups the national number as
 * 3-3-4 when it is 10 digits long; shorter/unknown numbers use 3-digit groups.
 */
public final class PhoneFormatter {

    private PhoneFormatter() {
    }

    public static String format(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        boolean international = trimmed.startsWith("+");
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        if (digits.length() == 0) {
            return null;
        }

        String grouped;
        if (digits.length() == 10) {
            grouped = digits.substring(0, 3) + " " + digits.substring(3, 6)
                    + " " + digits.substring(6);
        } else if (digits.length() > 10) {
            int countryLength = digits.length() - 10;
            grouped = digits.substring(0, countryLength) + " "
                    + digits.substring(countryLength, countryLength + 3) + " "
                    + digits.substring(countryLength + 3, countryLength + 6) + " "
                    + digits.substring(countryLength + 6);
        } else {
            StringBuilder chunks = new StringBuilder();
            for (int i = 0; i < digits.length(); i += 3) {
                if (i > 0) {
                    chunks.append(' ');
                }
                chunks.append(digits, i, Math.min(i + 3, digits.length()));
            }
            grouped = chunks.toString();
        }
        return international ? "+" + grouped : grouped;
    }
}
