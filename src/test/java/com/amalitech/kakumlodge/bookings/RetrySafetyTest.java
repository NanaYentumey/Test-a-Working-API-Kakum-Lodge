package com.amalitech.kakumlodge.bookings;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.ApiErrors.apiErrorNaming;
import static com.amalitech.kakumlodge.support.LodgeApi.REPLAYED;
import static com.amalitech.kakumlodge.support.LodgeApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;

import com.amalitech.kakumlodge.support.GuestBooking;
import com.amalitech.kakumlodge.support.LodgeApi;
import com.amalitech.kakumlodge.support.LodgeCalendar;
import com.amalitech.kakumlodge.support.Simultaneous;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** Proves the lodge's first promise: repeating a create request never makes a second booking. */
@Feature("Retry safety")
class RetrySafetyTest {

    private static final int COPIES = 8;

    /** One burst of requests may miss a race by luck, so it is sent several times. */
    private static final int BURSTS = 10;

    private final LodgeApi api = new LodgeApi();
    private final LodgeCalendar calendar = new LodgeCalendar();
    private final GuestBooking booking = GuestBooking.of(calendar.day(30), calendar.day(33));
    private final String key = newKey();

    private long cabinId;

    @BeforeEach
    void createCabin() {
        cabinId = api.createCabin();
    }

    @Test
    @DisplayName("R1: sending the same booking twice creates only one booking")
    void repeatedCreateWithSameKeyCreatesOnlyOneBooking() {
        // given
        Response first = api.book(cabinId, key, booking);
        first.then()
                .statusCode(201)
                .header(REPLAYED, nullValue())
                .header("Location", endsWith("/api/bookings/" + idOf(first)));

        // when
        Response retry = api.book(cabinId, key, booking);

        // then
        retry.then()
                .statusCode(201)
                .header(REPLAYED, "true")
                .header("Location", first.header("Location"));
        assertThat(bodyOf(retry)).isEqualTo(bodyOf(first));
        assertThat(api.storedBookingIds(cabinId)).containsExactly(idOf(first));
    }

    @RepeatedTest(value = BURSTS, name = "(burst {currentRepetition} of {totalRepetitions})")
    @DisplayName("R2: identical bookings arriving at the same moment create only one booking")
    void simultaneousIdenticalCreatesMakeOnlyOneBooking() {
        // when
        List<Response> responses = Simultaneous.send(COPIES, () -> api.book(cabinId, key, booking));

        // then
        assertThat(responses).extracting(Response::statusCode).containsOnly(201);
        assertThat(responses).filteredOn(response -> response.header(REPLAYED) == null).hasSize(1);
        assertThat(api.storedBookingIds(cabinId)).hasSize(1);
        assertThat(responses)
                .extracting(RetrySafetyTest::idOf)
                .containsOnly(api.storedBookingIds(cabinId).getFirst());
    }

    @Test
    @DisplayName("R3: a used key is refused for different dates")
    void usedKeyIsRefusedForDifferentDates() {
        // given
        Response first = api.book(cabinId, key, booking);
        first.then().statusCode(201);

        // when
        Response reused = api.book(cabinId, key, booking.withCheckOut(calendar.day(34)));

        // then
        reused.then().spec(apiError(422));
        assertThat(api.storedBookingIds(cabinId)).containsExactly(idOf(first));
    }

    @Test
    @DisplayName("R4: a used key is refused for another cabin")
    void usedKeyIsRefusedForAnotherCabin() {
        // given
        api.book(cabinId, key, booking).then().statusCode(201);
        long otherCabinId = api.createCabin();

        // when
        Response reused = api.book(otherCabinId, key, booking);

        // then
        reused.then().spec(apiError(422));
        assertThat(api.storedBookingIds(otherCabinId)).isEmpty();
    }

    @Test
    @DisplayName("R5: a refused attempt does not use up its key")
    void refusedAttemptDoesNotUseUpItsKey() {
        // given
        api.book(cabinId, key, booking.withGuests(3)).then().spec(apiErrorNaming(400, "guests"));

        // when
        Response corrected = api.book(cabinId, key, booking);

        // then
        corrected.then().statusCode(201).header(REPLAYED, nullValue());
        assertThat(api.storedBookingIds(cabinId)).containsExactly(idOf(corrected));
    }

    @Test
    @DisplayName("R6: retrying a create does not bring back a cancelled booking")
    void retryDoesNotBringBackACancelledBooking() {
        // given
        Response first = api.book(cabinId, key, booking);
        first.then().statusCode(201);
        api.cancel(idOf(first), "Change of plans").then().statusCode(201);

        // when
        Response retry = api.book(cabinId, key, booking);

        // then
        retry.then().statusCode(201).header(REPLAYED, "true");
        api.getBooking(idOf(first)).then().spec(apiError(404));
        assertThat(api.storedBookingIds(cabinId)).isEmpty();
    }

    private static Object bodyOf(Response response) {
        return response.jsonPath().get();
    }

    private static long idOf(Response response) {
        return response.jsonPath().getLong("id");
    }
}
