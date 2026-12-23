package com.amalitech.kakumlodge.bookings;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.ApiErrors.apiErrorNaming;
import static com.amalitech.kakumlodge.support.LodgeApi.IDEMPOTENCY_KEY;
import static com.amalitech.kakumlodge.support.LodgeApi.NIGHTLY_RATE;
import static com.amalitech.kakumlodge.support.LodgeApi.REPLAYED;
import static com.amalitech.kakumlodge.support.LodgeApi.UNKNOWN_ID;
import static com.amalitech.kakumlodge.support.LodgeApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import com.amalitech.kakumlodge.support.BookingBody;
import com.amalitech.kakumlodge.support.GuestBooking;
import com.amalitech.kakumlodge.support.LodgeApi;
import com.amalitech.kakumlodge.support.LodgeCalendar;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks what a guest gets back when booking a cabin, and which requests are refused. */
@Feature("Guest booking")
class GuestBookingTest {

    private static final String BOOKINGS_OF_CABIN = "/api/cabins/{cabinId}/bookings";

    private final LodgeApi api = new LodgeApi();
    private final LodgeCalendar calendar = new LodgeCalendar();
    private final GuestBooking booking = stay(30, 33);

    private long cabinId;

    @BeforeEach
    void createCabin() {
        cabinId = api.createCabin();
    }

    @Test
    @DisplayName("G1: a valid booking is confirmed with every detail")
    void validBookingIsConfirmedWithEveryDetail() {
        // when
        Response response = api.book(cabinId, newKey(), booking);

        // then
        response.then()
                .statusCode(201)
                .header(REPLAYED, nullValue())
                .spec(BookingBody.matching(cabinId, booking))
                .body("nights", equalTo(3))
                .body("bookedAt", not(blankOrNullString()));
        assertThat(api.storedBookingIds(cabinId)).containsExactly(idOf(response));
    }

    @Test
    @DisplayName("G2: the Location header leads to the new booking")
    void locationLeadsToTheNewBooking() {
        // given
        Response created = api.book(cabinId, newKey(), booking);
        created.then().header("Location", endsWith("/api/bookings/" + idOf(created)));

        // when
        Response found = api.request().get(created.header("Location"));

        // then
        found.then()
                .statusCode(200)
                .body("id", equalTo((int) idOf(created)))
                .spec(BookingBody.matching(cabinId, booking));
    }

    @Test
    @DisplayName("G3: the price lists every night, and the total is their sum")
    void priceListsEveryNightAndTheirSum() {
        // when
        Response response = api.book(cabinId, newKey(), booking);

        // then
        response.then().statusCode(201);
        List<String> nights = response.jsonPath().getList("price.nightlyCharges.date");
        List<BigDecimal> rates =
                response.jsonPath().getList("price.nightlyCharges.rate", BigDecimal.class);
        BigDecimal sum = rates.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(nights)
                .containsExactly(
                        calendar.day(30).toString(),
                        calendar.day(31).toString(),
                        calendar.day(32).toString());
        assertThat(totalOf(response)).isEqualByComparingTo(sum);
    }

    @Test
    @DisplayName("G4: every night costs the cabin's flat rate (will change with seasonal pricing)")
    void everyNightCostsTheFlatRate() {
        // when
        Response response = api.book(cabinId, newKey(), booking);

        // then
        assertThat(response.jsonPath().getList("price.nightlyCharges.rate", BigDecimal.class))
                .hasSize(3)
                .allSatisfy(rate -> assertThat(rate).isEqualByComparingTo(NIGHTLY_RATE));
        assertThat(totalOf(response)).isEqualByComparingTo("361.50");
    }

    @Test
    @DisplayName("G5: a booking without an idempotency key is refused")
    void bookingWithoutAKeyIsRefused() {
        // when
        Response response = api.request().body(booking.toBody()).post(BOOKINGS_OF_CABIN, cabinId);

        // then
        assertRefusedNaming(IDEMPOTENCY_KEY, response);
    }

    @ParameterizedTest(name = "G5: a key of {1} characters made of \"{0}\" is refused")
    @CsvSource({"' ', 3", "k, 256"})
    @DisplayName("G5: a blank or over-long idempotency key is refused")
    void unusableKeyIsRefused(String character, int length) {
        // when
        Response response = api.book(cabinId, character.repeat(length), booking);

        // then
        assertRefusedNaming(IDEMPOTENCY_KEY, response);
    }

    @ParameterizedTest(name = "G6: a missing {0} is refused", quoteTextArguments = false)
    @ValueSource(strings = {"checkIn", "checkOut", "guestName", "phone"})
    @DisplayName("G6: a missing field is refused")
    void missingFieldIsRefused(String field) {
        // given
        Map<String, Object> body = new HashMap<>(booking.toBody());
        body.remove(field);

        // when
        Response response = send(body);

        // then
        assertRefusedNaming(field, response);
    }

