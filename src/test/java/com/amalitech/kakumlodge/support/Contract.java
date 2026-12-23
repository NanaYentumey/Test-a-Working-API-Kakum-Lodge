package com.amalitech.kakumlodge.support;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.report.LevelResolver;
import com.atlassian.oai.validator.report.ValidationReport.Level;
import com.atlassian.oai.validator.restassured.OpenApiValidationFilter;
import io.restassured.filter.Filter;

/** Checks every response against the API's published OpenAPI description. */
final class Contract {

    private static final OpenApiInteractionValidator VALIDATOR =
            OpenApiInteractionValidator.createForSpecificationUrl("openapi.json")
                    .withLevelResolver(
                            LevelResolver.create()
                                    // Many tests send invalid requests on purpose.
                                    .withLevel("validation.request", Level.IGNORE)
                                    // New fields, such as seasonal pricing, are not a regression.
                                    .withLevel(
                                            "validation.response.body.schema.additionalProperties",
                                            Level.IGNORE)
                                    .build())
                    .build();

    private Contract() {}

    /** Returns a filter that fails the test when a response breaks the contract. */
    static Filter filter() {
        return new OpenApiValidationFilter(VALIDATOR);
    }
}
