package com.chatterbox.easychat.utils;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/** Strict invite-link codec: 16 random bytes as unpadded Base64-URL. */
public final class InviteLink {

    public static final String SCHEME = "easychat";
    public static final String HOST = "u";

    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{22}");
    private static final Pattern UID = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    public static final class Parsed {
        /** Null when the user pasted a bare code. */
        public final String uid;
        public final String code;

        private Parsed(String uid, String code) {
            this.uid = uid;
            this.code = code;
        }
    }

    private InviteLink() {
    }

    public static String generateCode() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String build(String uid, String code) {
        return SCHEME + "://" + HOST + "/" + uid + "/" + code;
    }

    public static boolean isValidCode(String value) {
        return value != null && CODE.matcher(value).matches();
    }

    public static boolean isValidUid(String value) {
        return value != null && UID.matcher(value).matches();
    }

    /** Accepts only easychat://u/<uid>/<code> or a bare code; null means invalid. */
    public static Parsed parse(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (isValidCode(value)) {
            return new Parsed(null, value);
        }
        try {
            URI uri = new URI(value);
            if (!SCHEME.equals(uri.getScheme())
                    || !HOST.equals(uri.getHost())
                    || uri.getPort() != -1
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null) {
                return null;
            }
            String path = uri.getPath();
            if (path == null || !path.startsWith("/")) {
                return null;
            }
            String[] parts = path.substring(1).split("/", -1);
            if (parts.length != 2 || !isValidUid(parts[0]) || !isValidCode(parts[1])) {
                return null;
            }
            return new Parsed(parts[0], parts[1]);
        } catch (URISyntaxException exception) {
            return null;
        }
    }
}
