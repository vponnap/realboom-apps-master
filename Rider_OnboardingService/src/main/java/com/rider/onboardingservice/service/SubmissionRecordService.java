package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.RecordSubmissionRequest;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Records a signup that another service has already completed (it created the account and whatever else the type needs)
 * as an APPROVED submission, so its answers are kept here like every other onboarding: the JSON copy on the submission and
 * the type's own answer table. Unlike {@link OnboardingSubmissionService#submit}, nothing is started, provisioned or sent:
 * no review workflow, no account creation, no applicant notification.
 *
 * <p>Idempotent per type, account and organization: recording the same signup again updates the submission it created
 * (answers merged, as a patch would) instead of adding a second one. The organization is the calling service's (the one
 * it acts for), never taken from the request.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SubmissionRecordService {

    private final OnboardingSubmissionRepository submissionRepository;
    private final OnboardingTypeRepository typeRepository;
    private final OnboardingSchemaService schemaService;
    private final OnboardingSubmissionService submissionService;
    private final SubmissionAnswerStore answerStore;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /**
     * Creates, or updates, the approved submission of {@code request.typeCode()} for {@code request.subjectId()} in the
     * caller's organization.
     *
     * @throws NotFoundException   the type does not exist, or has no published form
     * @throws OnboardingException the type is not active
     * @throws ConflictException   a submission of this type for the account is under review
     */
    @Transactional
    public RecordedSubmission record(RecordSubmissionRequest request) {
        String typeCode = request.typeCode().trim().toUpperCase();
        String subjectId = request.subjectId().trim();
        OnboardingTypeEntity type = typeRepository.findByCode(typeCode)
                .orElseThrow(() -> new NotFoundException(SubmissionRecordConstants.MSG_UNKNOWN_TYPE.formatted(typeCode)));
        if (!type.isActive()) {
            throw new OnboardingException(SubmissionRecordConstants.MSG_INACTIVE_TYPE.formatted(typeCode));
        }
        String tenantId = TenantAccess.stamp();
        Instant now = clock.instant();

        Optional<OnboardingSubmissionEntity> existing =
                submissionRepository.findByTypeCodeAndSubjectIdAndTenantId(typeCode, subjectId, tenantId);
        OnboardingSubmissionEntity entity;
        Map<String, Object> answers;
        if (existing.isPresent()) {
            entity = existing.get();
            if (SubmissionRecordConstants.IN_REVIEW.contains(entity.getStatus())) {
                throw new ConflictException(SubmissionRecordConstants.MSG_IN_REVIEW.formatted(typeCode));
            }
            answers = SubmissionAnswersJson.read(objectMapper, entity.getAnswers());
        } else {
            OnboardingSchemaEntity activeSchema = schemaService.getActivePublishedEntity(typeCode);
            entity = new OnboardingSubmissionEntity();
            entity.setId(UUID.randomUUID().toString());
            entity.setTypeCode(typeCode);
            entity.setSchemaVersion(activeSchema.getVersion());
            entity.setSubjectId(subjectId);
            entity.setTenantId(tenantId);
            entity.setReference(SubmissionReference.format(typeCode, now.atZone(ZoneOffset.UTC).getYear(),
                    submissionRepository.nextReferenceNumber()));
            entity.setCreatedAt(now);
            answers = new java.util.HashMap<>();
        }
        answers.putAll(request.answers());
        entity.setAnswers(SubmissionAnswersJson.write(objectMapper, answers));
        entity.setStatus(SubmissionStatus.APPROVED);
        entity.setRejectionReason(null);
        entity.setReturnReason(null);
        entity.setUpdatedAt(now);
        OnboardingSubmissionEntity saved = submissionRepository.save(entity);

        // Same mirror as patchAnswers: the type's answer table, written after commit, never failing the request.
        answerStore.save(saved.getId(), typeCode, saved.getSchemaVersion(), answers,
                schemaService.readDefinition(schemaService.getVersionOrThrow(typeCode, saved.getSchemaVersion())));

        boolean created = existing.isEmpty();
        log.info("onboarding.record {} submission={} reference={} type={} source={}", created ? "created" : "updated",
                saved.getId(), saved.getReference(), typeCode,
                StringUtils.hasText(request.source()) ? request.source() : SubmissionRecordConstants.UNKNOWN_SOURCE);
        return new RecordedSubmission(submissionService.toResponse(saved), created);
    }
}
