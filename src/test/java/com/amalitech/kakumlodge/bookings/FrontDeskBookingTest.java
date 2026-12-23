package com.amalitech.kakumlodge.bookings;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.ApiErrors.apiErrorNaming;
import static com.amalitech.kakumlodge.support.ApiErrors.defaultError;
import static com.amalitech.kakumlodge.support.LodgeApi.UNKNOWN_ID;
import static com.amalitech.kakumlodge.support.LodgeApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;

import com.amalitech.kakumlodge.support.BookingBody;
import com.amalitech.kakumlodge.support.GuestBooking;
import com.amalitech.kakumlodge.support.LodgeApi;
import com.amalitech.kakumlodge.support.LodgeCalendar;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Checks the booking endpoints the front desk uses. Every test starts with one booking. */
@Feature("Front desk bookings")
class FrontDeskBookingTest {

    private final LodgeApi api = new LodgeApi();
    private final LodgeCalendar calendar = new LodgeCalendar();
    private final GuestBooking booking = stay(30, 33);

    private long cabinId;
    private Response created;
    private long bookingId;

    @BeforeEach
    void createBooking() {
        cabinId = api.createCabin();
        created = api.createAtFrontDesk(cabinId, booking);
        bookingId = idOf(created);
    }

    @Test
    @DisplayName("B1: the list of all bookings includes a new one")
    void listIncludesANewBooking() {
        // when
        Response response = api.request().get("/api/bookings");

        // then
        response.then().statusCode(200).body("id", hasItem((int) bookingId));
    }

    @Test
    @DisplayName("B2: the list for one cabin has only that cabin's bookings")
    void listForACabinHasOnlyItsBookings() {
        // given
        api.createAtFrontDesk(api.createCabin(), booking).then().statusCode(201);

        // when
        Response response = api.request().queryParam("cabinId", cabinId).get("/api/bookings");

        // then
        response.then()
                .statusCode(200)
                .body("size()", equalTo(1))
                .body("cabinId", everyItem(equalTo((int) cabinId)));
    }

    @Test
    @DisplayName("B3: a booking can be fetched with every detail")
    void bookingIsFetchedWithEveryDetail() {
        // when
        Response response = api.getBooking(bookingId);

        // then
        response.then()
                .statusCode(200)
                .body("id", equalTo((int) bookingId))
                .spec(BookingBody.matching(cabinId, booking));
    }

