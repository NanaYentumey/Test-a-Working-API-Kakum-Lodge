package com.amalitech.kakumlodge.cabins;

import static com.amalitech.kakumlodge.support.ApiErrors.apiError;
import static com.amalitech.kakumlodge.support.ApiErrors.apiErrorNaming;
import static com.amalitech.kakumlodge.support.ApiErrors.defaultError;
import static com.amalitech.kakumlodge.support.LodgeApi.UNKNOWN_ID;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.amalitech.kakumlodge.support.LodgeApi;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Checks the endpoints that manage the lodge's cabins. */
@Feature("Cabins")
class CabinTest {

    private static final String CABINS = "/api/cabins";
    private static final String CABIN = "/api/cabins/{id}";

    private static final Map<String, Object> TREETOP =
            Map.of("name", "Treetop", "sleeps", 3, "nightlyRate", new BigDecimal("800.25"));

    private final LodgeApi api = new LodgeApi();

    @Test
    @DisplayName("K1: a new cabin is returned with every detail and its Location")
    void newCabinIsReturnedWithItsLocation() {
        // when
        Response created = api.request().body(TREETOP).post(CABINS);

        // then
        assertIsTreetop(created.then().statusCode(201))
                .header("Location", endsWith("/api/cabins/" + idOf(created)));
        assertIsTreetop(api.request().get(created.header("Location")).then().statusCode(200));
    }

    @Test
    @DisplayName("K2: the list includes a new cabin")
    void listIncludesANewCabin() {
        // given
        long cabinId = api.createCabin();

        // when
        Response response = api.request().get(CABINS);

        // then
        response.then().statusCode(200).body("id", hasItem((int) cabinId));
    }

    @Test
    @DisplayName("K3: a changed cabin keeps its new details")
    void changedCabinKeepsItsNewDetails() {
        // given
        long cabinId = api.createCabin();

        // when
        Response response = api.request().body(TREETOP).put(CABIN, cabinId);

        // then
        assertIsTreetop(response.then().statusCode(200)).body("id", equalTo((int) cabinId));
        assertIsTreetop(api.request().get(CABIN, cabinId).then().statusCode(200));
    }

    @Test
    @DisplayName("K4: a deleted cabin is gone")
    void deletedCabinIsGone() {
        // given
        long cabinId = api.createCabin();

        // when
        Response response = api.request().delete(CABIN, cabinId);

        // then
        response.then().statusCode(204).body(emptyString());
        api.request().get(CABIN, cabinId).then().spec(apiError(404));
    }

    @ParameterizedTest(name = "K5: {0} = \"{1}\" is refused", quoteTextArguments = false)
    @MethodSource("invalidDetails")
    @DisplayName("K5: invalid cabin details are refused")
    void invalidDetailsAreRefused(String field, Object value) {
        // given
        long cabinId = api.createCabin();
        Map<String, Object> body = new HashMap<>(TREETOP);
        body.put(field, value);

        // when
        Response create = api.request().body(body).post(CABINS);
        Response change = api.request().body(body).put(CABIN, cabinId);

        // then
        create.then().spec(apiErrorNaming(400, field));
        change.then().spec(apiErrorNaming(400, field));
    }

    @Test
    @DisplayName("K6: fetching an unknown cabin gives 404")
    void fetchingAnUnknownCabinGives404() {
        // when
        Response response = api.request().get(CABIN, UNKNOWN_ID);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("K6: changing an unknown cabin gives 404")
    void changingAnUnknownCabinGives404() {
        // when
        Response response = api.request().body(TREETOP).put(CABIN, UNKNOWN_ID);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("K6: deleting an unknown cabin gives 404")
    void deletingAnUnknownCabinGives404() {
        // when
        Response response = api.request().delete(CABIN, UNKNOWN_ID);

        // then
        response.then().spec(apiError(404));
    }

    @Test
    @DisplayName("K7: fetching a cabin by an id that is not a number is refused")
    void fetchingByANonNumericIdIsRefused() {
        // when
        Response response = api.request().get(CABIN, "abc");

        // then
        response.then().spec(defaultError());
    }

    @Test
    @DisplayName("K7: changing a cabin by an id that is not a number is refused")
    void changingByANonNumericIdIsRefused() {
        // when
        Response response = api.request().body(TREETOP).put(CABIN, "abc");

        // then
        response.then().spec(defaultError());
    }

    @Test
    @DisplayName("K7: deleting a cabin by an id that is not a number is refused")
    void deletingByANonNumericIdIsRefused() {
        // when
        Response response = api.requestTheContractMisdescribes().delete(CABIN, "abc");

        // then
        response.then().spec(defaultError());
    }

    private static Stream<Arguments> invalidDetails() {
        return Stream.of(
                arguments("name", " "),
                arguments("sleeps", 0),
                arguments("nightlyRate", -1),
                arguments("nightlyRate", null));
    }

    private static ValidatableResponse assertIsTreetop(ValidatableResponse response) {
        return response.body("name", equalTo("Treetop"))
                .body("sleeps", equalTo(3))
                .body("nightlyRate", comparesEqualTo(new BigDecimal("800.25")));
    }

    private static long idOf(Response response) {
        return response.jsonPath().getLong("id");
    }
}
