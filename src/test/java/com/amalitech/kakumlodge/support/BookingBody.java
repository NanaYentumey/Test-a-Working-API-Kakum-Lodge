package com.amalitech.kakumlodge.support;

import static org.hamcrest.Matchers.equalTo;

import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.ResponseSpecification;

/** The booking body the API promises, as a response specification. */
public final class BookingBody {

    private BookingBody() {}

    /** Returns a specification that every field of a returned booking matches what was asked. */
    public static ResponseSpecification matching(long cabinId, GuestBooking booking) {
        return new ResponseSpecBuilder()
                .expectContentType(ContentType.JSON)
                .expectBody("cabinId", equalTo((int) cabinId))
                .expectBody("checkIn", equalTo(booking.checkIn().toString()))
                .expectBody("checkOut", equalTo(booking.checkOut().toString()))
                .expectBody("guests", equalTo(booking.guests()))
                .expectBody("guestName", equalTo(booking.guestName()))
                .expectBody("phone", equalTo(booking.phone()))
                .build();
    }
}
