package com.railcab.wallet.adapter.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.AbstractWalletIntegrationTest;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The web contract on the full application: identity from the JWT subject, agent role checks, the internal chain's
 * service credential, the Idempotency-Key requirement, string amounts and the validation envelope.
 */
class WalletWebSecurityTest extends AbstractWalletIntegrationTest {

    @Test
    void customerWalletIsFoundByTheTokenSubjectOnly() {
        String customer = newUser("cust");
        String other = newUser("cust");
        grant(customer, "MATRIMONY", "10000");

        JsonNode mine = wallet(customer);
        assertThat(mine.get("userId").asText()).isEqualTo(customer);
        assertThat(mine.get("balance").isObject()).as("amounts are {code, value}").isTrue();
        assertThat(mine.get("balance").path("value").isBigDecimal()).as("the value is a JSON number").isTrue();
        assertThat(mine.get("balance").path("value").asText()).isEqualTo("10000.00");
        assertThat(mine.get("held").path("value").asText()).isEqualTo("0.00");

        // another user sees only their own (empty) wallet; query parameters can not select someone else's
        JsonNode theirs = ok(call("GET", BASE + "/me?userId=" + customer, bearer(customerToken(other)), null));
        assertThat(theirs.get("userId").asText()).isEqualTo(other);
        assertThat(theirs.get("balance").path("value").asText()).isEqualTo("0.00");
        assertThat(theirs.get("accountId").isNull()).isTrue();
    }

    @Test
    void userApiNeedsAUserToken() {
        error(call("GET", BASE + "/me", Map.of(), null), 401, "UNAUTHENTICATED");
        error(call("GET", BASE + "/me", bearer("not-a-jwt"), null), 401, "UNAUTHENTICATED");
        // service credentials are refused on the user API
        error(call("GET", BASE + "/me", service(), null), 401, "UNAUTHENTICATED");
        error(call("GET", BASE + "/me", bearer(token("billing", null, "SERVICE")), null), 401, "UNAUTHENTICATED");
    }

    @Test
    void agentEndpointsAreOpenToAnyUserTokenBecauseTheGatewayChecksThePrivilege() {
        // No role name is checked in the service: a SUPER_ADMIN or a staff role holding WALLET_AGENT_* works too.
        ok(call("GET", BASE + "/agent/me", bearer(token(newUser("admin"), null, "SUPER_ADMIN")), null));
        ok(call("GET", BASE + "/agent/me", bearer(customerToken(newUser("cust"))), null));
        // a service credential is still not a user
        error(call("GET", BASE + "/agent/me", service(), null), 401, "UNAUTHENTICATED");

        JsonNode agent = ok(call("GET", BASE + "/agent/me", bearer(agentToken(newUser("agent"))), null));
        assertThat(agent.get("floatBalance").path("value").asText()).isEqualTo("0.00");
        ok(call("GET", BASE + "/agent/me", bearer(token(newUser("assoc"), List.of("MATRIMONY"), "ASSOCIATE")), null));
        ok(call("GET", BASE + "/agent/me", bearer(token(newUser("assoc"), null, "ROLE_ASSOCIATE")), null));
    }

    @Test
    void internalApiAcceptsOnlyTheServiceCredential() {
        String path = BASE + "/internal/users/" + newUser("cust") + "/balance";
        error(call("GET", path, Map.of(), null), 401, "UNAUTHENTICATED");
        error(call("GET", path, Map.of("X-Rider-Service-Token", "wrong"), null), 401, "UNAUTHENTICATED");
        // an end-user token never authenticates on the internal chain, whatever its roles
        error(call("GET", path, bearer(token("admin-1", null, "SUPER_ADMIN")), null), 401, "UNAUTHENTICATED");

        JsonNode balance = ok(call("GET", path, service(), null));
        assertThat(balance.get("balance").path("value").asText()).isEqualTo("0.00");
        ok(call("GET", path, bearer(token("ride-service", null, "SERVICE")), null));
    }

    @Test
    void serviceCallerIsRecordedOnTheJournal() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "100");
        JsonNode journal = ok(consume(customer, "1.00", key()));
        assertThat(journal.get("initiatedByUserId").asText()).isEqualTo("SERVICE:test-app");
        assertThat(journal.get("initiatedByRole").asText()).isEqualTo("SERVICE");
    }

    @Test
    void valueMovingPostsRequireAnIdempotencyKey() {
        String agent = newUser("agent");
        // missing key wins over an invalid body
        error(call("POST", BASE + "/agent/loads", bearer(agentToken(agent)), Map.of("amount", "nope")), 400,
                "IDEMPOTENCY_KEY_REQUIRED");
        error(call("POST", BASE + "/internal/consume", service(), "{}"), 400, "IDEMPOTENCY_KEY_REQUIRED");
        error(call("POST", BASE + "/admin/grants", bearer(adminToken()), "{}"), 400, "IDEMPOTENCY_KEY_REQUIRED");
        error(call("POST", BASE + "/internal/consume", service("   "), "{}"), 400, "IDEMPOTENCY_KEY_REQUIRED");
        error(call("POST", BASE + "/internal/consume", service("k".repeat(101)), "{}"), 400, "VALIDATION_ERROR");
    }

    @Test
    void invalidBodiesGetTheValidationEnvelopeWithFieldErrors() {
        HttpResponse<String> response = call("POST", BASE + "/internal/consume", service(key()),
                Map.of("appCode", "BESTRIDE", "amount", "12.345", "referenceType", "RIDE", "referenceId", "r-1"));
        JsonNode body = error(response, 400, "VALIDATION_ERROR");
        assertThat(body.get("timestamp").asText()).isEqualTo(clock.instant().toString());
        JsonNode fields = body.get("responseObject");
        assertThat(fields.isArray()).isTrue();
        assertThat(fields.findValuesAsText("field")).contains("userId");
        assertThat(fields.findValuesAsText("message")).allSatisfy(m -> assertThat(m).isNotBlank());
        // amounts are {code, value} now; too many decimals, another currency or a negative value are refused at the web edge
        for (Object amount : new Object[] {"12.345", Map.of("code", "XTS", "value", "12.345"), Map.of("code", "USD", "value", 12),
                Map.of("code", "XTS", "value", -1)}) {
            error(call("POST", BASE + "/internal/consume", service(key()), Map.of("userId", newUser("c"), "appCode", "BESTRIDE",
                    "amount", amount, "referenceType", "RIDE", "referenceId", "r")), 400, "VALIDATION_ERROR");
        }
        error(call("POST", BASE + "/internal/consume", service(key()), Map.of("userId", newUser("c"), "appCode", "BESTRIDE",
                "amount", "nope", "referenceType", "RIDE", "referenceId", "r")), 400, "VALIDATION_ERROR");

        error(call("POST", BASE + "/internal/consume", service(key()), "{not json"), 400, "VALIDATION_ERROR");
        // a well-formed but zero amount is refused by the use case with the same code
        error(call("POST", BASE + "/internal/consume", service(key()), Map.of("userId", newUser("c"),
                "appCode", "BESTRIDE", "amount", "0.00", "referenceType", "RIDE", "referenceId", "r")), 400,
                "VALIDATION_ERROR");
    }

    @Test
    void unknownJournalIsNotFoundAndNeverLeaksInternals() {
        String customer = newUser("cust");
        JsonNode body = error(call("GET", BASE + "/me/transactions/not-a-uuid", bearer(customerToken(customer)), null),
                404, "NOT_FOUND");
        assertThat(body.toString()).doesNotContain("Exception").doesNotContain("at com.");
    }
}
