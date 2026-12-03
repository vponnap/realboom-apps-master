package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaStudioCaseService;
import com.railcab.config.qa.application.QaStudioCaseService.StudioPage;
import com.railcab.config.qa.application.QaStudioDraft;
import com.railcab.config.qa.application.QaStudioQuery;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaStudioAudit.Action;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaStudioCaseNotFoundException;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/** The Test Case Studio use cases with in-memory ports: numbers, versions, switches, export and the audit trail. */
class QaStudioCaseServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-26T10:00:00Z");
    private static final QaStudioAssertion STATUS_200 = new QaStudioAssertion("STATUS", null, null, List.of(200));

    private final QaFakes.Studio store = new QaFakes.Studio();
    private final QaFakes.Audit audit = new QaFakes.Audit();
    private final MutableClock clock = new MutableClock(NOW);
    private final QaStudioCaseService service = new QaStudioCaseService(store, audit, clock);

    private static QaStudioDraft draft(String name) {
        return new QaStudioDraft(name, "  d  ", " uam ", " users ", "REGRESSION", null, "QA_ADMIN", "GET", "/api/v1/uam/users",
                Map.of("page", "0"), Map.of("Accept", "application/json"), null, List.of(STATUS_200), null);
    }

    private static QaStudioDraft draftWith(String name, Boolean enabled, Long version) {
        return new QaStudioDraft(name, "d", "wallet", "", "SMOKE", enabled, "NONE", "POST", "/api/v1/wallet/x", null, null, "{\"a\":1}",
                List.of(STATUS_200, new QaStudioAssertion("MAX_TIME_MS", null, null, 500)), version);
    }

    // ---- create ----

    @Test
    void createGivesTheNextNumberAndStartsSwitchedOff() {
        QaStudioCase a = service.create(draft("Lists users"), "user-1");
        QaStudioCase b = service.create(draft("Reads a user"), "user-1");
        assertThat(a.tcId()).isEqualTo("ROU_ST_001");
        assertThat(b.tcId()).isEqualTo("ROU_ST_002");
        assertThat(a.number()).isEqualTo(1);
        assertThat(a.enabled()).isFalse();
        assertThat(a.version()).isZero();
        assertThat(a.createdBy()).isEqualTo("user-1");
        assertThat(a.updatedBy()).isEqualTo("user-1");
        assertThat(a.createdAt()).isEqualTo(NOW);
        assertThat(a.updatedAt()).isEqualTo(NOW);
        assertThat(java.util.UUID.fromString(a.id())).isNotNull();
    }

    @Test
    void createCleansTheTextAndKeepsTheRequest() {
        QaStudioCase c = service.create(draft("  Lists users  "), "u");
        assertThat(c.name()).isEqualTo("Lists users");
        assertThat(c.description()).isEqualTo("d");
        assertThat(c.module()).isEqualTo("uam");
        assertThat(c.subModule()).isEqualTo("users");
        assertThat(c.method()).isEqualTo("GET");
        assertThat(c.path()).isEqualTo("/api/v1/uam/users");
        assertThat(c.query()).containsEntry("page", "0");
        assertThat(c.headers()).containsEntry("Accept", "application/json");
        assertThat(c.body()).isNull();
        assertThat(c.assertions()).containsExactly(STATUS_200);
    }

    @Test
    void aBlankBodyAndMissingDescriptionAndMapsBecomeEmpty() {
        QaStudioDraft d = new QaStudioDraft("Name", null, "uam", null, "SMOKE", true, "NONE", "POST", "/api/x", null, null, "  ",
                List.of(STATUS_200), null);
        QaStudioCase c = service.create(d, "u");
        assertThat(c.body()).isNull();
        assertThat(c.description()).isEmpty();
        assertThat(c.subModule()).isEmpty();
        assertThat(c.query()).isEmpty();
        assertThat(c.headers()).isEmpty();
        assertThat(c.enabled()).isTrue();
    }

    @Test
    void anInvalidDraftIsNotStoredAndNotAudited() {
        QaStudioDraft bad = new QaStudioDraft("Name", "d", "uam", "", "SMOKE", true, "NONE", "GET", "/etc/passwd", null, null, null,
                List.of(STATUS_200), null);
        assertThatThrownBy(() -> service.create(bad, "u")).isInstanceOf(QaValidationException.class);
        assertThat(store.store).isEmpty();
        assertThat(audit.events).isEmpty();
        assertThat(store.counter).isZero();
    }

    @Test
    void createIsAudited() {
        QaStudioCase c = service.create(draft("Lists users"), "user-1");
        assertThat(audit.events).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo(Action.CREATED);
            assertThat(e.userId()).isEqualTo("user-1");
            assertThat(e.before()).isNull();
            assertThat(e.after()).isEqualTo(c);
        });
    }

    // ---- read ----

    @Test
    void getFindsOneAndAnUnknownIdIsNotFound() {
        QaStudioCase c = service.create(draft("Lists users"), "u");
        assertThat(service.get(c.id())).isEqualTo(c);
        assertThatThrownBy(() -> service.get("nope")).isInstanceOf(QaStudioCaseNotFoundException.class).hasMessage("QA studio case not found");
    }

    @Test
    void theListPagesByNumberAndFilters() {
        service.create(draft("Lists users"), "u");
        service.create(draftWith("Pay money", true, null), "u");
        service.create(draftWith("Read wallet", false, null), "u");
        StudioPage page = service.list(QaStudioCaseFilter.all(), 0, 2);
        assertThat(page.items()).extracting(QaStudioCase::number).containsExactly(1, 2);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(service.list(QaStudioCaseFilter.all(), 1, 2).items()).extracting(QaStudioCase::number).containsExactly(3);
        assertThat(service.list(QaStudioCaseFilter.all(), -3, 0).size()).isEqualTo(1);
        assertThat(service.list(QaStudioCaseFilter.all(), 0, 999).size()).isEqualTo(50);
        assertThat(service.list(QaStudioQuery.of("wallet", null, null, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(service.list(QaStudioQuery.of(null, null, "SMOKE", "true", null), 0, 10).items()).extracting(QaStudioCase::name)
                .containsExactly("Pay money");
        assertThat(service.list(QaStudioQuery.of(null, null, null, null, "money"), 0, 10).totalElements()).isEqualTo(1);
        assertThat(service.list(QaStudioQuery.of(null, null, null, null, "users"), 0, 10).totalElements()).isEqualTo(1);
    }

    // ---- update ----

    @Test
    void updateReplacesTheCaseKeepsTheNumberAndTheCreatorAndRaisesTheVersion() {
        QaStudioCase created = service.create(draft("Lists users"), "creator");
        clock.advance(Duration.ofMinutes(5));
        QaStudioCase changed = service.update(created.id(), draftWith("Pay money", true, 0L), "editor");
        assertThat(changed.id()).isEqualTo(created.id());
        assertThat(changed.tcId()).isEqualTo("ROU_ST_001");
        assertThat(changed.name()).isEqualTo("Pay money");
        assertThat(changed.module()).isEqualTo("wallet");
        assertThat(changed.method()).isEqualTo("POST");
        assertThat(changed.body()).isEqualTo("{\"a\":1}");
        assertThat(changed.enabled()).isTrue();
        assertThat(changed.version()).isEqualTo(1);
        assertThat(changed.createdBy()).isEqualTo("creator");
        assertThat(changed.createdAt()).isEqualTo(NOW);
        assertThat(changed.updatedBy()).isEqualTo("editor");
        assertThat(changed.updatedAt()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
        assertThat(audit.events).hasSize(2);
        assertThat(audit.events.get(1).action()).isEqualTo(Action.UPDATED);
        assertThat(audit.events.get(1).before()).isEqualTo(created);
        assertThat(audit.events.get(1).after()).isEqualTo(changed);
    }

    @Test
    void anUpdateWithoutAnEnabledFlagKeepsTheStoredOne() {
        QaStudioCase created = service.create(draftWith("Pay money", true, null), "u");
        assertThat(service.update(created.id(), draftWith("Pay more", null, 0L), "u").enabled()).isTrue();
        assertThat(service.update(created.id(), draftWith("Pay most", false, 1L), "u").enabled()).isFalse();
    }

    @Test
    void anUpdateWithAStaleVersionIsAConflictAndChangesNothing() {
        QaStudioCase created = service.create(draft("Lists users"), "u");
        service.update(created.id(), draftWith("Pay money", null, 0L), "u");
        assertThatThrownBy(() -> service.update(created.id(), draftWith("Other", null, 0L), "u")).isInstanceOf(QaConflictException.class)
                .hasMessageContaining("changed by someone else");
        assertThat(service.get(created.id()).name()).isEqualTo("Pay money");
        assertThat(audit.events).hasSize(2);
    }

    @Test
    void anUpdateNeedsTheVersionAndAValidDraftAndAnExistingCase() {
        QaStudioCase created = service.create(draft("Lists users"), "u");
        assertThatThrownBy(() -> service.update(created.id(), draftWith("Pay money", null, null), "u"))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.startsWith("version")));
        assertThatThrownBy(() -> service.update(created.id(), new QaStudioDraft("x", "d", "uam", "", "SMOKE", null, "NONE", "GET", "/api/x",
                null, null, null, List.of(STATUS_200), 0L), "u")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.update("nope", draftWith("Pay money", null, 0L), "u")).isInstanceOf(QaStudioCaseNotFoundException.class);
    }

    // ---- switch ----

    @Test
    void aCaseCanBeSwitchedOnAndOffAndEachSwitchIsAudited() {
        QaStudioCase created = service.create(draft("Lists users"), "u");
        clock.advance(Duration.ofMinutes(1));
        QaStudioCase on = service.setEnabled(created.id(), true, "switcher");
        assertThat(on.enabled()).isTrue();
        assertThat(on.version()).isEqualTo(1);
        assertThat(on.updatedBy()).isEqualTo("switcher");
        assertThat(on.updatedAt()).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
        assertThat(on.name()).isEqualTo(created.name());
        QaStudioCase off = service.setEnabled(created.id(), false, "switcher");
        assertThat(off.enabled()).isFalse();
        assertThat(audit.events).extracting(QaFakes.Audit.Event::action).containsExactly(Action.CREATED, Action.ENABLED, Action.DISABLED);
        assertThat(audit.events.get(1).before().enabled()).isFalse();
        assertThat(audit.events.get(1).after().enabled()).isTrue();
    }

    @Test
    void switchingNeedsAFlagAndAnExistingCase() {
        QaStudioCase created = service.create(draft("Lists users"), "u");
        assertThatThrownBy(() -> service.setEnabled(created.id(), null, "u")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.setEnabled("nope", true, "u")).isInstanceOf(QaStudioCaseNotFoundException.class);
        assertThat(audit.events).hasSize(1);
    }

    // ---- delete ----

    @Test
    void deleteRemovesTheCaseAuditsItAndNeverGivesTheNumberAgain() {
        QaStudioCase first = service.create(draft("Lists users"), "u");
        service.create(draft("Reads a user"), "u");
        service.delete(first.id(), "remover");
        assertThat(store.store).hasSize(1);
        assertThat(audit.events.get(2).action()).isEqualTo(Action.DELETED);
        assertThat(audit.events.get(2).before()).isEqualTo(first);
        assertThat(audit.events.get(2).after()).isNull();
        assertThat(audit.events.get(2).userId()).isEqualTo("remover");
        assertThat(service.create(draft("Third"), "u").tcId()).isEqualTo("ROU_ST_003");
        QaStudioCase last = service.list(QaStudioCaseFilter.all(), 0, 10).items().get(1);
        service.delete(last.id(), "remover");
        assertThat(service.create(draft("Fourth"), "u").tcId()).isEqualTo("ROU_ST_004");
        assertThatThrownBy(() -> service.delete("nope", "u")).isInstanceOf(QaStudioCaseNotFoundException.class);
        assertThatThrownBy(() -> service.get(first.id())).isInstanceOf(QaStudioCaseNotFoundException.class);
    }

    @Test
    void aNumberAboveNineNinetyNineKeepsGrowing() {
        store.counter = 999;
        assertThat(service.create(draft("Big"), "u").tcId()).isEqualTo("ROU_ST_1000");
    }

    // ---- export ----

    @Test
    void exportIsEveryEnabledCaseInNumberOrderWithItsBodyAndAssertions() {
        service.create(draft("Off one"), "u");
        QaStudioCase on1 = service.create(draftWith("On one", true, null), "u");
        QaStudioCase on2 = service.create(draftWith("On two", true, null), "u");
        List<QaStudioCase> exported = service.exportEnabled();
        assertThat(exported).extracting(QaStudioCase::id).containsExactly(on1.id(), on2.id());
        assertThat(exported.get(0).body()).isEqualTo("{\"a\":1}");
        assertThat(exported.get(0).assertions()).hasSize(2);
        service.setEnabled(on1.id(), false, "u");
        assertThat(service.exportEnabled()).extracting(QaStudioCase::id).containsExactly(on2.id());
    }

    @Test
    void exportStopsAtTwoThousandCases() {
        for (int i = 0; i < 2001; i++) {
            service.create(draftWith("Case number " + i, true, null), "u");
        }
        assertThat(service.exportEnabled()).hasSize(2000);
        assertThat(service.exportEnabled().get(1999).number()).isEqualTo(2000);
    }

    @Test
    void aFailureOfTheStoreIsNotAuditedAsDone() {
        store.failOnCreate = new IllegalStateException("db down");
        assertThatThrownBy(() -> service.create(draft("Lists users"), "u")).isInstanceOf(IllegalStateException.class);
        assertThat(audit.events).isEmpty();
    }
}
