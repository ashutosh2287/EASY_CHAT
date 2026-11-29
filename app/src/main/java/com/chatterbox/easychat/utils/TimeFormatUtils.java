package com.chatterbox.easychat.utils;

import com.google.firebase.Timestamp;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Shared, device-locale-aware time and day labels for message bubbles, chats and statuses.
 *
 * <p>All comparisons use calendar days in the device time zone, not elapsed 24-hour spans,
 * so "Yesterday" near midnight behaves the way users expect.</p>
 */
public final class TimeFormatUtils {

    private static final int RECENT_WEEK_DAYS = 6;

    private TimeFormatUtils() {
    }

    /** Voice/audio length as m:ss (or h:mm:ss). Negative values render as 0:00. */
    public static String formatDuration(long durationMs) {
        long totalSeconds = Math.max(0, durationMs) / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        String secondsPart = String.format(Locale.getDefault(), "%02d", seconds);
        return hours > 0
                ? String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
                : minutes + ":" + secondsPart;
    }

    /** 12-hour clock with a lowercase am/pm marker, e.g. "11:27 pm". */
    public static String formatTime(Timestamp timestamp) {
        if (timestamp == null) {
            return "";
        }
        try {
            return formatTime(timestamp.toDate(), TimeZone.getDefault(), Locale.getDefault());
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static String formatTime(Date date) {
        return formatTime(date, TimeZone.getDefault(), Locale.getDefault());
    }

    public static String formatTime(Date date, TimeZone timeZone, Locale locale) {
        if (date == null) {
            return "";
        }
        try {
            SimpleDateFormat formatter = new SimpleDateFormat("h:mm a", locale);
            formatter.setTimeZone(timeZone);
            return lowercaseAmPm(formatter.format(date), locale);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** Date chip above the first message of a calendar day: Today/Yesterday/weekday/short date. */
    public static String formatChatDay(Timestamp timestamp) {
        if (timestamp == null) {
            return "";
        }
        try {
            return formatChatDay(timestamp.toDate(), new Date(),
                    TimeZone.getDefault(), Locale.getDefault());
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static String formatChatDay(Date date, Date now, TimeZone timeZone, Locale locale) {
        if (date == null || now == null) {
            return "";
        }
        int daysAgo = calendarDaysBetween(date, now, timeZone, locale);
        if (daysAgo == 0) {
            return "Today";
        }
        if (daysAgo == 1) {
            return "Yesterday";
        }
        if (daysAgo > 1 && daysAgo <= RECENT_WEEK_DAYS) {
            return formatPattern(date, "EEEE", timeZone, locale);
        }
        return formatPattern(date, "d MMMM yyyy", timeZone, locale);
    }

    /** Right-side label in the recent chats list. */
    public static String formatRecentTime(Timestamp timestamp) {
        if (timestamp == null) {
            return "";
        }
        try {
            return formatRecentTime(timestamp.toDate(), new Date(),
                    TimeZone.getDefault(), Locale.getDefault());
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static String formatRecentTime(Date date, Date now, TimeZone timeZone, Locale locale) {
        if (date == null || now == null) {
            return "";
        }
        int daysAgo = calendarDaysBetween(date, now, timeZone, locale);
        if (daysAgo == 0) {
            return formatTime(date, timeZone, locale);
        }
        if (daysAgo == 1) {
            return "Yesterday";
        }
        if (daysAgo > 1 && daysAgo <= RECENT_WEEK_DAYS) {
            return formatPattern(date, "EEEE", timeZone, locale);
        }
        return formatPattern(date, "d/MM/yy", timeZone, locale);
    }

    /**
     * Stable key for a calendar day. Used by the chat adapter to insert one date chip per day.
     */
    public static long calendarDayKey(Date date, TimeZone timeZone, Locale locale) {
        if (date == null) {
            return Long.MIN_VALUE;
        }
        Calendar calendar = Calendar.getInstance(timeZone, locale);
        calendar.setTime(date);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private static int calendarDaysBetween(Date older, Date newer, TimeZone timeZone, Locale locale) {
        Calendar cursor = Calendar.getInstance(timeZone, locale);
        cursor.setTimeInMillis(calendarDayKey(older, timeZone, locale));
        Calendar target = Calendar.getInstance(timeZone, locale);
        target.setTimeInMillis(calendarDayKey(newer, timeZone, locale));

        int days = 0;
        while (cursor.before(target)) {
            cursor.add(Calendar.DATE, 1);
            days++;
        }
        // Future dates fall through as "older" and get a full date label.
        return days;
    }

    private static String formatPattern(Date date, String pattern, TimeZone timeZone, Locale locale) {
        try {
            SimpleDateFormat formatter = new SimpleDateFormat(pattern, locale);
            formatter.setTimeZone(timeZone);
            return formatter.format(date);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static String lowercaseAmPm(String value, Locale locale) {
        String[] markers = new DateFormatSymbols(locale).getAmPmStrings();
        String result = value;
        for (String marker : markers) {
            if (marker != null && !marker.isEmpty()) {
                result = result.replace(marker, marker.toLowerCase(locale));
            }
        }
        return result;
    }
}
