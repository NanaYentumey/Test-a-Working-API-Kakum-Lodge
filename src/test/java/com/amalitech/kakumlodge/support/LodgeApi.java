package com.amalitech.kakumlodge.support;

import static io.restassured.RestAssured.given;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Sends requests to the API under test, checks each response against the contract and records the
 * exchange for the report. Set {@code API_BASE_URL} to test a copy that is not on localhost:8080.
 */
public final class LodgeApi {

    /** Sent with a guest booking to name the attempt, so that a retry can be recognised. */
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    /** Returned, with the value true, only when a booking is replayed for a retry. */
    public static final String REPLAYED = "Idempotent-Replayed";

    private static final String BASE_URL =
            Optional.ofNullable(System.getenv("API_BASE_URL")).orElse("http://localhost:8080");

    private static final int TIMEOUT_MS = 10_000;

    private static final RestAssuredConfig CONFIG =
            RestAssuredConfig.config()
                    .httpClient(
                            HttpClientConfig.httpClientConfig()
                                    .setParam("http.connection.timeout", TIMEOUT_MS)
                                    .setParam("http.socket.timeout", TIMEOUT_MS));

    /** Returns a new, unique idempotency key. */
    public static String newKey() {
        return UUID.randomUUID().toString();
    }

    /** Adds a cabin that sleeps 2, so that a test shares no bookings with any other. */
    public long createCabin() {
        Map<String, Object> cabin =
                Map.of("name", "Test " + UUID.randomUUID(), "sleeps", 2, "nightlyRate", 120.50);
        return request()
                .body(cabin)
                .post("/api/cabins")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
    }

    /** Sends a guest's booking request and returns whatever the API answers. */
    public Response book(long cabinId, String idempotencyKey, GuestBooking booking) {
        return request()
                .header(IDEMPOTENCY_KEY, idempotencyKey)
                .body(booking.toBody())
                .post("/api/cabins/{cabinId}/bookings", cabinId);
    }

    /** Sends a guest's cancellation and returns whatever the API answers. */
    public Response cancel(long bookingId, String reason) {
        return request()
                .body(Map.of("reason", reason))
                .put("/api/bookings/{bookingId}/cancellation", bookingId);
    }

    /** Fetches one booking and returns whatever the API answers. */
    public Response getBooking(long bookingId) {
        return request().get("/api/bookings/{id}", bookingId);
    }

    /** Returns the ids of the bookings stored for a cabin. */
    public List<Long> storedBookingIds(long cabinId) {
        return request()
                .queryParam("cabinId", cabinId)
                .get("/api/bookings")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("id", Long.class);
    }

    private RequestSpecification request() {
        // The report filter runs inside the contract filter, so an exchange that breaks the
        // contract is still recorded.
        return given().config(CONFIG)
                .baseUri(BASE_URL)
                .contentType(ContentType.JSON)
                .filter(Contract.filter())
                .filter(new AllureRestAssured());
    }
}
