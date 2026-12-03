package com.realboom.qa.core;

import io.qameta.allure.Allure;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.util.regex.Pattern;

/**
 * Attaches every request and response to the Allure report as evidence, with secrets masked first, so the report can be
 * handed to a client: passwords, tokens and Authorization headers never appear in it.
 */
public final class EvidenceFilter implements Filter {
    private static final Pattern JSON_SECRET = Pattern.compile(
            "(\"(?:password|newPassword|token|accessToken|access_token|refreshToken|idToken|totpCode|otp)\"\\s*:\\s*)\"[^\"]*\"",
            Pattern.CASE_INSENSITIVE);

    @Override
    public Response filter(FilterableRequestSpecification req, FilterableResponseSpecification res, FilterContext ctx) {
        String requestBody = req.getBody() == null ? "" : mask(req.getBody().toString());
        Allure.addAttachment("Request: " + req.getMethod() + " " + req.getURI(), "application/json", requestBody, ".json");

        Response response = ctx.next(req, res);
        EndpointLog.record(req.getMethod(), req.getURI(), response.statusCode());

        String summary = "HTTP " + response.statusCode() + " in " + response.time() + " ms\n\n" + mask(response.asString());
        Allure.addAttachment("Response: " + response.statusCode(), "text/plain", summary, ".txt");
        return response;
    }

    static String mask(String text) {
        return JSON_SECRET.matcher(text).replaceAll("$1\"***\"");
    }
}