    @Test
    @DisplayName("B4: fetching an unknown booking gives 404")
    void fetchingAnUnknownBookingGives404() {
        // when
        Response response = api.getBooking(UNKNOWN_ID);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("B5: fetching a booking by an id that is not a number is refused")
    void fetchingByANonNumericIdIsRefused() {
        // when
        Response response = api.request().get("/api/bookings/abc");

        // then
        response.then().spec(defaultError());
    }

    @Test
    @DisplayName("B5: filtering by a cabin id that is not a number is refused")
    void filteringByANonNumericCabinIsRefused() {
        // when
        Response response =
                api.requestTheContractMisdescribes()
                        .queryParam("cabinId", "abc")
                        .get("/api/bookings");

        // then
        response.then().spec(defaultError());
    }

    @Test
    @DisplayName("B5: deleting a booking by an id that is not a number is refused")
    void deletingByANonNumericIdIsRefused() {
        // when
        Response response = api.requestTheContractMisdescribes().delete("/api/bookings/abc");

        // then
        response.then().spec(defaultError());
    }

    @Test
    @DisplayName("B6: a new booking is returned with every detail and its Location")
    void newBookingIsReturnedWithItsLocation() {
        // when
        Response found = api.request().get(created.header("Location"));

        // then
        created.then()
                .statusCode(201)
                .header("Location", endsWith("/api/bookings/" + bookingId))
                .spec(BookingBody.matching(cabinId, booking));
        found.then().statusCode(200).body("id", equalTo((int) bookingId));
    }

    @Test
    @DisplayName("B7: KNOWN RISK - the front desk can create an overlapping booking")
    void overlappingCreateIsAccepted() {
        // when
        Response response = api.createAtFrontDesk(cabinId, booking);

        // then
        response.then().statusCode(201);
        assertThat(api.storedBookingIds(cabinId)).hasSize(2);
    }

    @Test
    @DisplayName("B8: missing fields are refused, each by name")
    void missingFieldsAreRefusedByName() {
        // when
        Response response =
                api.request().body(Map.of("cabinId", cabinId, "guests", 1)).post("/api/bookings");

        // then
        response.then()
                .spec(apiErrorNaming(400, "checkIn"))
                .spec(apiErrorNaming(400, "checkOut"))
                .spec(apiErrorNaming(400, "guestName"))
                .spec(apiErrorNaming(400, "phone"));
        assertNothingNewIsStored();
    }

    @Test
    @DisplayName("B8: a booking for 0 guests is refused")
    void zeroGuestsAreRefused() {
        // when
        Response response = api.createAtFrontDesk(cabinId, booking.withGuests(0));

        // then
        response.then().spec(apiErrorNaming(400, "guests"));
        assertNothingNewIsStored();
    }

    @Test
    @DisplayName("B8: check-out on the check-in day is refused")
    void checkOutOnTheCheckInDayIsRefused() {
        // when
        Response response = api.createAtFrontDesk(cabinId, stay(40, 40));

        // then
        response.then().spec(apiError(400));
        assertNothingNewIsStored();
    }

    @Test
    @DisplayName("B9: malformed JSON is refused")
    void malformedJsonIsRefused() {
        // when
        Response response = api.request().body("{\"cabinId\":").post("/api/bookings");

        // then
        response.then().spec(defaultError());
    }

    @Test
    @DisplayName("B10: a booking for an unknown cabin is refused")
    void bookingForAnUnknownCabinIsRefused() {
        // when
        Response response = api.createAtFrontDesk(UNKNOWN_ID, booking);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("B11: a changed booking keeps its new details")
    void changedBookingKeepsItsNewDetails() {
        // given
        GuestBooking changed = stay(40, 42).withGuestName("Efua Sarpong").withGuests(1);

        // when
        Response response = api.changeAtFrontDesk(bookingId, cabinId, changed);

        // then
        response.then()
                .statusCode(200)
                .body("id", equalTo((int) bookingId))
                .spec(BookingBody.matching(cabinId, changed));
        api.getBooking(bookingId).then().spec(BookingBody.matching(cabinId, changed));
    }

    @Test
    @DisplayName("B12: a change to invalid details is refused and not saved")
    void invalidChangeIsRefused() {
        // when
        Response response = api.changeAtFrontDesk(bookingId, cabinId, booking.withGuests(0));

        // then
        response.then().spec(apiErrorNaming(400, "guests"));
        assertBookingIsUnchanged();
    }

    @Test
    @DisplayName("B12: a change to an unknown cabin is refused and not saved")
    void changeToAnUnknownCabinIsRefused() {
        // when
        Response response = api.changeAtFrontDesk(bookingId, UNKNOWN_ID, booking);

        // then
        response.then().spec(apiError(404));
        assertBookingIsUnchanged();
    }

    @Test
    @DisplayName("B12: changing an unknown booking gives 404")
    void changingAnUnknownBookingGives404() {
        // when
        Response response = api.changeAtFrontDesk(UNKNOWN_ID, cabinId, booking);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("B13: KNOWN RISK - the front desk can move a booking onto another")
    void overlappingChangeIsAccepted() {
        // given
        long otherId = idOf(api.createAtFrontDesk(cabinId, stay(40, 43)));

        // when
        Response response = api.changeAtFrontDesk(otherId, cabinId, booking);

        // then
        response.then().statusCode(200).spec(BookingBody.matching(cabinId, booking));
    }

    @Test
    @DisplayName("B14: a deleted booking is gone")
    void deletedBookingIsGone() {
        // when
        Response response = api.deleteAtFrontDesk(bookingId);

        // then
        response.then().statusCode(204).body(emptyString());
        api.getBooking(bookingId).then().spec(apiError(404));
    }

    @Test
    @DisplayName("B15: deleting an unknown booking gives 404")
    void deletingAnUnknownBookingGives404() {
        // when
        Response response = api.deleteAtFrontDesk(UNKNOWN_ID);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("B16: a guest can book the nights of a deleted booking")
    void deletedBookingFreesItsNights() {
        // given
        api.deleteAtFrontDesk(bookingId).then().statusCode(204);

        // when
        Response response = api.book(cabinId, newKey(), booking);

        // then
        response.then().statusCode(201);
    }

    private void assertNothingNewIsStored() {
        assertThat(api.storedBookingIds(cabinId)).containsExactly(bookingId);
    }

    private void assertBookingIsUnchanged() {
        api.getBooking(bookingId)
                .then()
                .statusCode(200)
                .spec(BookingBody.matching(cabinId, booking));
    }

    private GuestBooking stay(int checkInDay, int checkOutDay) {
        return GuestBooking.of(calendar.day(checkInDay), calendar.day(checkOutDay));
    }

    private static long idOf(Response response) {
        return response.jsonPath().getLong("id");
    }
}
