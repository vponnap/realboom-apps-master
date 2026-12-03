package com.railcab.config.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.support.TransactionOperations;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.setting.ConfigValueValidator;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** The catalog loader (upsert, inactive marking, re-activation) and the real catalog file. */
class CatalogTest extends ConfigIntegrationTest {

    @Autowired
    private CatalogParser parser;
    @Autowired
    private ConfigValueValidator validator;
    @Autowired
    private ConfigDefinitionRepository definitions;
    @Autowired
    private ConfigDefaultsSeeder seeder;
    @Autowired
    private TransactionOperations tx;
    @Autowired
    private ApplicationContext context;
    @Autowired
    private ObjectMapper mapper;

    @TempDir
    Path temp;

    private ConfigCatalogLoader loaderFor(String jsonText) throws Exception {
        Path file = Files.createTempFile(temp, "catalog", ".json");
        Files.writeString(file, jsonText);
        ConfigServiceProperties props = new ConfigServiceProperties();
        props.getCatalog().setLocation(file.toUri().toString());
        return new ConfigCatalogLoader(context, props, parser, validator, definitions, tx, seeder);
    }

    private static String entry(String key, String def, String extra) {
        return "{\"key\":\"" + key + "\",\"valueType\":\"INT\",\"defaultValue\":" + def
                + ",\"category\":\"C\",\"description\":\"d\",\"risk\":\"LOW\"" + extra + "}";
    }

    private static String catalogOf(String... entries) {
        return "{\"definitions\":[" + String.join(",", entries) + "]}";
    }

    @Test
    void theLoaderInsertsUpdatesAndDeactivates() throws Exception {
        var first = loaderFor(catalogOf(entry("x.one", "1", ",\"min\":0,\"max\":5"), entry("x.two", "2", ""))).load();
        assertThat(first.inserted()).isEqualTo(2);
        assertThat(definitions.findByKey("x.one").orElseThrow().getMaxValue()).isEqualTo("5");

        var again = loaderFor(catalogOf(entry("x.one", "1", ",\"min\":0,\"max\":5"), entry("x.two", "2", ""))).load();
        assertThat(again.inserted()).isZero();
        assertThat(again.updated()).isZero();

        var changed = loaderFor(catalogOf(entry("x.one", "3", ",\"min\":0,\"max\":9,\"cityOverridable\":true,\"risk\":\"HIGH\""))).load();
        assertThat(changed.updated()).isEqualTo(1);
        ConfigDefinition one = definitions.findByKey("x.one").orElseThrow();
        assertThat(one.getDefaultValue()).isEqualTo("3");
        assertThat(one.getMaxValue()).isEqualTo("9");
        assertThat(one.isCityOverridable()).isTrue();
        // x.two is gone from the catalog: inactive, not deleted (and the earlier test keys too)
        assertThat(changed.deactivated()).isGreaterThanOrEqualTo(1);
        ConfigDefinition two = definitions.findByKey("x.two").orElseThrow();
        assertThat(two.isActive()).isFalse();

        // coming back re-activates it
        loaderFor(catalogOf(entry("x.two", "2", ""))).load();
        assertThat(definitions.findByKey("x.two").orElseThrow().isActive()).isTrue();
    }

    @Test
    void adminsCannotEditDefinitionsThroughTheApi() {
        assertThat(admin("PUT", "/api/v1/config/definitions/t.lowInt", "{}").status()).isIn(404, 405);
        assertThat(admin("POST", "/api/v1/config/definitions", "{}").status()).isIn(404, 405);
    }

    @Test
    void anInvalidCatalogFailsWithEveryProblemListed() {
        String bad = catalogOf(entry("Bad Key", "1", ""), entry("x.dup", "1", ""), entry("x.dup", "1", ""),
                entry("x.range", "50", ",\"min\":0,\"max\":5"));
        assertThatThrownBy(() -> parser.parse(stream(bad))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("camelCase").hasMessageContaining("duplicate key")
                .hasMessageContaining("defaultValue is not valid");
        assertThatThrownBy(() -> parser.parse(stream("{\"definitions\":[{\"key\":\"x.e\",\"valueType\":\"ENUM\",\"defaultValue\":\"A\","
                + "\"category\":\"C\",\"description\":\"d\",\"risk\":\"LOW\"}]}")))
                .hasMessageContaining("ENUM settings need enumValues");
    }

    private static InputStream stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theRealCatalogFileIsValid() throws Exception {
        List<CatalogEntry> entries;
        try (InputStream in = getClass().getResourceAsStream("/config-definitions.json")) {
            entries = parser.parse(in); // also checks unique keys, key shape, default valid for its own definition
        }
        assertThat(entries.size()).isGreaterThanOrEqualTo(40);
        Set<String> keys = new HashSet<>();
        for (CatalogEntry e : entries) {
            assertThat(keys.add(e.key())).as("unique key " + e.key()).isTrue();
            assertThat(e.description()).as("description of " + e.key()).isNotBlank();
            assertThat(e.category()).as("category of " + e.key()).isNotBlank();
            assertThat(e.ownerService()).as("owner of " + e.key()).isNotBlank();
            ConfigDefinition d = parser.toDefinition(e);
            String normalised = validator.validate(d, e.defaultValue());
            assertThat(normalised).as("default of " + e.key()).isNotNull();
            switch (e.valueType()) {
                case INT, DURATION_SECONDS, DECIMAL -> {
                    BigDecimal v = new BigDecimal(normalised);
                    if (e.min() != null) {
                        assertThat(v).as(e.key() + " default >= min").isGreaterThanOrEqualTo(new BigDecimal(e.min()));
                    }
                    if (e.max() != null) {
                        assertThat(v).as(e.key() + " default <= max").isLessThanOrEqualTo(new BigDecimal(e.max()));
                    }
                }
                case ENUM -> assertThat(e.enumValues()).as(e.key() + " enum default in list").contains(e.defaultValue());
                case BOOLEAN -> assertThat(normalised).isIn("true", "false");
                case JSON -> mapper.readTree(normalised);
                case STRING -> { }
            }
            if (e.risk() == Risk.HIGH) {
                assertThat(e.description().length()).as("HIGH entry " + e.key() + " needs a real description").isGreaterThan(15);
            }
        }
        // HIGH classes called out by the product owner
        assertThat(entries).filteredOn(e -> e.key().startsWith("train.fees.") || e.key().startsWith("uam.otp.")
                || e.key().startsWith("payment.fareVerification.") || e.key().equals("train.refund.autoEnabled")
                || e.key().startsWith("ride.startOtp.") || e.key().equals("uam.loginMaxFailedAttempts"))
                .allMatch(e -> e.risk() == Risk.HIGH);
        assertThat(keys).doesNotContain("payment.platformCommissionPct");
        assertThat(entries).filteredOn(e -> e.valueType() == ValueType.ENUM).isNotEmpty();
    }

    @Test
    void theRealCatalogLoadsAndSeedsCleanly() throws Exception {
        String real = new String(getClass().getResourceAsStream("/config-definitions.json").readAllBytes(), StandardCharsets.UTF_8);
        var result = loaderFor(real).load();
        assertThat(result.inserted()).isGreaterThanOrEqualTo(40);
        int seeded = seeder.seed();
        long seedFalse = definitions.findAllActive().stream().filter(d -> !d.isSeedDefault()).count();
        assertThat(seeded).isEqualTo(definitions.findAllActive().size() - (int) seedFalse);
        assertThat(seedFalse).isGreaterThanOrEqualTo(1);
    }
}
