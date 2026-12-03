package com.railcab.config.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.Map;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionOperations;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.railcab.config.catalog.ConfigCatalogLoader;
import com.railcab.config.catalog.ConfigDefaultsSeeder;
import com.railcab.config.catalog.CatalogParser;
import com.railcab.config.common.ConfigException;
import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.security.AuthPrincipal;
import com.railcab.config.setting.ConfigValueValidator;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.ConfigIntegrationTest;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * {@code GET /api/v1/config/public/support-contacts}: the organization's own contacts win, the shared contacts are the
 * fallback, one organization never sees another's, anonymous callers get the shared ones, unset fields are null, and
 * only E.164 numbers and real email addresses can be stored.
 */
class SupportContactsTest extends ConfigIntegrationTest {

    private static final String PATH = "/api/v1/config/public/support-contacts";

    @Autowired
    private SettingChangeService changes;
    @Autowired
    private CatalogParser parser;
    @Autowired
    private ConfigValueValidator validator;
    @Autowired
    private ConfigDefinitionRepository definitions;
    @Autowired
    private TransactionOperations tx;
    @Autowired
    private ConfigDefaultsSeeder seeder;
    @Autowired
    private ApplicationContext context;
    @TempDir
    Path temp;

    /** The test catalog plus the three support entries taken from the REAL catalog (so their definitions are tested too). */
    @BeforeEach
    void loadSupportDefinitions() throws Exception {
        JsonNode root = json.readTree(getClass().getResourceAsStream("/test-config-definitions.json"));
        JsonNode real = json.readTree(getClass().getResourceAsStream("/config-definitions.json"));
        ArrayNode defs = (ArrayNode) root.get("definitions");
        for (JsonNode d : real.get("definitions")) {
            if (SupportContactConstants.KEYS.contains(d.get("key").asText())) {
                defs.add(d);
            }
        }
        Path file = Files.createTempFile(temp, "catalog", ".json");
        Files.writeString(file, root.toString());
        ConfigServiceProperties props = new ConfigServiceProperties();
        props.getCatalog().setLocation(file.toUri().toString());
        new ConfigCatalogLoader(context, props, parser, validator, definitions, tx, seeder).load();
        for (String key : SupportContactConstants.KEYS) {
            assertThat(definitions.findByKey(key)).as(key).isPresent();
        }
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin-1", tenantId, false), null, List.of()));
    }

    private void set(String tenantId, String key, String value) {
        callerIs(tenantId);
        changes.set(key, ScopeType.GLOBAL, null, value, "helpline", null, ADMIN);
        SecurityContextHolder.clearContext();
    }

    private static String orgToken(String tenantId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject("customer-1").claim("role", "CUSTOMER").claim("tenantId", tenantId)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    private JsonNode asOrg(String tenantId) {
        Reply r = call("GET", PATH, Map.of("Authorization", "Bearer " + orgToken(tenantId)), null);
        assertThat(r.status()).isEqualTo(200);
        return r.object();
    }

    private static String text(JsonNode n, String field) {
        return n.get(field).isNull() ? null : n.get(field).asText();
    }

    @Test
    void nothingSetGivesThreeNullsToEveryone() {
        Reply r = anonymous("GET", PATH);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.object().has("supportPhone")).isTrue();
        assertThat(r.object().get("supportPhone").isNull()).isTrue();
        assertThat(r.object().get("supportEmail").isNull()).isTrue();
        assertThat(r.object().get("supportWhatsapp").isNull()).isTrue();
        assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("private").doesNotContain("public");
        // Header field names are case-insensitive (RFC 9110), and the server may send them in lower case.
        assertThat(r.headers().allValues("Vary").toString()).containsIgnoringCase("Authorization");
    }

