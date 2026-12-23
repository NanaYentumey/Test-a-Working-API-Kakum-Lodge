package com.amalitech.kakumlodge.support;

import static io.restassured.RestAssured.given;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.JsonConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.path.json.config.JsonPathConfig.NumberReturnType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.math.BigDecimal;
import java.util.HashMap;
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

    /** An id that no cabin or booking has. */
    public static final long UNKNOWN_ID = 999_999_999;

    /** What the cabins made by {@link #createCabin()} cost for one night. */
    public static final BigDecimal NIGHTLY_RATE = new BigDecimal("120.50");

    private static final String BASE_URL =
            Optional.ofNullable(System.getenv("API_BASE_URL")).orElse("http://localhost:8080");

    private static final int TIMEOUT_MS = 10_000;

    private static final RestAssuredConfig CONFIG =
            RestAssuredConfig.config()
                    .jsonConfig(
                            JsonConfig.jsonConfig().numberReturnType(NumberReturnType.BIG_DECIMAL))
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
                Map.of(
                        "name",
                        "Test " + UUID.randomUUID(),
                        "sleeps",
                        2,
                        "nightlyRate",
                        NIGHTLY_RATE);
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

    /** Sends a front desk create, which needs no key, and returns whatever the API answers. */
    public Response createAtFrontDesk(long cabinId, GuestBooking booking) {
        return request().body(frontDeskBody(cabinId, booking)).post("/api/bookings");
    }

    /** Sends a front desk change and returns whatever the API answers. */
    public Response changeAtFrontDesk(long bookingId, long cabinId, GuestBooking booking) {
        return request().body(frontDeskBody(cabinId, booking)).put("/api/bookings/{id}", bookingId);
    }

    /** Sends a front desk delete and returns whatever the API answers. */
    public Response deleteAtFrontDesk(long bookingId) {
        return request().delete("/api/bookings/{id}", bookingId);
    }

    /** Fetches a booking's history and returns whatever the API answers. */
    public Response history(long bookingId) {
        return request().get("/api/bookings/{bookingId}/history", bookingId);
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

    /** Starts a JSON request whose response is checked against the contract. */
    public RequestSpecification request() {
        // The report filter runs inside the contract filter, so an exchange that breaks the
        // contract is still recorded.
        return jsonRequest().filter(Contract.filter()).filter(new AllureRestAssured());
    }

    /**
     * Starts a JSON request whose response is not checked against the contract. Only for the
     * requests that the contract itself describes wrongly, listed in TESTPLAN.md section 6.
     */
    public RequestSpecification requestTheContractMisdescribes() {
        return jsonRequest().filter(new AllureRestAssured());
    }

    private static RequestSpecification jsonRequest() {
        return given().config(CONFIG).baseUri(BASE_URL).contentType(ContentType.JSON);
    }

    private static Map<String, Object> frontDeskBody(long cabinId, GuestBooking booking) {
        Map<String, Object> body = new HashMap<>(booking.toBody());
        body.put("cabinId", cabinId);
        return body;
    }
}
