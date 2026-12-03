package com.railcab.config.qa.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaStudioAudit;
import com.railcab.config.qa.domain.QaStudioAudit.Action;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaStudioCaseNotFoundException;
import com.railcab.config.qa.domain.QaStudioCaseRepository;
import com.railcab.config.qa.domain.QaStudioSlice;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * Use cases of the Test Case Studio: single-request API test cases written in the portal and run by Jenkins. Every
 * change is checked like the runner will check it, stored with an optimistic lock, and reported to the audit port with the
 * case as it was and as it is. Platform-wide data.
 */
@Service
public class QaStudioCaseService {

    private final QaStudioCaseRepository cases;
    private final QaStudioAudit audit;
    private final Clock clock;

    public QaStudioCaseService(QaStudioCaseRepository cases, QaStudioAudit audit, Clock clock) {
        this.cases = cases;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * One page of cases by case number.
     *
     * @param filter the checked filter
     * @param page   zero-based page
     * @param size   requested size, clamped to 1..50
     */
    public StudioPage list(QaStudioCaseFilter filter, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), QaConstants.MAX_PAGE_SIZE);
        QaStudioSlice slice = cases.search(filter, safePage, safeSize);
        return new StudioPage(slice.items(), safePage, safeSize, slice.totalElements(),
                (int) Math.ceil(slice.totalElements() / (double) safeSize));
    }

    /** One page of the list. */
    public record StudioPage(List<QaStudioCase> items, int page, int size, long totalElements, int totalPages) {
    }

    /** @throws QaStudioCaseNotFoundException when no case has this id */
    public QaStudioCase get(String id) {
        return cases.findById(id).orElseThrow(QaStudioCaseNotFoundException::new);
    }

    /**
     * Creates a case; the server gives it the next case number. A new case starts switched off unless the draft says on.
     *
     * @param draft  what was typed in
     * @param userId the creator, from the token
     * @throws QaValidationException when the draft breaks a rule
     */
    public QaStudioCase create(QaStudioDraft draft, String userId) {
        QaStudioCaseValidator.validate(draft);
        Instant now = clock.instant();
        QaStudioCase created = cases.create(build(UUID.randomUUID().toString(), 0, draft, Boolean.TRUE.equals(draft.enabled()), null,
                userId, now, userId, now));
        audit.record(Action.CREATED, userId, null, created);
        return created;
    }

    /**
     * Replaces a case. The case number and the creator stay; the draft must carry the version it was loaded with.
     *
     * @throws QaValidationException      when the draft breaks a rule or has no version
     * @throws QaStudioCaseNotFoundException when there is no such case
     * @throws QaConflictException        when the version is no longer the stored one
     */
    public QaStudioCase update(String id, QaStudioDraft draft, String userId) {
        QaStudioCaseValidator.validate(draft);
        if (draft.version() == null) {
            throw new QaValidationException(List.of("version: required (the version you loaded)"));
        }
        QaStudioCase before = get(id);
        boolean enabled = draft.enabled() == null ? before.enabled() : draft.enabled();
        QaStudioCase updated = cases.update(build(id, before.number(), draft, enabled, draft.version(),
                before.createdBy(), before.createdAt(), userId, clock.instant()));
        audit.record(Action.UPDATED, userId, before, updated);
        return updated;
    }

    /**
     * Switches a case on or off.
     *
     * @throws QaValidationException      when {@code enabled} is missing
     * @throws QaStudioCaseNotFoundException when there is no such case
     * @throws QaConflictException        when someone changed the case at the same moment
     */
    public QaStudioCase setEnabled(String id, Boolean enabled, String userId) {
        if (enabled == null) {
            throw new QaValidationException(List.of("enabled: required (true or false)"));
        }
        QaStudioCase before = get(id);
        QaStudioCase updated = cases.update(before.withEnabled(enabled, userId, clock.instant()));
        audit.record(enabled ? Action.ENABLED : Action.DISABLED, userId, before, updated);
        return updated;
    }

    /**
     * Deletes a case; its number is never given out again.
     *
     * @throws QaStudioCaseNotFoundException when there is no such case
     */
    public void delete(String id, String userId) {
        QaStudioCase before = get(id);
        if (!cases.deleteById(id)) {
            throw new QaStudioCaseNotFoundException();
        }
        audit.record(Action.DELETED, userId, before, null);
    }

    /** Every enabled case by case number, at most {@link QaConstants#MAX_STUDIO_EXPORT}, for the Jenkins runner. */
    public List<QaStudioCase> exportEnabled() {
        return cases.findEnabled(QaConstants.MAX_STUDIO_EXPORT);
    }

    private static QaStudioCase build(String id, int number, QaStudioDraft d, boolean enabled, Long version,
                                      String createdBy, Instant createdAt, String updatedBy, Instant updatedAt) {
        return new QaStudioCase(id, number, d.name().strip(), d.description() == null ? "" : d.description().strip(),
                d.module().strip(), d.subModule() == null ? "" : d.subModule().strip(), d.suite(), enabled, d.auth(), d.method(),
                d.path(), copy(d.query()), copy(d.headers()), d.body() == null || d.body().isBlank() ? null : d.body(),
                List.copyOf(d.assertions()), version, createdBy, createdAt, updatedBy, updatedAt);
    }

    private static Map<String, String> copy(Map<String, String> source) {
        return source == null ? new LinkedHashMap<>() : new LinkedHashMap<>(source);
    }
}