    @Test
    void theOrganizationsOwnContactsWinAndTheSharedOnesFillTheGaps() {
        set(null, SupportContactConstants.PHONE_KEY, "+918000000001");
        set(null, SupportContactConstants.EMAIL_KEY, "help@platform.example");
        set(null, SupportContactConstants.WHATSAPP_KEY, "+918000000002");
        set("org-a", SupportContactConstants.PHONE_KEY, "+919111111111");
        set("org-a", SupportContactConstants.EMAIL_KEY, "care@org-a.example");
        set("org-b", SupportContactConstants.WHATSAPP_KEY, "+971500000000");

        JsonNode a = asOrg("org-a");
        assertThat(text(a, "supportPhone")).isEqualTo("+919111111111");
        assertThat(text(a, "supportEmail")).isEqualTo("care@org-a.example");
        assertThat(text(a, "supportWhatsapp")).isEqualTo("+918000000002");

        JsonNode b = asOrg("org-b");
        assertThat(text(b, "supportPhone")).isEqualTo("+918000000001");
        assertThat(text(b, "supportEmail")).isEqualTo("help@platform.example");
        assertThat(text(b, "supportWhatsapp")).isEqualTo("+971500000000");

        // an organization with nothing of its own, and an anonymous caller, see the shared contacts only
        for (JsonNode shared : List.of(asOrg("org-c"), anonymous("GET", PATH).object())) {
            assertThat(text(shared, "supportPhone")).isEqualTo("+918000000001");
            assertThat(text(shared, "supportEmail")).isEqualTo("help@platform.example");
            assertThat(text(shared, "supportWhatsapp")).isEqualTo("+918000000002");
        }
    }

    @Test
    void anOrganizationNeverSeesAnotherOrganizationsContacts() {
        set("org-a", SupportContactConstants.PHONE_KEY, "+919111111111");

        assertThat(asOrg("org-a").get("supportPhone").asText()).isEqualTo("+919111111111");
        assertThat(asOrg("org-b").get("supportPhone").isNull()).isTrue();
        assertThat(anonymous("GET", PATH).object().get("supportPhone").isNull()).isTrue();
    }

    @Test
    void onlyE164NumbersAndRealEmailAddressesCanBeStoredAndEmptyClearsTheButton() {
        callerIs("org-a");
        // A value longer than an E.164 number (16 characters with the '+') is refused by the length rule first.
        assertThatThrownBy(() -> changes.set(SupportContactConstants.PHONE_KEY, ScopeType.GLOBAL, null, "tel:+919876543210", "x", null, ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("at most 16 characters"));
        for (String bad : List.of("9876543210", "+91 98765 43210", "+0123456789", "+91-9876543210", "+1234", "tel:+9198765")) {
            assertThatThrownBy(() -> changes.set(SupportContactConstants.PHONE_KEY, ScopeType.GLOBAL, null, bad, "x", null, ADMIN))
                    .as(bad).isInstanceOfSatisfying(ConfigException.class,
                            e -> assertThat(e.getMessage()).contains("international format"));
            assertThatThrownBy(() -> changes.set(SupportContactConstants.WHATSAPP_KEY, ScopeType.GLOBAL, null, bad, "x", null, ADMIN))
                    .as(bad).isInstanceOf(ConfigException.class);
        }
        for (String bad : List.of("support", "a@b", "a b@example.com", "Support <s@example.com>", "a@@example.com")) {
            assertThatThrownBy(() -> changes.set(SupportContactConstants.EMAIL_KEY, ScopeType.GLOBAL, null, bad, "x", null, ADMIN))
                    .as(bad).isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("email address"));
        }
        changes.set(SupportContactConstants.PHONE_KEY, ScopeType.GLOBAL, null, "+919876543210", "ok", null, ADMIN);
        SecurityContextHolder.clearContext();
        assertThat(asOrg("org-a").get("supportPhone").asText()).isEqualTo("+919876543210");

        set("org-a", SupportContactConstants.PHONE_KEY, "");
        assertThat(asOrg("org-a").get("supportPhone").isNull()).isTrue();
    }

    @Test
    void theEndpointIsReadOnly() {
        assertThat(anonymous("POST", PATH).status()).isEqualTo(401);
    }
}
