package com.railcab.config.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.support.TransactionOperations;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.ConfigValueValidator;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** First-run seeding of catalog defaults as GLOBAL values: insert-if-absent, idempotent, race-safe. */
class ConfigSeedingTest extends ConfigIntegrationTest {

    @Autowired
    private ConfigDefaultsSeeder seeder;
    @Autowired
    private SettingChangeService changes;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private ApplicationContext context;
    @Autowired
    private CatalogParser parser;
    @Autowired
    private ConfigValueValidator validator;
    @Autowired
    private ConfigDefinitionRepository definitions;
    @Autowired
    private TransactionOperations tx;

    @TempDir
    Path temp;

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private ConfigCatalogLoader loaderFor(Path file, boolean seedOnStartup) {
        ConfigServiceProperties props = new ConfigServiceProperties();
        props.getCatalog().setLocation(file.toUri().toString());
        props.setSeedDefaultsOnStartup(seedOnStartup);
        return new ConfigCatalogLoader(context, props, parser, validator, definitions, tx, seeder);
    }

    /** The test catalog with {@code edit} applied to its definitions array, written to a temp file. */
    private Path catalog(java.util.function.Consumer<ArrayNode> edit) throws Exception {
        JsonNode root = json.readTree(getClass().getResourceAsStream("/test-config-definitions.json"));
        edit.accept((ArrayNode) root.get("definitions"));
        Path file = Files.createTempFile(temp, "catalog", ".json");
        Files.writeString(file, root.toString());
        return file;
    }

    @Test
    void firstStartSeedsEveryActiveKeyWithItsDefaultAndASeedHistoryRow() {
        assertThat(seeder.seed()).isEqualTo(10);

        assertThat(count("select count(*) from config_value where scope_type = 'GLOBAL' and status = 'ACTIVE'")).isEqualTo(10);
        assertThat(count("select count(*) from config_value where scope_type = 'CITY'")).isZero();
        assertThat(count("select count(*) from config_value_history where action = 'SEED' and maker = 'system' and checker is null"))
                .isEqualTo(10);
        assertThat(count("select count(distinct version) from config_value_history")).isEqualTo(10);
        assertThat(count("select count(*) from config_value where set_by = 'system' and reason = 'initial default'")).isEqualTo(10);
        assertThat(count("select count(*) from config_outbox where published_at is null")).isEqualTo(10);
        assertThat(workflow.calls()).isEmpty();

        var v = resolver.resolveOne("t.lowDecimal", "BLR");
        assertThat(v.value()).isEqualTo("1.5");
        assertThat(v.source()).isEqualTo(SettingResolver.Source.GLOBAL);
        assertThat(resolver.resolveOne("t.radii", null).value()).isEqualTo("[1,2]");
        // HIGH settings are seeded too, without maker-checker
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("5");
    }

    @Test
    void aSecondStartChangesNothing() {
        seeder.seed();
        long counter = jdbc.queryForObject("select current_version from config_version_counter", Long.class);

        assertThat(seeder.seed()).isZero();

        assertThat(count("select count(*) from config_value")).isEqualTo(10);
        assertThat(count("select count(*) from config_value_history")).isEqualTo(10);
        assertThat(count("select count(*) from config_outbox")).isEqualTo(10);
        assertThat(jdbc.queryForObject("select current_version from config_version_counter", Long.class)).isEqualTo(counter);
    }

    @Test
    void aManuallyChangedValueSurvivesARestart() {
        seeder.seed();
        ChangeOutcome outcome = changes.set("t.lowInt", ScopeType.GLOBAL, null, "42", "tuned", null, ADMIN);
        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);

        seeder.seed();

        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("42");
        assertThat(jdbc.queryForObject("select set_by from config_value where setting_key = 't.lowInt'", String.class))
                .isEqualTo("admin-1");
    }

    @Test
    void aKeyAddedToTheCatalogLaterIsSeededOnTheNextStart() throws Exception {
        seeder.seed();
        Path withNew = catalog(defs -> ((ObjectNode) defs.addObject()).put("key", "t.added").put("valueType", "INT")
                .put("defaultValue", 7).put("category", "Test").put("description", "new").put("risk", "LOW")
                .put("cityOverridable", false));

        loaderFor(withNew, true).run(null);

        assertThat(resolver.resolveOne("t.added", null).value()).isEqualTo("7");
        assertThat(count("select count(*) from config_value")).isEqualTo(11);
        assertThat(count("select count(*) from config_value_history where action = 'SEED'")).isEqualTo(11);
    }

    @Test
    void aKeyRemovedFromTheCatalogBecomesInactiveAndKeepsItsValue() throws Exception {
        seeder.seed();
        changes.set("t.label", ScopeType.GLOBAL, null, "custom", "x", null, ADMIN);
        Path without = catalog(defs -> {
            for (int i = 0; i < defs.size(); i++) {
                if ("t.label".equals(defs.get(i).get("key").asText())) {
                    defs.remove(i);
                    break;
                }
            }
        });

        loaderFor(without, true).run(null);

        assertThat(definitions.findByKey("t.label").orElseThrow().isActive()).isFalse();
        assertThat(jdbc.queryForObject("select value from config_value where setting_key = 't.label'", String.class))
                .isEqualTo("custom");
        assertThat(resolver.resolve(null, List.of("t.label")).unknownKeys()).containsExactly("t.label");
    }

    @Test
    void concurrentSeedingDoesNotFailAndSeedsEachKeyOnce() throws Exception {
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> seeder.seed()));
            }
            int total = 0;
            for (Future<Integer> f : results) {
                total += f.get(60, TimeUnit.SECONDS);
            }
            assertThat(total).isEqualTo(10);
            assertThat(count("select count(*) from config_value")).isEqualTo(10);
            assertThat(count("select count(*) from config_value_history where action = 'SEED'")).isEqualTo(10);
            assertThat(count("select count(distinct version) from config_value_history")).isEqualTo(10);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void anEntryWithSeedFalseIsSkipped() throws Exception {
        Path skipped = catalog(defs -> ((ObjectNode) defs.addObject()).put("key", "t.decision").put("valueType", "STRING")
                .put("defaultValue", "needs-decision").put("category", "Test").put("description", "needs a business decision")
                .put("risk", "LOW").put("cityOverridable", false).put("seed", false));

        loaderFor(skipped, true).run(null);

        assertThat(count("select count(*) from config_value where setting_key = 't.decision'")).isZero();
        assertThat(count("select count(*) from config_value")).isEqualTo(10);
        assertThat(definitions.findByKey("t.decision").orElseThrow().isSeedDefault()).isFalse();
        assertThat(resolver.resolveOne("t.decision", null).source()).isEqualTo(SettingResolver.Source.DEFAULT);
    }

    @Test
    void seedingCanBeSwitchedOffByProperty() throws Exception {
        Path file = catalog(defs -> { });

        loaderFor(file, false).run(null);

        assertThat(count("select count(*) from config_value")).isZero();
        assertThat(count("select count(*) from config_value_history")).isZero();
    }
}
