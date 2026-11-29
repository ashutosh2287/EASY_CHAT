package com.chatterbox.easychat.utils;

/** Deterministic Storage path for a group photo. */
public final class GroupPhotoPaths {

    private static final String FOLDER = "groupPics";
    private static final String FILE_NAME = "photo.jpg";

    private GroupPhotoPaths() {
    }

    public static String path(String groupId) {
        return FOLDER + "/" + groupId + "/" + FILE_NAME;
    }

    public static boolean isPath(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String prefix = FOLDER + "/";
        String suffix = "/" + FILE_NAME;
        return value.startsWith(prefix) && value.endsWith(suffix)
                && value.length() > prefix.length() + suffix.length();
    }

    public static boolean isDirectUrl(String value) {
        return value != null
                && (value.startsWith("http://") || value.startsWith("https://"));
    }
}
