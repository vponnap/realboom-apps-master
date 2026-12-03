package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.security.TenantAccessConstants;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code onboarding_submissions}. Not injected directly — see {@link OnboardingSubmissionRepositoryImpl}. */
interface JpaOnboardingSubmissionRepository extends JpaRepository<OnboardingSubmissionEntity, String> {

    /** Unowned (pre-organization) rows are the default organization's: visible to it or to a caller with no organization. */
    String UNOWNED_VISIBLE = "(:tenantId = '' OR :tenantId = '" + TenantAccessConstants.DEFAULT_TENANT_ID + "')";

    // Native because `answers` is JSONB and needs a text cast to be searchable. Empty-string
    // sentinels (not NULL) for "no filter" -- Postgres can't infer the type of a bare NULL bind.
    String SEARCH_WHERE = " FROM onboarding_submissions s"
            + " WHERE (:typeCode = '' OR s.type_code = :typeCode)"
            + " AND (:status = '' OR s.status = :status)"
            + " AND (:unrestricted = true OR (s.tenant_id IS NULL AND " + UNOWNED_VISIBLE + ")"
            + "      OR (:tenantId <> '' AND s.tenant_id = :tenantId))"
            + " AND (:query = '' OR LOWER(CAST(s.answers AS text)) LIKE LOWER(CONCAT('%', :query, '%'))"
            + "      OR LOWER(s.id) LIKE LOWER(CONCAT('%', :query, '%'))"
            + "      OR LOWER(COALESCE(s.reference, '')) LIKE LOWER(CONCAT('%', :query, '%'))"
            + "      OR LOWER(COALESCE(s.subject_id, '')) LIKE LOWER(CONCAT('%', :query, '%')))";

    Optional<OnboardingSubmissionEntity> findFirstByTypeCodeAndSubjectIdAndTenantIdOrderByCreatedAtAsc(
            String typeCode, String subjectId, String tenantId);

    Optional<OnboardingSubmissionEntity> findFirstByTypeCodeAndSubjectIdAndTenantIdIsNullOrderByCreatedAtAsc(
            String typeCode, String subjectId);

    // Uses the (type_code, subject_id) lookup index of V7; the organization rule is the one search() applies.
    @Query("SELECT DISTINCT s.subjectId FROM OnboardingSubmissionEntity s"
            + " WHERE s.typeCode = :typeCode AND s.status = :status AND s.subjectId IN :subjectIds"
            + " AND (:unrestricted = true OR (s.tenantId IS NULL AND " + UNOWNED_VISIBLE + ")"
            + "      OR (:tenantId <> '' AND s.tenantId = :tenantId))")
    List<String> findSubjectIdsWithStatus(@Param("typeCode") String typeCode,
                                          @Param("subjectIds") Collection<String> subjectIds,
                                          @Param("status") SubmissionStatus status,
                                          @Param("unrestricted") boolean unrestricted,
                                          @Param("tenantId") String tenantId);

    @Query(value = "SELECT nextval('onboarding_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();

    @Query(value = "SELECT s.*" + SEARCH_WHERE + " ORDER BY s.created_at DESC",
            countQuery = "SELECT COUNT(*)" + SEARCH_WHERE,
            nativeQuery = true)
    Page<OnboardingSubmissionEntity> search(@Param("typeCode") String typeCode,
                                            @Param("status") String status,
                                            @Param("query") String query,
                                            @Param("unrestricted") boolean unrestricted,
                                            @Param("tenantId") String tenantId,
                                            Pageable pageable);
}
