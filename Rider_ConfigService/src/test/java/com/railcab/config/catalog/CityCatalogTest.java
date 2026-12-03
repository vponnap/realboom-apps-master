package com.railcab.config.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.support.TransactionOperations;

import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.setting.ConfigValueValidator;

import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.setting.SettingResolver;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** Section 7.3 in the real catalog, and the {@code "active": false} flag that retires a setting. */
class CityCatalogTest extends ConfigIntegrationTest {

    @Autowired
    private CatalogParser parser;
    @Autowired
    private ConfigDefinitionRepository definitions;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private ConfigValueValidator validator;
    @Autowired
    private ConfigDefaultsSeeder seeder;
    @Autowired
    private TransactionOperations tx;
    @Autowired
    private ApplicationContext context;
    @TempDir
    Path temp;

    private Map<String, CatalogEntry> realCatalog() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/config-definitions.json")) {
            return parser.parse(in).stream().collect(Collectors.toMap(CatalogEntry::key, Function.identity()));
        }
    }

    @Test
    void theNewCitySettingsAreDefinedAsAgreed() throws Exception {
        Map<String, CatalogEntry> c = realCatalog();
        Object[][] expected = {
                {"dispatch.searchRadiiKmByVehicleType", ValueType.JSON, "{}", Risk.HIGH, "rider-dispatch"},
                {"dispatch.maxPickupDistanceKm", ValueType.DECIMAL, "20", Risk.HIGH, "rider-dispatch"},
                {"dispatch.restrictToCityDrivers", ValueType.BOOLEAN, "false", Risk.HIGH, "rider-dispatch"},
                {"dispatch.maxPickupEtaMinutes", ValueType.INT, "0", Risk.HIGH, "rider-dispatch"},
                {"dispatch.avgPickupSpeedKmph", ValueType.DECIMAL, "20", Risk.LOW, "rider-dispatch"},
                {"dispatch.airportQueue.enabled", ValueType.BOOLEAN, "false", Risk.HIGH, "rider-dispatch"},
                {"geo.nearbyDisplayRadiusKm", ValueType.DECIMAL, "3", Risk.LOW, "rider-location"},
                {"ride.serviceability.enforce", ValueType.BOOLEAN, "false", Risk.HIGH, "rider-ride"},
                {"ride.dropOutsideArea", ValueType.ENUM, "ALLOW", Risk.HIGH, "rider-ride"},
                {"pricing.zones.enabled", ValueType.BOOLEAN, "false", Risk.HIGH, "rider-pricing"},
                {"pricing.outsideArea.perKmFee", ValueType.DECIMAL, "0", Risk.HIGH, "rider-pricing"},
                {"pricing.longPickup.freeKm", ValueType.DECIMAL, "0", Risk.HIGH, "rider-pricing"},
                {"pricing.longPickup.perKmFee", ValueType.DECIMAL, "0", Risk.HIGH, "rider-pricing"},
                {"pricing.longPickup.maxFee", ValueType.DECIMAL, "0", Risk.HIGH, "rider-pricing"},
        };
        for (Object[] row : expected) {
            CatalogEntry e = c.get((String) row[0]);
            assertThat(e).as((String) row[0]).isNotNull();
            assertThat(e.valueType()).as(e.key()).isEqualTo(row[1]);
            assertThat(e.defaultValue()).as(e.key()).isEqualTo(row[2]);
            assertThat(e.risk()).as(e.key()).isEqualTo(row[3]);
            assertThat(e.ownerService()).as(e.key()).isEqualTo(row[4]);
            assertThat(e.cityOverridable()).as(e.key()).isTrue();
            assertThat(e.active()).as(e.key()).isTrue();
        }
        assertThat(c.get("ride.dropOutsideArea").enumValues()).containsExactly("ALLOW", "ALLOW_WITH_FEE", "BLOCK");

        CatalogEntry radii = c.get("dispatch.searchRadiiKm");
        assertThat(radii.risk()).isEqualTo(Risk.HIGH);
        assertThat(radii.cityOverridable()).isTrue();
        assertThat(radii.consumerReadiness()).isEqualTo("read live");
        assertThat(c.get("pricing.nightStart").consumerReadiness()).isEqualTo("read live");
        assertThat(c.get("pricing.nightEnd").consumerReadiness()).isEqualTo("read live");
        assertThat(c.get("platform.rideSearchRadiusKm").active()).isFalse();
    }

    @Test
    void anInactiveEntryIsStoredInactiveAndCannotBeResolvedAndComesBackWhenReactivated() throws Exception {
        String entry = "{\"key\":\"x.old\",\"valueType\":\"INT\",\"defaultValue\":5,\"category\":\"C\","
                + "\"description\":\"retired\",\"risk\":\"LOW\",\"ownerService\":\"x\"%s}";
        CatalogEntry retired = parser.parse(stream("{\"definitions\":[" + entry.formatted(",\"active\":false") + "]}")).get(0);
        assertThat(retired.active()).isFalse();
        assertThat(parser.toDefinition(retired).isActive()).isFalse();
        assertThat(parser.parse(stream("{\"definitions\":[" + entry.formatted("") + "]}")).get(0).active()).isTrue();

        // through the loader: stored inactive (kept, not deleted), unknown to the resolver, reactivated later
        String file = "{\"definitions\":[" + entry.formatted(",\"active\":false") + "]}";
        assertThat(loaderFor(file).load().inserted()).isEqualTo(1);
        assertThat(definitions.findByKey("x.old").orElseThrow().isActive()).isFalse();
        assertThat(resolver.resolve(null, List.of("x.old")).unknownKeys()).containsExactly("x.old");
        assertThat(loaderFor(file).load().updated()).isZero();
        assertThat(loaderFor("{\"definitions\":[" + entry.formatted("") + "]}").load().updated()).isEqualTo(1);
        assertThat(definitions.findByKey("x.old").orElseThrow().isActive()).isTrue();
        assertThat(resolver.resolve(null, List.of("x.old")).values().get("x.old").value()).isEqualTo("5");
    }

    private ConfigCatalogLoader loaderFor(String jsonText) throws Exception {
        Path file = Files.createTempFile(temp, "catalog", ".json");
        Files.writeString(file, jsonText);
        ConfigServiceProperties props = new ConfigServiceProperties();
        props.getCatalog().setLocation(file.toUri().toString());
        return new ConfigCatalogLoader(context, props, parser, validator, definitions, tx, seeder);
    }

    private static InputStream stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }
}
