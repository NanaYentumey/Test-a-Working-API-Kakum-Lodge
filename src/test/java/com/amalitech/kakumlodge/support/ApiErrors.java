package com.amalitech.kakumlodge.support;

import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;

import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.ResponseSpecification;

/** The error bodies the API promises, as response specifications. */
public final class ApiErrors {

    private ApiErrors() {}

    /** Returns the API's own error shape, for a problem that is not about one field. */
    public static ResponseSpecification apiError(int status) {
        return anyApiError(status).build();
    }

    /** Returns the API's own error shape, naming the request field at fault. */
    public static ResponseSpecification apiErrorNaming(int status, String field) {
        return anyApiError(status).expectBody("fields", hasKey(field)).build();
    }

    /**
     * Returns the default error shape, which the older endpoints use for unreadable JSON and for
     * ids that are not numbers.
     */
    public static ResponseSpecification defaultError() {
        return new ResponseSpecBuilder()
                .expectStatusCode(400)
                .expectContentType(ContentType.JSON)
                .expectBody("status", equalTo(400))
                .expectBody("timestamp", not(blankOrNullString()))
                .expectBody("error", not(blankOrNullString()))
                .expectBody("path", startsWith("/api/"))
                .build();
    }

    private static ResponseSpecBuilder anyApiError(int status) {
        return new ResponseSpecBuilder()
                .expectStatusCode(status)
                .expectContentType(ContentType.JSON)
                .expectBody("status", equalTo(status))
                .expectBody("timestamp", not(blankOrNullString()))
                .expectBody("error", not(blankOrNullString()))
                .expectBody("message", not(blankOrNullString()))
                .expectBody("fields", notNullValue());
    }
}
