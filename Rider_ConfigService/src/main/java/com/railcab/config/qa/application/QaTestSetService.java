package com.railcab.config.qa.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.config.qa.application.QaDashboardModels.TriggerResult;
import com.railcab.config.qa.domain.QaBuildRequest;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaJenkinsGateway;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetNotFoundException;
import com.railcab.config.qa.domain.QaTestSetRepository;
import com.railcab.config.qa.domain.QaTestSetValidator;
import com.railcab.config.qa.domain.QaTriggerDisabledException;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * Use cases of test sets and of starting a QA run from the portal. A run is started in Jenkins with the release name
 * already chosen, so the run that Jenkins later publishes lands in that release. Platform-wide data.
 */
@Service
public class QaTestSetService {

    /**
     * A test set as typed in.
     *
     * @param name          unique name
     * @param workspace     UI or API
     * @param suite         REGRESSION, SMOKE or OTHER
     * @param tagExpression Cucumber tag expression
     * @param description   free text
     * @param version       the version being edited (required on update, ignored on create)
     */
    public record Draft(String name, String workspace, String suite, String tagExpression, String description,
                        Long version) {
    }

    private final QaTestSetRepository testSets;
    private final QaJenkinsGateway jenkins;
    private final QaReleaseAllocator releases;
    private final Clock clock;

    public QaTestSetService(QaTestSetRepository testSets, QaJenkinsGateway jenkins, QaReleaseAllocator releases,
                            Clock clock) {
        this.testSets = testSets;
        this.jenkins = jenkins;
        this.releases = releases;
        this.clock = clock;
    }

    /** All test sets by name, at most {@link QaConstants#MAX_TEST_SETS}. */
    public List<QaTestSet> list() {
        return testSets.findAll(QaConstants.MAX_TEST_SETS);
    }

    /** @throws QaTestSetNotFoundException when no test set has this id */
    public QaTestSet get(String id) {
        return testSets.findById(id).orElseThrow(QaTestSetNotFoundException::new);
    }

    /**
     * Creates a test set.
     *
     * @param draft  what was typed in
     * @param userId the creator, from the token
     * @throws QaValidationException when a field is invalid
     * @throws QaConflictException   when the name is taken
     */
    public QaTestSet create(Draft draft, String userId) {
        QaTestSetValidator.validate(draft.name(), draft.workspace(), draft.suite(), draft.tagExpression(), draft.description());
        String name = draft.name().strip();
        if (testSets.findByName(name).isPresent()) {
            throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_NAME_TAKEN);
        }
        Instant now = clock.instant();
        return testSets.save(new QaTestSet(UUID.randomUUID().toString(), name, draft.workspace(), draft.suite(),
                draft.tagExpression().strip(), text(draft.description()), userId, now, now, null));
    }

    /**
     * Changes a test set.
     *
     * @throws QaValidationException     when a field is invalid or the version is missing
     * @throws QaTestSetNotFoundException when there is no such set
     * @throws QaConflictException       when the name is taken or the version is no longer current
     */
    public QaTestSet update(String id, Draft draft) {
        QaTestSetValidator.validate(draft.name(), draft.workspace(), draft.suite(), draft.tagExpression(), draft.description());
        if (draft.version() == null) {
            throw new QaValidationException(List.of("version: required (the version you loaded)"));
        }
        QaTestSet stored = get(id);
        String name = draft.name().strip();
        Optional<QaTestSet> sameName = testSets.findByName(name);
        if (sameName.isPresent() && !sameName.get().id().equals(id)) {
            throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_NAME_TAKEN);
        }
        return testSets.save(new QaTestSet(id, name, draft.workspace(), draft.suite(), draft.tagExpression().strip(),
                text(draft.description()), stored.createdBy(), stored.createdAt(), clock.instant(), draft.version()));
    }

    /** @throws QaTestSetNotFoundException when there is no such set */
    public void delete(String id) {
        if (!testSets.deleteById(id)) {
            throw new QaTestSetNotFoundException();
        }
    }

    /**
     * Starts a run of a test set.
     *
     * @param id          the set
     * @param environment where to run (never live or production)
     * @param userId      who starts it, from the token
     */
    public TriggerResult run(String id, String environment, String userId) {
        QaTestSet set = get(id);
        return start(set.workspace(), set.suite(), environment, set.tagExpression(), set.id(), userId);
    }

    /** Starts a run of any tag expression. */
    public TriggerResult trigger(String workspace, String suite, String environment, String tagExpression, String userId) {
        return start(workspace, suite, environment, tagExpression, null, userId);
    }

    private TriggerResult start(String workspace, String suite, String environment, String tagExpression, String testSetId,
                                String userId) {
        QaTestSetValidator.validateTrigger(workspace, suite, environment, tagExpression);
        if (!jenkins.enabled()) {
            throw new QaTriggerDisabledException();
        }
        String release = releases.next(environment, suite, clock.instant());
        Optional<String> queue = jenkins.start(new QaBuildRequest(workspace, environment, suite, tagExpression.strip(),
                release, testSetId, userId));
        return new TriggerResult(release, true, queue.orElse(null));
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }
}