    @ParameterizedTest(name = "G6: a blank {0} is refused", quoteTextArguments = false)
    @ValueSource(strings = {"guestName", "phone"})
    @DisplayName("G6: a blank field is refused")
    void blankFieldIsRefused(String field) {
        // when
        Response response = send(bodyWith(field, " "));

        // then
        assertRefusedNaming(field, response);
    }

    @ParameterizedTest(name = "G6: a {0} of {1} characters is refused", quoteTextArguments = false)
    @CsvSource({"guestName, 101", "phone, 31"})
    @DisplayName("G6: an over-long field is refused")
    void overLongFieldIsRefused(String field, int length) {
        // when
        Response response = send(bodyWith(field, "1".repeat(length)));

        // then
        assertRefusedNaming(field, response);
    }

    @ParameterizedTest(name = "{0}: {1} guests in a cabin for 2", quoteTextArguments = false)
    @CsvSource({"G6, 0", "G11, 3"})
    @DisplayName("G6, G11: too few or too many guests are refused")
    void wrongNumberOfGuestsIsRefused(String caseId, int guests) {
        // when
        Response response = api.book(cabinId, newKey(), booking.withGuests(guests));

        // then
        assertRefusedNaming("guests", response);
    }

    @ParameterizedTest(name = "{0}: {1}, day {2} to day {3}", quoteTextArguments = false)
    @CsvSource({
        "G7, check-out on the check-in day, 30, 30, checkOut",
        "G7, check-out before check-in, 30, 29, checkOut",
        "G8, check-in yesterday, -1, 2, checkIn",
        "G10, a stay of 31 nights, 30, 61, checkOut"
    })
    @DisplayName("G7, G8, G10: dates that cannot be booked are refused")
    void unbookableDatesAreRefused(
            String caseId, String reason, int checkInDay, int checkOutDay, String field) {
        // when
        Response response = api.book(cabinId, newKey(), stay(checkInDay, checkOutDay));

        // then
        assertRefusedNaming(field, response);
    }

    @Test
    @DisplayName("G9: the longest stay allowed, 30 nights, is accepted")
    void longestStayIsAccepted() {
        // when
        Response response = api.book(cabinId, newKey(), stay(30, 60));

        // then
        response.then().statusCode(201).body("nights", equalTo(30));
    }

    @Test
    @DisplayName("G12: a date that does not exist is refused")
    void impossibleDateIsRefused() {
        // when
        Response response = send(bodyWith("checkIn", "2027-02-30"));

        // then
        assertRefusedNaming("checkIn", response);
    }

    @Test
    @DisplayName("G13: malformed JSON is refused")
    void malformedJsonIsRefused() {
        // when
        Response response =
                api.request()
                        .header(IDEMPOTENCY_KEY, newKey())
                        .body("{\"checkIn\":")
                        .post(BOOKINGS_OF_CABIN, cabinId);

        // then
        assertRefusedNaming("body", response);
    }

    @Test
    @DisplayName("G14: booking an unknown cabin is refused")
    void unknownCabinIsRefused() {
        // when
        Response response = api.book(UNKNOWN_ID, newKey(), booking);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("G15: a cabin id that is not a number is refused")
    void nonNumericCabinIdIsRefused() {
        // when
        Response response =
                api.request()
                        .header(IDEMPOTENCY_KEY, newKey())
                        .body(booking.toBody())
                        .post(BOOKINGS_OF_CABIN, "abc");

        // then
        response.then().spec(apiErrorNaming(400, "cabinId"));
    }

    private void assertRefusedNaming(String field, Response response) {
        response.then().spec(apiErrorNaming(400, field));
        assertThat(api.storedBookingIds(cabinId)).isEmpty();
    }

    private Response send(Map<String, Object> body) {
        return api.request()
                .header(IDEMPOTENCY_KEY, newKey())
                .body(body)
                .post(BOOKINGS_OF_CABIN, cabinId);
    }

    private Map<String, Object> bodyWith(String field, Object value) {
        Map<String, Object> body = new HashMap<>(booking.toBody());
        body.put(field, value);
        return body;
    }

    private GuestBooking stay(int checkInDay, int checkOutDay) {
        return GuestBooking.of(calendar.day(checkInDay), calendar.day(checkOutDay));
    }

    private static BigDecimal totalOf(Response response) {
        return response.jsonPath().getObject("price.total", BigDecimal.class);
    }

    private static long idOf(Response response) {
        return response.jsonPath().getLong("id");
    }
}
