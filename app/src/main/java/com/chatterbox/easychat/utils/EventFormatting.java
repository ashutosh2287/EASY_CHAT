package com.chatterbox.easychat.utils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Pure event formatting and RSVP counting; no Android or Firestore types. */
public final class EventFormatting {

    private EventFormatting() {
    }

    /** Indexes 0=going, 1=maybe, 2=no. Unknown or empty values are ignored. */
    public static int[] rsvpCounts(Map<String, String> rsvp) {
        int[] counts = new int[3];
        if (rsvp == null) {
            return counts;
        }
        for (String status : rsvp.values()) {
            if ("going".equals(status)) {
                counts[0]++;
            } else if ("maybe".equals(status)) {
                counts[1]++;
            } else if ("no".equals(status)) {
                counts[2]++;
            }
        }
        return counts;
    }

    /** One line for same-day events; a full range when the end lands on another day. */
    public static String formatWhen(Date start, Date end, TimeZone zone, Locale locale) {
        if (start == null) {
            return "";
        }
        String startDay = day(start, zone, locale);
        String startTime = clock(start, zone, locale);
        if (end == null) {
            return startDay + " · " + startTime;
        }
        if (dayKey(start, zone, locale).equals(dayKey(end, zone, locale))) {
            return startDay + " · " + startTime + "–" + clock(end, zone, locale);
        }
        return startDay + " · " + startTime + " → " + day(end, zone, locale)
                + " · " + clock(end, zone, locale);
    }

    private static String day(Date date, TimeZone zone, Locale locale) {
        return formatter("EEE, d MMM", zone, locale).format(date);
    }

    private static String clock(Date date, TimeZone zone, Locale locale) {
        return formatter("HH:mm", zone, locale).format(date);
    }

    private static String dayKey(Date date, TimeZone zone, Locale locale) {
        return formatter("yyyyMMdd", zone, locale).format(date);
    }

    private static SimpleDateFormat formatter(String pattern, TimeZone zone, Locale locale) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
        format.setTimeZone(zone);
        return format;
    }
}
