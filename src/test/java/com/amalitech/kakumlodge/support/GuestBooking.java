package com.amalitech.kakumlodge.support;

import java.time.LocalDate;
import java.util.Map;

/** A guest's booking request that is valid for the cabins {@link LodgeApi} creates. */
public record GuestBooking(
        LocalDate checkIn, LocalDate checkOut, int guests, String guestName, String phone) {

    /** Returns a valid booking for these dates. */
    public static GuestBooking of(LocalDate checkIn, LocalDate checkOut) {
        return new GuestBooking(checkIn, checkOut, 2, "Ama Mensah", "0241234567");
    }

    /** Returns this booking with another check-out date. */
    public GuestBooking withCheckOut(LocalDate newCheckOut) {
        return new GuestBooking(checkIn, newCheckOut, guests, guestName, phone);
    }

    /** Returns this booking for another number of guests. */
    public GuestBooking withGuests(int newGuests) {
        return new GuestBooking(checkIn, checkOut, newGuests, guestName, phone);
    }

    /** Returns this booking for another guest. */
    public GuestBooking withGuestName(String newGuestName) {
        return new GuestBooking(checkIn, checkOut, guests, newGuestName, phone);
    }

    /** Returns the JSON body the API expects. */
    public Map<String, Object> toBody() {
        return Map.of(
                "checkIn", checkIn.toString(),
                "checkOut", checkOut.toString(),
                "guests", guests,
                "guestName", guestName,
                "phone", phone);
    }
}
