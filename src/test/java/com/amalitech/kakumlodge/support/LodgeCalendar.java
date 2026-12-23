package com.amalitech.kakumlodge.support;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Counts days from today at the lodge, so tests never depend on fixed dates. "Today" is read once,
 * so a test that runs across midnight still uses consistent dates.
 */
public final class LodgeCalendar {

    private static final ZoneId LODGE_ZONE = ZoneId.of("Africa/Accra");

    private final LocalDate today = LocalDate.now(LODGE_ZONE);

    /** Returns the date this many days after today; a negative number gives a past date. */
    public LocalDate day(int daysFromToday) {
        return today.plusDays(daysFromToday);
    }

    /** Returns a valid booking from one day to another, both counted from today. */
    public GuestBooking stay(int checkInDay, int checkOutDay) {
        return GuestBooking.of(day(checkInDay), day(checkOutDay));
    }
}
