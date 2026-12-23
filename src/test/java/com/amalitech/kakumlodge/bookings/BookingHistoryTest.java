package com.amalitech.kakumlodge.bookings;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.ApiErrors.apiErrorNaming;
import static com.amalitech.kakumlodge.support.LodgeApi.UNKNOWN_ID;
import static com.amalitech.kakumlodge.support.LodgeApi.newKey;
import static com.amalitech.kakumlodge.support.Responses.idOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

import com.amalitech.kakumlodge.support.GuestBooking;
import com.amalitech.kakumlodge.support.LodgeApi;
import com.amalitech.kakumlodge.support.LodgeCalendar;
import io.qameta.allure.Feature;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Checks that a disputed stay can always be reconstructed from its history. */
@Feature("Booking history")
class BookingHistoryTest {

    private final LodgeApi api = new LodgeApi();
    private final LodgeCalendar calendar = new LodgeCalendar();
    private final GuestBooking booking = calendar.stay(30, 33);

    private long cabinId;

    @BeforeEach
    void createCabin() {
        cabinId = api.createCabin();
    }

    @Test
    @DisplayName("H1: a guest booking is recorded with its details, price and key")
    void guestBookingIsRecorded() {
        // given
        String key = newKey();
        Response created = api.book(cabinId, key, booking);

        // when
        Response history = api.history(idOf(created));

        // then
        history.then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("type", contains("CREATED"))
                .body("[0].occurredAt", not(blankOrNullString()))
                .body("[0].idempotencyKey", equalTo(key));

        assertThat(history.jsonPath().<String, Object>getMap("[0].booking"))
                .containsAllEntriesOf(booking.toBody())
                .containsEntry("id", (int) idOf(created))
                .containsEntry("cabinId", (int) cabinId);
        assertThat(history.jsonPath().getMap("[0].price"))
                .isEqualTo(created.jsonPath().getMap("price"));
    }

    @Test
    @DisplayName("H2: front desk changes are kept in order after the booking is deleted")
    void frontDeskChangesAreKeptInOrder() {
        // given
        long bookingId = idOf(api.createAtFrontDesk(cabinId, booking));
        api.changeAtFrontDesk(bookingId, cabinId, booking.withGuestName("Efua Sarpong"))
                .then()
                .statusCode(200);
        api.deleteAtFrontDesk(bookingId).then().statusCode(204);

        // when
        Response history = api.history(bookingId);

        // then
        history.then()
                .statusCode(200)
                .body("type", contains("CREATED", "CHANGED", "DELETED"))
                .body(
                        "booking.guestName",
                        contains(booking.guestName(), "Efua Sarpong", "Efua Sarpong"));
    }

    @Test
    @DisplayName("H3: a cancellation is recorded with its reason")
    void cancellationIsRecordedWithItsReason() {
        // given
        long bookingId = idOf(api.book(cabinId, newKey(), booking));
        api.cancel(bookingId, "Change of plans").then().statusCode(201);

        // when
        Response history = api.history(bookingId);

        // then
        history.then()
                .statusCode(200)
                .body("type", contains("CREATED", "CANCELLED"))
                .body("[1].reason", equalTo("Change of plans"));
    }

    @Test
    @DisplayName("H4: an unknown booking has no history")
    void unknownBookingHasNoHistory() {
        // when
        Response response = api.history(UNKNOWN_ID);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("H5: a booking id that is not a number is refused")
    void nonNumericIdIsRefused() {
        // when
        Response response = api.request().get("/api/bookings/abc/history");

        // then
        response.then().spec(apiErrorNaming(400, "bookingId"));
    }
}
