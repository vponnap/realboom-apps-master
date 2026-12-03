package com.rider.onboardingservice.repository;

import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Persistence port for {@code onboarding_submissions}. See OnboardingTypeRepository's javadoc for the pattern. */
public interface OnboardingSubmissionRepository {

    OnboardingSubmissionEntity save(OnboardingSubmissionEntity submission);

    Optional<OnboardingSubmissionEntity> findById(String id);

    /**
     * The oldest submission of {@code typeCode} for {@code subjectId} in exactly the organization {@code tenantId}
     * (null = submissions with no organization). Used to make recording a completed signup idempotent per organization.
     */
    Optional<OnboardingSubmissionEntity> findByTypeCodeAndSubjectIdAndTenantId(String typeCode, String subjectId, String tenantId);

    /**
     * The ids among {@code subjectIds} that have an APPROVED submission of {@code typeCode}. Unless {@code unrestricted},
     * only submissions of {@code tenantId} (""= none) and those with no organization count.
     */
    List<String> findApprovedSubjectIds(String typeCode, Collection<String> subjectIds, boolean unrestricted, String tenantId);

    /** The next number of the reference sequence (see {@code SubmissionReference}). */
    long nextReferenceNumber();

    /**
     * Admin listing, newest first. Every filter is optional: pass "" to skip {@code typeCode} or
     * {@code status}; {@code query} is matched case-insensitively against the submission id, its
     * subject (account) id and the raw answers JSON (name/email/mobile etc. live there).
     * Unless {@code unrestricted}, only submissions of {@code tenantId} (""= none) and those with no organization are returned.
     */
    Page<OnboardingSubmissionEntity> search(String typeCode, String status, String query, boolean unrestricted,
                                            String tenantId, Pageable pageable);
}
