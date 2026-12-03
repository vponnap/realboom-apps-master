package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaDashboardModels.TriggerResult;
import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.application.QaTestSetService;
import com.railcab.config.qa.application.QaTestSetService.Draft;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetNotFoundException;
import com.railcab.config.qa.domain.QaTriggerDisabledException;
import com.railcab.config.qa.domain.QaTriggerUnavailableException;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/** Test sets and starting a run from the portal, with in-memory ports and a Jenkins double. */
class QaTestSetServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-26T10:00:00Z");

    private final QaFakes.TestSets sets = new QaFakes.TestSets();
    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final QaFakes.Jenkins jenkins = new QaFakes.Jenkins();
    private final MutableClock clock = new MutableClock(NOW);
    private final QaTestSetService service = new QaTestSetService(sets, jenkins, new QaReleaseAllocator(runs), clock);

    private static Draft draft(String name) {
        return new Draft(name, "UI", "SMOKE", "@smoke and @wallet", "Wallet smoke tests", null);
    }

    // ---- create / read ----

    @Test
    void createStoresTheSetWithTheCreatorAndTheTimes() {
        QaTestSet created = service.create(draft("  Wallet smoke  "), "user-1");
        assertThat(created.name()).isEqualTo("Wallet smoke");
        assertThat(created.createdBy()).isEqualTo("user-1");
        assertThat(created.createdAt()).isEqualTo(NOW);
        assertThat(created.updatedAt()).isEqualTo(NOW);
        assertThat(created.version()).isZero();
        assertThat(java.util.UUID.fromString(created.id())).isNotNull();
        assertThat(service.get(created.id())).isEqualTo(created);
        assertThat(service.list()).containsExactly(created);
    }

    @Test
    void theDescriptionIsOptionalAndTheTagExpressionIsTrimmed() {
        QaTestSet created = service.create(new Draft("Plain", "API", "OTHER", "  @a  ", null, null), "u");
        assertThat(created.description()).isEmpty();
        assertThat(created.tagExpression()).isEqualTo("@a");
    }

    @Test
    void anInvalidSetIsNotStored() {
        assertThatThrownBy(() -> service.create(new Draft("ab", "UI", "SMOKE", "not a tag", null, null), "u"))
                .isInstanceOf(QaValidationException.class);
        assertThat(sets.store).isEmpty();
    }

    @Test
    void aNameCannotBeUsedTwice() {
        service.create(draft("Wallet smoke"), "u");
        assertThatThrownBy(() -> service.create(draft("Wallet smoke"), "u")).isInstanceOf(QaConflictException.class)
                .hasMessage("A QA test set with this name already exists");
        assertThat(sets.store).hasSize(1);
    }

    @Test
    void anUnknownSetIsNotFound() {
        assertThatThrownBy(() -> service.get("nope")).isInstanceOf(QaTestSetNotFoundException.class);
        assertThatThrownBy(() -> service.delete("nope")).isInstanceOf(QaTestSetNotFoundException.class);
        assertThatThrownBy(() -> service.update("nope", new Draft("Name", "UI", "SMOKE", "@a", null, 0L)))
                .isInstanceOf(QaTestSetNotFoundException.class);
    }

    // ---- update ----

    @Test
    void updateChangesTheFieldsKeepsTheCreatorAndRaisesTheVersion() {
        QaTestSet created = service.create(draft("Wallet smoke"), "user-1");
        clock.advance(Duration.ofMinutes(5));
        QaTestSet changed = service.update(created.id(), new Draft("Wallet regression", "UI", "REGRESSION", "@wallet", "d", 0L));
        assertThat(changed.id()).isEqualTo(created.id());
        assertThat(changed.name()).isEqualTo("Wallet regression");
        assertThat(changed.suite()).isEqualTo("REGRESSION");
        assertThat(changed.createdBy()).isEqualTo("user-1");
        assertThat(changed.createdAt()).isEqualTo(NOW);
        assertThat(changed.updatedAt()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
        assertThat(changed.version()).isEqualTo(1);
    }

    @Test
    void updatingWithAnOldVersionIsAConflict() {
        QaTestSet created = service.create(draft("Wallet smoke"), "u");
        service.update(created.id(), new Draft("Wallet smoke", "UI", "SMOKE", "@wallet", null, 0L));
        assertThatThrownBy(() -> service.update(created.id(), new Draft("Wallet smoke", "UI", "SMOKE", "@x", null, 0L)))
                .isInstanceOf(QaConflictException.class).hasMessageContaining("changed by someone else");
    }

    @Test
    void updateNeedsTheVersionYouLoaded() {
        QaTestSet created = service.create(draft("Wallet smoke"), "u");
        assertThatThrownBy(() -> service.update(created.id(), draft("Wallet smoke")))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.startsWith("version")));
    }

    @Test
    void updateCannotTakeTheNameOfAnotherSetButMayKeepItsOwn() {
        QaTestSet a = service.create(draft("Set A"), "u");
        service.create(draft("Set B"), "u");
        assertThatThrownBy(() -> service.update(a.id(), new Draft("Set B", "UI", "SMOKE", "@a", null, 0L)))
                .isInstanceOf(QaConflictException.class);
        assertThat(service.update(a.id(), new Draft("Set A", "UI", "SMOKE", "@b", null, 0L)).tagExpression()).isEqualTo("@b");
    }

    @Test
    void updateValidatesLikeCreate() {
        QaTestSet a = service.create(draft("Set A"), "u");
        assertThatThrownBy(() -> service.update(a.id(), new Draft("Set A", "WEB", "SMOKE", "@a", null, 0L)))
                .isInstanceOf(QaValidationException.class);
    }

    // ---- delete ----

    @Test
    void deleteRemovesTheSet() {
        QaTestSet a = service.create(draft("Set A"), "u");
        service.delete(a.id());
        assertThat(service.list()).isEmpty();
    }

    // ---- run a set ----

    @Test
    void runningASetStartsJenkinsWithTheSetsTagsAndANewRelease() {
        QaTestSet set = service.create(draft("Wallet smoke"), "creator");
        TriggerResult result = service.run(set.id(), "qa", "runner");
        assertThat(result.queued()).isTrue();
        assertThat(result.release()).isEqualTo("QA_SMOKE_OCT26_R1");
        assertThat(result.queueUrl()).isEqualTo("https://jenkins.example/queue/item/9/");
        assertThat(jenkins.started).hasSize(1);
        var request = jenkins.started.get(0);
        assertThat(request.workspace()).isEqualTo("UI");
        assertThat(request.environment()).isEqualTo("qa");
        assertThat(request.suite()).isEqualTo("SMOKE");
        assertThat(request.tagExpression()).isEqualTo("@smoke and @wallet");
        assertThat(request.release()).isEqualTo("QA_SMOKE_OCT26_R1");
        assertThat(request.testSetId()).isEqualTo(set.id());
        assertThat(request.triggeredBy()).isEqualTo("runner");
    }

    @Test
    void theRoundFollowsTheReleasesAlreadyStoredForTheDay() {
        QaService recorder = new QaService(runs, new com.railcab.config.qa.domain.QaDocumentRepository() {
            @Override
            public void save(com.railcab.config.qa.domain.QaDocument document) {
            }

            @Override
            public java.util.Optional<com.railcab.config.qa.domain.QaDocument> findByName(String name) {
                return java.util.Optional.empty();
            }

            @Override

            public boolean deleteByName(String name) {

                return false;

            }


            @Override
            public List<com.railcab.config.qa.domain.QaDocumentInfo> findInfos(String category, int limit) {
                return List.of();
            }
        }, new QaFakes.TestCases(), new QaReleaseAllocator(runs), QaFakes.endpoints(), clock);
        recorder.record(new QaRunCommand("qa", "@smoke", "j", 1, null, NOW.minusSeconds(3600), 1L, null, null, "SMOKE", "UI", null,
                null, null, List.of()));
        QaTestSet set = service.create(draft("Wallet smoke"), "u");
        assertThat(service.run(set.id(), "qa", "u").release()).isEqualTo("QA_SMOKE_OCT26_R2");
    }

    @Test
    void aSetCannotBeRunInLiveOrProduction() {
        QaTestSet set = service.create(draft("Wallet smoke"), "u");
        for (String env : new String[] {"live", "production", "nowhere", null}) {
            assertThatThrownBy(() -> service.run(set.id(), env, "u")).isInstanceOf(QaValidationException.class);
        }
        assertThat(jenkins.started).isEmpty();
    }

    @Test
    void runningAnUnknownSetIsNotFound() {
        assertThatThrownBy(() -> service.run("nope", "qa", "u")).isInstanceOf(QaTestSetNotFoundException.class);
    }

    // ---- free trigger ----

    @Test
    void anyTagExpressionCanBeStartedWithoutATestSet() {
        TriggerResult result = service.trigger("API", "REGRESSION", "uat", "@regression and not @slow", "runner");
        assertThat(result.release()).isEqualTo("UAT_REG_OCT26_R1");
        assertThat(jenkins.started.get(0).testSetId()).isNull();
        assertThat(jenkins.started.get(0).workspace()).isEqualTo("API");
    }

    @Test
    void aBadTriggerIsRefusedBeforeJenkinsIsAsked() {
        assertThatThrownBy(() -> service.trigger("UI", "SMOKE", "qa", "@a; reboot", "u")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.trigger("UI", "SMOKE", "live", "@smoke", "u")).isInstanceOf(QaValidationException.class);
        assertThat(jenkins.started).isEmpty();
    }

    @Test
    void whenStartingRunsIsSwitchedOffNothingIsStarted() {
        jenkins.enabled = false;
        assertThatThrownBy(() -> service.trigger("UI", "SMOKE", "qa", "@smoke", "u")).isInstanceOf(QaTriggerDisabledException.class)
                .hasMessage("Starting QA runs from the portal is not switched on");
        assertThat(jenkins.started).isEmpty();
    }

    @Test
    void aJenkinsFailureIsNotHiddenAndIsNotRetried() {
        QaFakes.Jenkins down = QaFakes.Jenkins.failing();
        QaTestSetService failing = new QaTestSetService(sets, down, new QaReleaseAllocator(runs), clock);
        assertThatThrownBy(() -> failing.trigger("UI", "SMOKE", "qa", "@smoke", "u")).isInstanceOf(QaTriggerUnavailableException.class);
        assertThat(down.started).isEmpty();
    }

    @Test
    void aMissingQueueAddressIsNullNotAnError() {
        jenkins.queueUrl = null;
        TriggerResult result = service.trigger("UI", "SMOKE", "qa", "@smoke", "u");
        assertThat(result.queued()).isTrue();
        assertThat(result.queueUrl()).isNull();
    }
}
