package com.amalitech.kakumlodge.bookings;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.LodgeApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Proves the lodge's second promise: a booking that overlaps an existing one is refused. Every test
 * starts with a cabin that is booked from day 30 to day 33.
 */
@Feature("Overlapping dates")
class BookingConflictTest {

    private static final int COPIES = 8;

    /** One burst of requests may miss a race by luck, so it is sent several times. */
    private static final int BURSTS = 10;

    private final LodgeApi api = new LodgeApi();
    private final LodgeCalendar calendar = new LodgeCalendar();
    private final GuestBooking existing = stay(30, 33);

    private long cabinId;
    private long existingId;

    @BeforeEach
    void bookCabin() {
        cabinId = api.createCabin();
        existingId =
                api.book(cabinId, newKey(), existing)
                        .then()
                        .statusCode(201)
                        .extract()
                        .jsonPath()
                        .getLong("id");
    }

    @Test
    @DisplayName("C1: a booking that overlaps another guest's is refused and not stored")
    void overlappingDatesAreRefusedAndNothingIsStored() {
        // given
        GuestBooking overlapping = stay(31, 34).withGuestName("Kofi Boateng");

        // when
        Response response = api.book(cabinId, newKey(), overlapping);

        // then
        response.then()
                .spec(apiError(418))
                .body(
                        "message",
                        allOf(
                                containsString(existing.checkIn().toString()),
                                containsString(existing.checkOut().toString())));
        assertThat(response.asString()).doesNotContain(existing.guestName());
        assertThat(api.storedBookingIds(cabinId)).containsExactly(existingId);
    }

    @ParameterizedTest(name = "C2: {0} (day {1} to day {2}) is refused", quoteTextArguments = false)
    @DisplayName("C2: every kind of overlap is refused")
    @CsvSource({
        "the same dates, 30, 33",
        "a stay inside the other, 31, 32",
        "a stay around the other, 29, 34",
        "a stay over the other's first night, 28, 31"
    })
    void everyKindOfOverlapIsRefused(String kind, int checkInDay, int checkOutDay) {
        // when
        Response response = api.book(cabinId, newKey(), stay(checkInDay, checkOutDay));

        // then
        response.then().spec(apiError(409));
        assertThat(api.storedBookingIds(cabinId)).containsExactly(existingId);
    }

    @ParameterizedTest(name = "{0} is accepted", quoteTextArguments = false)
    @DisplayName("C3, C4: back-to-back stays are accepted")
    @CsvSource({
        "C3: arriving the day the other guest leaves, 33, 35",
        "C4: leaving the day the other guest arrives, 28, 30"
    })
    void backToBackStaysAreAccepted(String kind, int checkInDay, int checkOutDay) {
        // when
        Response response = api.book(cabinId, newKey(), stay(checkInDay, checkOutDay));

        // then
        response.then().statusCode(201);
        assertThat(api.storedBookingIds(cabinId)).hasSize(2);
    }

    @Test
    @DisplayName("C5: the same dates in another cabin are accepted")
    void sameDatesInAnotherCabinAreAccepted() {
        // given
        long otherCabinId = api.createCabin();

        // when
        Response response = api.book(otherCabinId, newKey(), existing);

        // then
        response.then().statusCode(201);
        assertThat(api.storedBookingIds(otherCabinId)).hasSize(1);
    }

    @RepeatedTest(value = BURSTS, name = "burst {currentRepetition} of {totalRepetitions}")
    @DisplayName("C6: guests competing for the same nights at the same moment get one booking")
    void onlyOneOfSeveralCompetingGuestsGetsTheNights() {
        // given
        GuestBooking contested = stay(40, 43);

        // when
        List<Response> responses =
                Simultaneous.send(COPIES, () -> api.book(cabinId, newKey(), contested));

        // then
        assertThat(responses).filteredOn(response -> response.statusCode() == 201).hasSize(1);
        assertThat(responses)
                .filteredOn(response -> response.statusCode() == 409)
                .hasSize(COPIES - 1);
        assertThat(api.storedBookingIds(cabinId)).hasSize(2);
    }

    private GuestBooking stay(int checkInDay, int checkOutDay) {
        return GuestBooking.of(calendar.day(checkInDay), calendar.day(checkOutDay));
    }
}
