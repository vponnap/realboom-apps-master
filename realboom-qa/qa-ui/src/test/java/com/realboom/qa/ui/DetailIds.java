package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import com.realboom.qa.core.IdSource;
import com.realboom.qa.core.UamClient;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Assumptions;

/**
 * Finds the id of a real record for the detail-page screen tests (docs/QA_DASHBOARD_DESIGN.md section 9). It only ever makes the
 * read-only list call written in the screen catalog, never creates data, and never puts the answer into a message: a failure says
 * which call failed and with what status, not what it returned.
 */
public final class DetailIds {
    private static final String GATEWAY = "gateway.url";

    private DetailIds() {
    }

    /** A token of the QA admin; the scenario is skipped (not failed) when the account is not configured. */
    public static String adminToken() {
        return tokenOf("admin", "QA_ADMIN");
    }

    /** A token of the test customer A of the matrimony apps; skipped when the account is not configured. */
    public static String customerAToken() {
        return tokenOf("customer.a", "QA_CUSTOMER_A");
    }

    private static String tokenOf(String settingPrefix, String envPrefix) {
        Assumptions.assumeTrue(Config.find(settingPrefix + ".username") != null && Config.find(settingPrefix + ".password") != null,
                "Set " + envPrefix + "_USERNAME and " + envPrefix + "_PASSWORD to run the detail-page scenarios");
        String token = UamClient.tokenOf(new UamClient().login(Config.require(settingPrefix + ".username"), Config.require(settingPrefix + ".password")));
        if (token == null || token.isBlank()) {
            throw new AssertionError("could not sign in as " + envPrefix + " to read the id of a record");
        }
        return token;
    }

    /** The id of the first record of the list the catalog names; skips the scenario when there is no record. */
    public static String resolve(String idSourceText, String bearerToken) {
        IdSource source = IdSource.parse(idSourceText);
        Response response = RestAssured.given()
                .baseUri(Config.require(GATEWAY))
                .header("Authorization", "Bearer " + bearerToken)
                .accept(ContentType.JSON)
                .get(source.path());
        return idFrom(source, response.statusCode(), response.asString());
    }

    /** Pure part of {@link #resolve}: turns the answer of the list call into an id, a skip, or a failure that does not quote the answer. */
    static String idFrom(IdSource source, int status, String body) {
        if (status < 200 || status >= 300) {
            throw new AssertionError("the call that finds an id (" + source.path() + ") answered HTTP " + status);
        }
        try {
            return source.extract(body).orElseGet(() -> {
                Assumptions.abort("there is no record to open: " + source.path() + " returned none");
                return null;
            });
        } catch (IllegalArgumentException e) {
            throw new AssertionError("the call that finds an id (" + source.path() + "): " + e.getMessage());
        }
    }
}
