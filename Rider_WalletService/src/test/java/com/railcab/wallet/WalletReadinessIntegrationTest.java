package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.OwnerType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code GET /api/v1/wallet/internal/readiness} on the full application and a real PostgreSQL: the service token,
 * parameter validation, the contract's response shape, and that one organization's rules, treasury and system accounts
 * are never counted for another organization.
 */
class WalletReadinessIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String PATH = BASE + "/internal/readiness";
    /** Registered and enabled for these tests only; the other catalogue codes stay unregistered. */
    private static final String CODE = "PASUPU_KUMKUMA_MATRIMONY_APP";
    private static final String UNREGISTERED = "ECOMMERCE_APP";

    @BeforeEach
    void registerApp() {
        jdbc.update("INSERT INTO wallet_app (app_code, display_name, enabled, can_issue, can_consume) "
                + "VALUES (?, 'Matrimony', TRUE, TRUE, TRUE) ON CONFLICT (app_code) DO NOTHING", CODE);
    }

    private static String org() {
        return "org-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String url(String code, String tenant) {
        return PATH + "?applicationCode=" + code + "&tenantId=" + tenant;
    }

    private static JsonNode check(JsonNode report, String id) {
        for (JsonNode c : report.get("checks")) {
            if (c.get("id").asText().equals(id)) {
                return c;
            }
        }
        throw new AssertionError("no check " + id + " in " + report);
    }

    private void treasury(String tenant) {
        jdbc.update("INSERT INTO wallet_treasury (tenant_id, app_code, balance, updated_at) VALUES (?, ?, 100, ?)",
                tenant, CODE, Timestamp.from(clock.instant()));
    }

    private void systemAccount(String tenant, AccountType type, String status) {
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.update("INSERT INTO ledger_account (id, account_no, owner_type, owner_id, account_type, app_code, tenant_id, "
                + "normal_side, status, created_at, updated_at) VALUES (?, ?, 'SYSTEM', 'SYSTEM', ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), "T-" + UUID.randomUUID().toString().substring(0, 20), type.name(), CODE, tenant,
                type.normalSide().name(), status, now, now);
    }

    @Test
    void needsTheServiceCredential() {
        String url = url(CODE, org());
        error(call("GET", url, Map.of(), null), 401, "UNAUTHENTICATED");
        error(call("GET", url, Map.of("X-Rider-Service-Token", "wrong"), null), 401, "UNAUTHENTICATED");
        // an end-user token never authenticates on the internal chain, whatever its roles
        error(call("GET", url, bearer(token("admin-1", null, "SUPER_ADMIN")), null), 401, "UNAUTHENTICATED");
        ok(call("GET", url, service(), null));
        ok(call("GET", url, bearer(token("uam", null, "SERVICE")), null));
    }

    @Test
    void blankOrMalformedParametersAre400InTheStandardEnvelope() {
        JsonNode body = error(call("GET", PATH + "?tenantId=" + org(), service(), null), 400, "VALIDATION_ERROR");
        assertThat(body.get("message").asText()).contains("applicationCode");
        error(call("GET", PATH + "?applicationCode=%20&tenantId=x", service(), null), 400, "VALIDATION_ERROR");
        body = error(call("GET", PATH + "?applicationCode=" + CODE, service(), null), 400, "VALIDATION_ERROR");
        assertThat(body.get("message").asText()).contains("tenantId");
        error(call("GET", PATH + "?applicationCode=" + CODE + "&tenantId=%20", service(), null), 400, "VALIDATION_ERROR");
        error(call("GET", PATH + "?applicationCode=" + CODE + "&tenantId=bad%20org", service(), null), 400,
                "VALIDATION_ERROR");
        error(call("GET", PATH + "?applicationCode=" + "A".repeat(65) + "&tenantId=x", service(), null), 400,
                "VALIDATION_ERROR");
    }

    @Test
    void answersTheContractShape() {
        String tenant = org();
        JsonNode report = ok(call("GET", url(CODE, tenant), service(), null));
        assertThat(report.get("service").asText()).isEqualTo("wallet");
        assertThat(report.get("applicationCode").asText()).isEqualTo(CODE);
        assertThat(report.get("tenantId").asText()).isEqualTo(tenant);
        // the shared test clock may have been moved by other tests: whole seconds of the current test time
        assertThat(report.get("evaluatedAt").asText())
                .isEqualTo(clock.instant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString());
        assertThat(report.get("checks")).hasSize(6);
        assertThat(report.has("severity")).isFalse();
        for (JsonNode c : report.get("checks")) {
            assertThat(c.fieldNames()).toIterable().allSatisfy(f ->
                    assertThat(f).isIn("id", "status", "messageKey", "params", "fixPath"));
            assertThat(c.get("params").isObject()).isTrue();
        }
        JsonNode registered = check(report, "WALLET_APP_REGISTERED");
        assertThat(registered.get("status").asText()).isEqualTo("PASS");
        assertThat(registered.get("messageKey").asText()).isEqualTo("readiness.wallet.appRegistered.pass");
        assertThat(registered.get("params").get("displayName").asText()).isEqualTo("Matrimony");
        assertThat(registered.has("fixPath")).as("no fixPath on PASS").isFalse();
        JsonNode treasury = check(report, "WALLET_TREASURY_CONFIGURED");
        assertThat(treasury.get("status").asText()).isEqualTo("FAIL");
        assertThat(treasury.get("fixPath").asText()).isEqualTo("/wallet/admin/treasury?application=" + CODE);
        // no posting yet, but the enabled app creates its system accounts on the first posting
        JsonNode accounts = check(report, "WALLET_SYSTEM_ACCOUNTS_READY");
        assertThat(accounts.get("status").asText()).isEqualTo("PASS");
        assertThat(accounts.get("params").get("createdOnDemand").asText()).isEqualTo("true");
    }

    @Test
    void unregisteredCatalogueAppFailsAndUnknownCodeIsNotApplicable() {
        String tenant = org();
        JsonNode missing = ok(call("GET", url(UNREGISTERED, tenant), service(), null));
        assertThat(missing.get("checks")).allSatisfy(c -> assertThat(c.get("status").asText()).isEqualTo("FAIL"));
        assertThat(check(missing, "WALLET_APP_REGISTERED").has("fixPath")).isFalse();

        // MATRIMONY is a wallet app, but not a Rider_UAM catalogue code
        JsonNode other = ok(call("GET", url("MATRIMONY", tenant), service(), null));
        assertThat(other.get("checks")).hasSize(6).allSatisfy(c -> {
            assertThat(c.get("status").asText()).isEqualTo("NOT_APPLICABLE");
            assertThat(c.has("fixPath")).isFalse();
        });
    }

    @Test
    void organizationADataIsInvisibleToOrganizationB() {
        String orgA = org();
        String orgB = org();
        treasury(orgA);
        Arrays.stream(AccountType.values()).filter(t -> t.ownerType() == OwnerType.SYSTEM && t.perApp())
                .forEach(t -> systemAccount(orgA, t, "ACTIVE"));
        // organization B has one frozen system account of its own
        systemAccount(orgB, AccountType.SYS_ISSUANCE, "FROZEN");

        JsonNode a = ok(call("GET", url(CODE, orgA), service(), null));
        assertThat(check(a, "WALLET_TREASURY_CONFIGURED").get("status").asText()).isEqualTo("PASS");
        JsonNode accountsA = check(a, "WALLET_SYSTEM_ACCOUNTS_READY");
        assertThat(accountsA.get("status").asText()).isEqualTo("PASS");
        assertThat(accountsA.get("params").get("present").asText()).isEqualTo("18");
        assertThat(accountsA.get("params").has("createdOnDemand")).isFalse();

        JsonNode b = ok(call("GET", url(CODE, orgB), service(), null));
        assertThat(check(b, "WALLET_TREASURY_CONFIGURED").get("status").asText()).isEqualTo("FAIL");
        JsonNode accountsB = check(b, "WALLET_SYSTEM_ACCOUNTS_READY");
        assertThat(accountsB.get("status").asText()).isEqualTo("FAIL");
        assertThat(accountsB.get("params").get("present").asText()).isEqualTo("1");
        assertThat(accountsB.get("params").get("inactive").asText()).isEqualTo("1");
    }

    @Test
    void readsNothingIntoTheLedgerAndWritesNothing() {
        String tenant = org();
        Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_account WHERE tenant_id = ?", Integer.class, tenant);
        ok(call("GET", url(CODE, tenant), service(), null));
        Integer after = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_account WHERE tenant_id = ?", Integer.class, tenant);
        assertThat(after).isEqualTo(before).isZero();
    }
}
