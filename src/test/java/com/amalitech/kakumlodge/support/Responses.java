package com.amalitech.kakumlodge.support;

import io.restassured.response.Response;

/** Reads the parts of a response that many tests compare. */
public final class Responses {

    private Responses() {}

    /** Returns the id of the cabin or booking in a response. */
    public static long idOf(Response response) {
        return response.jsonPath().getLong("id");
    }

    /** Returns the whole JSON body, to compare one response with another. */
    public static Object bodyOf(Response response) {
        return response.jsonPath().get();
    }
}
