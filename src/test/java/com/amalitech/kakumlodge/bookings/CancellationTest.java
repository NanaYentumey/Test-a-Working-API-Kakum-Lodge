package com.amalitech.kakumlodge.bookings;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.ApiErrors.apiErrorNaming;
import static com.amalitech.kakumlodge.support.LodgeApi.UNKNOWN_ID;
import static com.amalitech.kakumlodge.support.LodgeApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

import com.amalitech.kakumlodge.support.GuestBooking;
import com.amalitech.kakumlodge.support.LodgeApi;
import com.amalitech.kakumlodge.support.LodgeCalendar;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks that guests can cancel safely. Every test starts with one guest booking. */
@Feature("Cancellation")
class CancellationTest {

    private static final String CANCELLATION = "/api/bookings/{bookingId}/cancellation";
    private static final String REASON = "Change of plans";

    private final LodgeApi api = new LodgeApi();
    private final LodgeCalendar calendar = new LodgeCalendar();
    private final GuestBooking booking = GuestBooking.of(calendar.day(30), calendar.day(33));

    private long cabinId;
    private long bookingId;

    @BeforeEach
    void bookCabin() {
        cabinId = api.createCabin();
        bookingId = idOf(api.book(cabinId, newKey(), booking));
    }

    @Test
    @DisplayName("X1: a cancelled booking leaves the active bookings")
    void cancelledBookingLeavesTheActiveBookings() {
        // when
        Response response = api.cancel(bookingId, REASON);

        // then
        response.then()
                .statusCode(201)
                .header("Location", endsWith("/api/bookings/" + bookingId + "/cancellation"))
                .body("bookingId", equalTo((int) bookingId))
                .body("reason", equalTo(REASON))
                .body("cancelledAt", not(blankOrNullString()));
        api.getBooking(bookingId).then().spec(apiError(404));
    }

    @Test
    @DisplayName("X2: repeating a cancellation changes nothing")
    void repeatedCancellationChangesNothing() {
        // given
        Response first = api.cancel(bookingId, REASON);

        // when
        Response repeat = api.cancel(bookingId, REASON);

        // then
        repeat.then().statusCode(200);
        assertThat(bodyOf(repeat)).isEqualTo(bodyOf(first));
    }

    @Test
    @DisplayName("X3: cancelling again for another reason is refused")
    void cancellingForAnotherReasonIsRefused() {
        // given
        api.cancel(bookingId, REASON).then().statusCode(201);

        // when
        Response response = api.cancel(bookingId, "Found a cheaper place");

        // then
        response.then().spec(apiError(409));
        readCancellation(bookingId).then().body("reason", equalTo(REASON));
    }

    @Test
    @DisplayName("X4: a stay that has started cannot be cancelled")
    void startedStayCannotBeCancelled() {
        // given
        GuestBooking started = GuestBooking.of(calendar.day(-1), calendar.day(2));
        long startedId = idOf(api.createAtFrontDesk(cabinId, started));

        // when
        Response response = api.cancel(startedId, REASON);

        // then
        response.then().spec(apiError(409));
        api.getBooking(startedId).then().statusCode(200);
    }

    @ParameterizedTest(name = "X5: a reason of {0} spaces is refused")
    @ValueSource(ints = {0, 1})
    @DisplayName("X5: a blank reason is refused")
    void blankReasonIsRefused(int spaces) {
        // when
        Response response = api.cancel(bookingId, " ".repeat(spaces));

        // then
        assertRefusedNaming("reason", response);
    }

    @Test
    @DisplayName("X5: a missing reason is refused")
    void missingReasonIsRefused() {
        // when
        Response response = api.request().body(Map.of()).put(CANCELLATION, bookingId);

        // then
        assertRefusedNaming("reason", response);
    }

    @Test
    @DisplayName("X5: a reason of 501 characters is refused")
    void overLongReasonIsRefused() {
        // when
        Response response = api.cancel(bookingId, "r".repeat(501));

        // then
        assertRefusedNaming("reason", response);
    }

    @Test
    @DisplayName("X5: malformed JSON is refused")
    void malformedJsonIsRefused() {
        // when
        Response response = api.request().body("{\"reason\":").put(CANCELLATION, bookingId);

        // then
        assertRefusedNaming("body", response);
    }

    @Test
    @DisplayName("X6: cancelling an unknown booking gives 404")
    void cancellingAnUnknownBookingGives404() {
        // when
        Response response = api.cancel(UNKNOWN_ID, REASON);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("X7: a cancellation can be read back")
    void cancellationCanBeReadBack() {
        // given
        Response cancelled = api.cancel(bookingId, REASON);

        // when
        Response read = readCancellation(bookingId);

        // then
        read.then()
                .statusCode(200)
                .body("bookingId", equalTo((int) bookingId))
                .body("reason", equalTo(REASON));
        assertThat(bodyOf(read)).isEqualTo(bodyOf(cancelled));
    }

    @Test
    @DisplayName("X8: an active booking has no cancellation")
    void activeBookingHasNoCancellation() {
        // when
        Response response = readCancellation(bookingId);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("X9: cancelling a booking id that is not a number is refused")
    void cancellingANonNumericIdIsRefused() {
        // when
        Response response = api.request().body(Map.of("reason", REASON)).put(CANCELLATION, "abc");

        // then
        response.then().spec(apiErrorNaming(400, "bookingId"));
    }

    @Test
    @DisplayName("X9: reading the cancellation of a non-numeric id is refused")
    void readingANonNumericIdIsRefused() {
        // when
        Response response = api.request().get(CANCELLATION, "abc");

        // then
        response.then().spec(apiErrorNaming(400, "bookingId"));
    }

    @Test
    @DisplayName("X10: another guest can book the nights of a cancelled booking")
    void cancellationFreesTheNights() {
        // given
        api.cancel(bookingId, REASON).then().statusCode(201);

        // when
        Response response = api.book(cabinId, newKey(), booking.withGuestName("Kofi Boateng"));

        // then
        response.then().statusCode(201);
    }

    private void assertRefusedNaming(String field, Response response) {
        response.then().spec(apiErrorNaming(400, field));
        api.getBooking(bookingId).then().statusCode(200);
    }

    private Response readCancellation(long id) {
        return api.request().get(CANCELLATION, id);
    }

    private static Object bodyOf(Response response) {
        return response.jsonPath().get();
    }

    private static long idOf(Response response) {
        return response.jsonPath().getLong("id");
    }
}
