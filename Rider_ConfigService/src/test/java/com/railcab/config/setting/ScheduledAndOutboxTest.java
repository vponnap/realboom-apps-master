package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.railcab.config.outbox.ConfigOutboxRelayService;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValueHistory;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** Scheduled changes (controllable clock) and the outbox relay. */
class ScheduledAndOutboxTest extends ConfigIntegrationTest {

    @Autowired
    private SettingChangeService changes;
    @Autowired
    private ScheduledActivationService activation;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private ConfigValueHistoryRepository history;
    @Autowired
    private ConfigOutboxRelayService relay;
    @Autowired
    private ChangesFeedService feed;

    @Test
    void aFutureChangeIsStoredAsScheduledAndActivatedWhenDue() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "now", null, ADMIN);
        Instant when = clock.instant().plus(Duration.ofHours(6));

        ChangeOutcome outcome = changes.set("t.lowInt", ScopeType.GLOBAL, null, "50", "evening rush", when, ADMIN);

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.SCHEDULED);
        assertThat(outcome.version()).isNull();
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("20");
        assertThat(jdbc.queryForObject("select count(*) from config_value_history", Integer.class)).isEqualTo(1);

        clock.advance(Duration.ofHours(5));
        assertThat(activation.activateDue()).isZero();
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("20");

        clock.advance(Duration.ofHours(2));
        assertThat(activation.activateDue()).isEqualTo(1);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("50");
        assertThat(activation.activateDue()).isZero();

        ConfigValueHistory h = history.findRecent("t.lowInt", 1).get(0);
        assertThat(h.getAction().name()).isEqualTo("SCHEDULED_ACTIVATED");
        assertThat(h.getOldValue()).isEqualTo("20");
        assertThat(h.getNewValue()).isEqualTo("50");
        assertThat(h.getMaker()).isEqualTo("admin-1");
        assertThat(h.getEffectiveFrom()).isEqualTo(when);
        assertThat(h.getVersion()).isEqualTo(3); // scheduling itself consumed version 2 (versions may skip)
        assertThat(jdbc.queryForObject("select count(*) from config_outbox", Integer.class)).isEqualTo(2);
    }

    @Test
    void aScheduledValueOnAScopeWithNoValueCreatesAScheduledRowWithNothingInForce() {
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "33", "later", clock.instant().plus(Duration.ofDays(1)), ADMIN);

        assertThat(jdbc.queryForObject("select status from config_value where setting_key = 't.lowInt'", String.class))
                .isEqualTo("SCHEDULED");
        assertThat(resolver.resolveOne("t.lowInt", "BLR").source()).isEqualTo(SettingResolver.Source.DEFAULT);
        assertThat(feed.since(0).changes()).isEmpty();

        clock.advance(Duration.ofDays(2));
        activation.activateDue();
        assertThat(resolver.resolveOne("t.lowInt", "BLR").value()).isEqualTo("33");
        assertThat(feed.since(0).changes()).hasSize(1);
    }

    @Test
    void activatingTwiceOrConcurrentlyActivatesOnce() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "50", "x", clock.instant().plus(Duration.ofHours(1)), ADMIN);
        clock.advance(Duration.ofHours(2));
        assertThat(changes.activatePending("t.lowInt", ScopeType.GLOBAL, "")).isTrue();
        assertThat(changes.activatePending("t.lowInt", ScopeType.GLOBAL, "")).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from config_value_history", Integer.class)).isEqualTo(1);
    }

    @Test
    void aScheduledRemovalDeletesTheOverrideWhenDue() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "35", "b", null, ADMIN);
        // removal is immediate by API; schedule via the apply path to exercise the REMOVE branch of activation
        changes.apply(new ChangeModels.ApplyCommand("t.lowInt", ScopeType.CITY, "BLR",
                com.railcab.config.setting.model.ChangeAction.REMOVE, null, "end of promo", "admin-1", null, null,
                clock.instant().plus(Duration.ofHours(1)), null));
        assertThat(resolver.resolveOne("t.lowInt", "BLR").value()).isEqualTo("35");

        clock.advance(Duration.ofHours(2));
        activation.activateDue();

        assertThat(resolver.resolveOne("t.lowInt", "BLR").value()).isEqualTo("20");
    }

    @Test
    void theRelayPublishesInOrderAndMarksEventsPublished() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "30", "b", null, ADMIN);

        assertThat(relay.relay()).isEqualTo(2);

        assertThat(events.messages()).hasSize(2);
        assertThat(events.lastChannel()).isEqualTo("rider:config:changed");
        assertThat(events.messages().get(0)).isEqualTo("{\"version\":1,\"keys\":[\"t.lowInt\"],\"scopeType\":\"GLOBAL\",\"scopeId\":\"\"}");
        assertThat(events.messages().get(1)).contains("\"version\":2").contains("\"scopeType\":\"CITY\"").contains("\"scopeId\":\"BLR\"");
        assertThat(jdbc.queryForObject("select count(*) from config_outbox where published_at is null", Integer.class)).isZero();
        assertThat(relay.relay()).isZero();
    }

    @Test
    void redisBeingDownNeverFailsAChangeAndTheEventStaysInTheOutbox() {
        events.setFailing(true);

        ChangeOutcome outcome = changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(relay.relay()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from config_outbox where published_at is null", Integer.class)).isEqualTo(1);

        events.setFailing(false);
        assertThat(relay.relay()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from config_outbox where published_at is null", Integer.class)).isZero();
    }

    @Test
    void theChangesFeedListsWhatChangedAfterAVersion() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowDecimal", ScopeType.CITY, "DEL", "2", "b", null, ADMIN);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "21", "c", null, ADMIN);

        var after1 = feed.since(1);
        assertThat(after1.currentVersion()).isEqualTo(3);
        assertThat(after1.changes()).extracting(ChangesFeedService.ChangedKey::version).containsExactly(2L, 3L);
        assertThat(after1.changes().get(0).key()).isEqualTo("t.lowDecimal");
        assertThat(after1.changes().get(0).scopeId()).isEqualTo("DEL");
        assertThat(feed.since(3).changes()).isEmpty();
        assertThat(feed.since(-5).changes()).hasSize(3);
    }
}
