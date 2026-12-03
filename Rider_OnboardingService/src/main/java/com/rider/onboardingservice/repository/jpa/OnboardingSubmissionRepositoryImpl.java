package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link OnboardingSubmissionRepository}. */
@Repository
@RequiredArgsConstructor
class OnboardingSubmissionRepositoryImpl implements OnboardingSubmissionRepository {

    private final JpaOnboardingSubmissionRepository jpaRepository;

    @Override
    public OnboardingSubmissionEntity save(OnboardingSubmissionEntity submission) {
        return jpaRepository.save(submission);
    }

    @Override
    public Optional<OnboardingSubmissionEntity> findById(String id) {
        return jpaRepository.findById(id);
    }

    @Override
    public Optional<OnboardingSubmissionEntity> findByTypeCodeAndSubjectIdAndTenantId(String typeCode, String subjectId,
                                                                                      String tenantId) {
        return tenantId == null
                ? jpaRepository.findFirstByTypeCodeAndSubjectIdAndTenantIdIsNullOrderByCreatedAtAsc(typeCode, subjectId)
                : jpaRepository.findFirstByTypeCodeAndSubjectIdAndTenantIdOrderByCreatedAtAsc(typeCode, subjectId, tenantId);
    }

    @Override
    public List<String> findApprovedSubjectIds(String typeCode, Collection<String> subjectIds, boolean unrestricted, String tenantId) {
        if (subjectIds == null || subjectIds.isEmpty()) {
            return List.of();
        }
        return jpaRepository.findSubjectIdsWithStatus(typeCode, subjectIds, SubmissionStatus.APPROVED, unrestricted,
                tenantId == null ? "" : tenantId);
    }

    @Override
    public long nextReferenceNumber() {
        return jpaRepository.nextReferenceNumber();
    }

    @Override
    public Page<OnboardingSubmissionEntity> search(String typeCode, String status, String query, boolean unrestricted,
                                                   String tenantId, Pageable pageable) {
        return jpaRepository.search(typeCode, status, query, unrestricted, tenantId == null ? "" : tenantId, pageable);
    }
}
