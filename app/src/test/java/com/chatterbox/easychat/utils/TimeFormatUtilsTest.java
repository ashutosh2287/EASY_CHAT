package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;

/** Pure JVM tests: no Android or Firebase runtime required. */
public class TimeFormatUtilsTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final Locale US = Locale.US;

    @Test
    public void formatDuration_formatsVoiceLengths() {
        assertEquals("0:00", TimeFormatUtils.formatDuration(0));
        assertEquals("0:07", TimeFormatUtils.formatDuration(7_000));
        assertEquals("1:05", TimeFormatUtils.formatDuration(65_000));
        assertEquals("12:09", TimeFormatUtils.formatDuration(729_000));
        assertEquals("1:00:05", TimeFormatUtils.formatDuration(3_605_000));
        assertEquals("0:00", TimeFormatUtils.formatDuration(-1));
    }

    @Test
    public void formatTime_usesTwelveHourClockWithLowercaseMeridiem() {
        assertEquals("11:27 pm", TimeFormatUtils.formatTime(at(2026, 11, 27, 23, 27), UTC, US));
        assertEquals("9:06 am", TimeFormatUtils.formatTime(at(2026, 11, 27, 9, 6), UTC, US));
        assertEquals("12:00 am", TimeFormatUtils.formatTime(at(2026, 11, 27, 0, 0), UTC, US));
        assertEquals("12:00 pm", TimeFormatUtils.formatTime(at(2026, 11, 27, 12, 0), UTC, US));
        assertEquals("12:05 am", TimeFormatUtils.formatTime(at(2026, 11, 27, 0, 5), UTC, US));
    }

    @Test
    public void formatTime_nullDate_returnsEmpty() {
        assertEquals("", TimeFormatUtils.formatTime((Date) null, UTC, US));
    }

    @Test
    public void formatChatDay_todayAndYesterdayUseCalendarDays() {
        Date now = at(2026, 11, 27, 12, 0);

        assertEquals("Today", TimeFormatUtils.formatChatDay(at(2026, 11, 27, 0, 5), now, UTC, US));
        assertEquals("Today", TimeFormatUtils.formatChatDay(at(2026, 11, 27, 23, 55), now, UTC, US));
        assertEquals("Yesterday", TimeFormatUtils.formatChatDay(at(2026, 11, 26, 23, 55), now, UTC, US));
    }

    @Test
    public void formatChatDay_nearMidnightComparesDaysNotElapsedHours() {
        assertEquals("Yesterday", TimeFormatUtils.formatChatDay(
                at(2026, 11, 26, 23, 55), at(2026, 11, 27, 0, 5), UTC, US));
        assertEquals("Today", TimeFormatUtils.formatChatDay(
                at(2026, 11, 27, 0, 5), at(2026, 11, 27, 23, 55), UTC, US));
    }

    @Test
    public void formatChatDay_threeDaysAgoUsesWeekdayAndEightDaysAgoUsesShortDate() {
        Date now = at(2026, 11, 27, 12, 0);

        assertEquals("Tuesday", TimeFormatUtils.formatChatDay(at(2026, 11, 24, 10, 0), now, UTC, US));
        assertEquals("19 November 2026",
                TimeFormatUtils.formatChatDay(at(2026, 11, 19, 10, 0), now, UTC, US));
    }

    @Test
    public void formatChatDay_differentYearWithinWeekUsesWeekdayThenOlderUsesShortDate() {
        Date now = at(2026, 1, 2, 10, 0);

        assertEquals("Tuesday", TimeFormatUtils.formatChatDay(at(2025, 12, 30, 10, 0), now, UTC, US));
        assertEquals("20 December 2025",
                TimeFormatUtils.formatChatDay(at(2025, 12, 20, 10, 0), now, UTC, US));
    }

    @Test
    public void formatRecentTime_todayShowsTimeAndYesterdayShowsLabel() {
        Date now = at(2026, 11, 27, 12, 0);

        assertEquals("9:06 am", TimeFormatUtils.formatRecentTime(at(2026, 11, 27, 9, 6), now, UTC, US));
        assertEquals("Yesterday",
                TimeFormatUtils.formatRecentTime(at(2026, 11, 26, 23, 55), now, UTC, US));
    }

    @Test
    public void formatRecentTime_weekAndOlderUseExpectedLabels() {
        Date now = at(2026, 11, 27, 12, 0);

        assertEquals("Tuesday", TimeFormatUtils.formatRecentTime(at(2026, 11, 24, 10, 0), now, UTC, US));
        assertEquals("19/11/26", TimeFormatUtils.formatRecentTime(at(2026, 11, 19, 10, 0), now, UTC, US));
        assertEquals("20/12/25", TimeFormatUtils.formatRecentTime(
                at(2025, 12, 20, 10, 0), at(2026, 1, 2, 10, 0), UTC, US));
    }

    @Test
    public void formatRecentTime_nearMidnightUsesCalendarDay() {
        assertEquals("Yesterday", TimeFormatUtils.formatRecentTime(
                at(2026, 11, 26, 23, 55), at(2026, 11, 27, 0, 5), UTC, US));
    }

    private static Date at(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance(UTC, US);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTime();
    }
}
