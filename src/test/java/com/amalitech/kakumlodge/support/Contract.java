package com.amalitech.kakumlodge.support;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.report.LevelResolver;
import com.atlassian.oai.validator.report.ValidationReport;
import com.atlassian.oai.validator.report.ValidationReport.Level;
import com.atlassian.oai.validator.restassured.OpenApiValidationFilter;
import com.atlassian.oai.validator.restassured.OpenApiValidationFilter.OpenApiValidationException;
import io.restassured.filter.Filter;
import java.util.stream.Collectors;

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
        Filter validation = new OpenApiValidationFilter(VALIDATOR);
        return (request, response, context) -> {
            try {
                return validation.filter(request, response, context);
            } catch (OpenApiValidationException e) {
                // An AssertionError is reported as a failed test, not as an error in the suite.
                throw new AssertionError(
                        "The response breaks the API's contract: " + problemsIn(e), e);
            }
        };
    }

    private static String problemsIn(OpenApiValidationException failure) {
        return failure.getValidationReport().getMessages().stream()
                .filter(message -> message.getLevel() == Level.ERROR)
                .map(ValidationReport.Message::getMessage)
                .collect(Collectors.joining("; "));
    }
}
