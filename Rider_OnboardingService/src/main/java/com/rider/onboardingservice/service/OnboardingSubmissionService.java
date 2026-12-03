package com.rider.onboardingservice.service;

import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.PagedResponse;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
import com.rider.onboardingservice.integration.provisioning.ProvisioningException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Owns the lifecycle of a single onboarding submission: creation pinned to the currently
 * PUBLISHED schema version, incremental answer patching, and the submit-time required-field
 * validation that either auto-rejects (no review ever starts) or hands off to
 * Rider_WorkflowService for human review.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingSubmissionService {

    /** Used when an onboarding type names no review process of its own. */

    private final OnboardingSubmissionRepository onboardingSubmissionRepository;
    private final OnboardingSchemaService onboardingSchemaService;
    private final OnboardingTypeRepository onboardingTypeRepository;
    private final WorkflowServiceClient workflowServiceClient;
    private final AccountProvisioningService accountProvisioningService;
    private final ObjectMapper objectMapper;
    private final ApplicantNotifier applicantNotifier;
    private final SubmissionAnswerStore answerStore;
    private final BuiltInAnswerRules builtInAnswerRules;

    @Value("${onboarding.service.self-url:http://localhost:9112}")
    private String selfUrl;

    /** Optional (field-injected): the rules of the public matrimony sign-up; absent, every type behaves as before. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private SelfRegistrationGate selfRegistration;

    /** Optional (field-injected): checks catalogue-backed answers (vehicle type) on submit; absent in plain unit tests. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService vehicleTypeOptions;

    /**
     * Form answers (by field key) handed to the review workflow as {@code answer_<key>} variables, so a flow can route on
     * them, e.g. {@code ${answer_vehicleType == 'SUV'}}. None by default: they are copied into the workflow's own
     * database, so only name fields a flow actually needs.
     */
    @Value("${onboarding.workflow.answer-variables:}")
    private String answerVariableKeys;

    @Transactional
    public SubmissionResponse create(String typeCode, String subjectId) {
        return create(typeCode, subjectId, null);
    }

    /**
     * @param tenantId an organization id already resolved by Rider_UAM (self-signup choice); null stamps the caller's
     *                 organization as before
     */
    @Transactional
    public SubmissionResponse create(String typeCode, String subjectId, String tenantId) {
        return create(typeCode, subjectId, tenantId, null);
    }

    /**
     * @param franchiseId the franchise of {@code tenantId} the driver is placed in, already checked with
     *                    Rider_FranchiseService by {@link DriverPlacementService}; null = company-run / not a driver
     */
    @Transactional
    public SubmissionResponse create(String typeCode, String subjectId, String tenantId, String franchiseId) {
        OnboardingSchemaEntity activeSchema = onboardingSchemaService.getActivePublishedEntity(typeCode);

        OnboardingSubmissionEntity entity = new OnboardingSubmissionEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setTypeCode(typeCode);
        entity.setSchemaVersion(activeSchema.getVersion());
        entity.setSubjectId(subjectId);
        entity.setTenantId(tenantId != null ? tenantId : TenantAccess.stamp());
        entity.setFranchiseId(franchiseId);
        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        entity.setReference(SubmissionReference.format(typeCode, java.time.Year.now().getValue(),
                onboardingSubmissionRepository.nextReferenceNumber()));
        entity.setAnswers(writeAnswers(Map.of()));
        entity.setCreatedAt(Instant.now());
        entity.setUpdatedAt(Instant.now());
        return toResponse(onboardingSubmissionRepository.save(entity));
    }

    /** Statuses in which the applicant may still change their answers and documents, and submit. */
    public static final java.util.Set<SubmissionStatus> EDITABLE = java.util.EnumSet.of(
            SubmissionStatus.IN_PROGRESS, SubmissionStatus.NEEDS_CORRECTION,
            SubmissionStatus.REJECTED, SubmissionStatus.ACCOUNT_CREATION_FAILED);

    private static void requireEditable(OnboardingSubmissionEntity entity) {
        if (!EDITABLE.contains(entity.getStatus())) {
            throw new ConflictException("The submission can't be changed while it is " + entity.getStatus() + ".");
        }
    }

    @Transactional
    public SubmissionResponse patchAnswers(String typeCode, String id, Map<String, Object> partialAnswers) {
        OnboardingSubmissionEntity entity = getOwnedSubmission(typeCode, id);
        requireEditable(entity);
        Map<String, Object> merged = new HashMap<>(readAnswers(entity.getAnswers()));
        if (partialAnswers != null) {
            merged.putAll(partialAnswers);
        }
        entity.setAnswers(writeAnswers(merged));
        entity.setUpdatedAt(Instant.now());
        // A draft lives only in the JSON column: the type's answer table (required fields NOT NULL) gets the answers on submit.
        return toResponse(onboardingSubmissionRepository.save(entity));
    }

    @Transactional
    public SubmissionResponse submit(String typeCode, String id) {
        OnboardingSubmissionEntity entity = getOwnedSubmission(typeCode, id);
        requireEditable(entity);
        OnboardingSchemaEntity schemaEntity = onboardingSchemaService.getVersionOrThrow(typeCode, entity.getSchemaVersion());
        OnboardingSchemaDefinition definition = onboardingSchemaService.readDefinition(schemaEntity);
        Map<String, Object> answers = readAnswers(entity.getAnswers());

        boolean deferDocuments = selfRegistration != null && selfRegistration.defersDocumentFields(typeCode);
        List<String> errors = findValidationErrors(definition, answers, deferDocuments);
        if (vehicleTypeOptions != null) {
            // The vehicle type must be one the organization offers now, not merely one the stored form once listed.
            errors.addAll(vehicleTypeOptions.problems(typeCode, definition, answers, entity.getTenantId()));
        }
        // Holds for every published version of the form, including one published before the rule existed.
        builtInAnswerRules.dateOfBirthProblem(typeCode, answers, fieldLabels(definition)).ifPresent(errors::add);
        if (ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE.equals(typeCode)) {
            // What the matrimony API would refuse is turned back here, while no login exists yet.
            errors.addAll(MatrimonyProfileRules.validate(answers, fieldLabels(definition), java.time.LocalDate.now(java.time.ZoneOffset.UTC),
                    selfRegistration != null ? selfRegistration.minimumAgeYears() : 0));
        }
        entity.setUpdatedAt(Instant.now());

        if (!errors.isEmpty()) {
            entity.setStatus(SubmissionStatus.REJECTED);
            entity.setRejectionReason(String.join("; ", errors));
            return toResponse(onboardingSubmissionRepository.save(entity));
        }

        if (selfRegistration != null && selfRegistration.applies(typeCode)) {
            // Only after the answers are complete, so an incomplete form never spends the applicant's verification token.
            selfRegistration.requireEnabled();
            Object token = answers.remove(SelfRegistrationGate.TOKEN_ANSWER_KEY);
            entity.setEmailVerifiedFor(selfRegistration.verifyEmail(
                    answers.get("email") == null ? null : String.valueOf(answers.get("email")),
                    token == null ? null : String.valueOf(token), entity.getEmailVerifiedFor()));
            entity.setAnswers(writeAnswers(answers));
        }
        entity.setStatus(SubmissionStatus.SUBMITTED);
        entity.setRejectionReason(null);
        entity.setReturnReason(null);
        // A resubmit starts a new review: keep the earlier round's instance so its history stays reachable.
        if (StringUtils.hasText(entity.getWorkflowInstanceId())) {
            String earlier = entity.getPreviousWorkflowInstanceIds();
            entity.setPreviousWorkflowInstanceIds(StringUtils.hasText(earlier)
                    ? earlier + "," + entity.getWorkflowInstanceId() : entity.getWorkflowInstanceId());
        }
        onboardingSubmissionRepository.save(entity);
        // The answers are complete now: mirror them into the type's own answer table (a resubmit replaces the row). The JSON
        // copy stays the source of truth; the store writes only after this transaction commits and never fails the request.
        answerStore.save(entity.getId(), typeCode, entity.getSchemaVersion(), answers,
                deferDocuments ? withDocumentsOptional(definition) : definition);

        OnboardingTypeEntity type = onboardingTypeRepository.findByCode(typeCode)
                .orElseThrow(() -> new NotFoundException("No onboarding type found with code '" + typeCode + "'."));

        boolean reviewRequired = selfRegistration != null && selfRegistration.applies(typeCode)
                ? selfRegistration.reviewRequired() : type.isRequiresReview();
        if (!reviewRequired) {
            // This type has opted out of human review -- passing required-field validation
            // is sufficient. No Rider_WorkflowService process is ever started for it.
            return toResponse(onboardingSubmissionRepository.save(approveAndProvision(entity)));
        }

        String callbackUrl = selfUrl + OnboardingConstants.WORKFLOW_CALLBACK_PATH;
        Map<String, Object> variables = new java.util.HashMap<>(Map.of("typeCode", typeCode, "submissionId", entity.getId()));
        if (StringUtils.hasText(entity.getReference())) {
            // Workflow shows this in its history and in notifications instead of the long id.
            variables.put("reference", entity.getReference());
        }
        variables.putAll(WorkflowAnswerVariables.from(answers, answerVariableKeys));
        String processKey = StringUtils.hasText(type.getWorkflowProcessKey()) ? type.getWorkflowProcessKey().trim() : OnboardingConstants.DEFAULT_REVIEW_PROCESS_KEY;
        String instanceId = workflowServiceClient.startReview(OnboardingDomainConstants.SUBJECT_TYPE, entity.getId(), processKey, callbackUrl, variables);

        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        entity.setWorkflowInstanceId(instanceId);
        SubmissionResponse response = toResponse(onboardingSubmissionRepository.save(entity));
        applicantNotifier.received(entity);
        return response;
    }

    /** Records that a reviewer sent the submission back: NEEDS_CORRECTION, with what the applicant must fix. */
    @Transactional
    public void markReturned(String submissionId, String reason) {
        OnboardingSubmissionEntity entity = getById(submissionId);
        entity.setStatus(SubmissionStatus.NEEDS_CORRECTION);
        entity.setReturnReason(reason);
        entity.setUpdatedAt(Instant.now());
        onboardingSubmissionRepository.save(entity);
        applicantNotifier.returned(entity, reason);
    }

    @Transactional
    public void applyWorkflowDecision(String submissionId, String decision, String reason) {
        applyWorkflowDecision(submissionId, null, decision, reason);
    }

    /**
     * Applies a review decision from Rider_WorkflowService. Idempotent, because Workflow delivers each decision at
     * least once (it retries until this service answers 2xx): a repeat of a decision the submission already shows is a
     * no-op, so the applicant is not told twice and nothing is provisioned twice; a decision that contradicts the
     * final status already reached, or that belongs to an earlier review instance of a submission that has since been
     * resubmitted, is ignored rather than allowed to overturn the current state.
     */
    @Transactional
    public void applyWorkflowDecision(String submissionId, String instanceId, String decision, String reason) {
        OnboardingSubmissionEntity entity = onboardingSubmissionRepository.findById(submissionId)
                .filter(found -> TenantAccess.canSee(found.getTenantId())).orElse(null);
        if (entity == null) {
            return;
        }
        if (isFromEarlierInstance(entity, instanceId)) {
            log.info("Ignoring workflow decision {} for submission {}: instance {} is an earlier review", decision, submissionId, instanceId);
            return;
        }
        boolean approving = OnboardingDomainConstants.DECISION_APPROVED.equalsIgnoreCase(decision);
        boolean rejecting = OnboardingDomainConstants.DECISION_REJECTED.equalsIgnoreCase(decision);
        SubmissionStatus current = entity.getStatus();
        if ((approving && current == SubmissionStatus.APPROVED) || (rejecting && current == SubmissionStatus.REJECTED)) {
            log.info("Workflow decision {} for submission {} was already applied; nothing to do", decision, submissionId);
            return;
        }
        if ((approving && current == SubmissionStatus.REJECTED) || (rejecting && current == SubmissionStatus.APPROVED)) {
            log.warn("Ignoring workflow decision {} for submission {}: it is already {}", decision, submissionId, current);
            return;
        }
        if (OnboardingDomainConstants.DECISION_APPROVED.equalsIgnoreCase(decision)) {
            approveAndProvision(entity);
        } else if (OnboardingDomainConstants.DECISION_REJECTED.equalsIgnoreCase(decision)) {
            entity.setStatus(SubmissionStatus.REJECTED);
            if (StringUtils.hasText(reason)) {
                entity.setRejectionReason(reason);
            }
            applicantNotifier.rejected(entity, reason);
        }
        entity.setUpdatedAt(Instant.now());
        onboardingSubmissionRepository.save(entity);
    }

    private static boolean isFromEarlierInstance(OnboardingSubmissionEntity entity, String instanceId) {
        if (!StringUtils.hasText(instanceId) || !StringUtils.hasText(entity.getPreviousWorkflowInstanceIds())) {
            return false;
        }
        return java.util.Arrays.asList(entity.getPreviousWorkflowInstanceIds().split(",")).contains(instanceId)
                && !instanceId.equals(entity.getWorkflowInstanceId());
    }

    /**
     * The single place a submission is actually marked APPROVED -- auto-approval (submit(), for
     * a requiresReview=false type) and a human-reviewed APPROVED decision (applyWorkflowDecision())
     * both funnel through here, so the Rider_UAM account is created exactly once, at the exact
     * moment either path decides the applicant is approved, never before.
     */
    private OnboardingSubmissionEntity approveAndProvision(OnboardingSubmissionEntity entity) {
        SubmissionStatus before = entity.getStatus();
        try {
            String userId = accountProvisioningService.provision(
                    entity.getTypeCode(), readAnswers(entity.getAnswers()), entity.getSubjectId(), entity.getTenantId(),
                    entity.getFranchiseId());
            entity.setSubjectId(userId);
            entity.setStatus(SubmissionStatus.APPROVED);
            entity.setRejectionReason(null);
        } catch (ProvisioningException e) {
            if (e instanceof ProfileCreationException profileFailure) {
                // The UAM account exists; keep its id so the retry only has to create the profile.
                entity.setSubjectId(profileFailure.getUserId());
            }
            log.error("Account provisioning failed for submission {} (type {}): {}",
                    entity.getId(), entity.getTypeCode(), e.getMessage());
            entity.setStatus(SubmissionStatus.ACCOUNT_CREATION_FAILED);
            entity.setRejectionReason(e.getMessage());
        }
        entity.setUpdatedAt(Instant.now());
        // Tell the applicant once: a retry of an already approved submission (profile row missing) must not repeat it.
        if (entity.getStatus() == SubmissionStatus.APPROVED && before != SubmissionStatus.APPROVED) {
            applicantNotifier.approved(entity);
            if (selfRegistration != null) {
                Object email = readAnswers(entity.getAnswers()).get("email");
                selfRegistration.afterApproval(entity.getTypeCode(), email == null ? null : String.valueOf(email));
            }
        }
        return entity;
    }

    /**
     * Admin recovery for an applicant whose account/profile setup did not complete: re-runs
     * provisioning for a submission that is ACCOUNT_CREATION_FAILED, or APPROVED but whose profile
     * row may be missing (approved while a downstream service was unreachable). Idempotent -- it
     * reuses the stored UAM user id instead of registering again, and an existing profile row
     * counts as done -- and never starts a review workflow, unlike a plain submit().
     */
    @Transactional
    public SubmissionResponse retryProvisioning(String id) {
        OnboardingSubmissionEntity entity = getById(id);
        if (entity.getStatus() != SubmissionStatus.ACCOUNT_CREATION_FAILED && entity.getStatus() != SubmissionStatus.APPROVED) {
            throw new ConflictException("Account setup can only be retried for an APPROVED or ACCOUNT_CREATION_FAILED submission, not "
                    + entity.getStatus() + ".");
        }
        return toResponse(onboardingSubmissionRepository.save(approveAndProvision(entity)));
    }

    public SubmissionResponse getOwnedSubmissionResponse(String typeCode, String id) {
        return toResponse(getOwnedSubmission(typeCode, id));
    }

    public OnboardingSubmissionEntity getById(String id) {
        return onboardingSubmissionRepository.findById(id)
                .filter(found -> TenantAccess.canSee(found.getTenantId()))
                .orElseThrow(() -> new NotFoundException("No onboarding submission found with id '" + id + "'."));
    }

    /**
     * Admin listing of every submission (any status) -- i.e. the applicants who have gone through
     * onboarding, as opposed to OnboardingReviewService's open-review-only view. All filters are
     * optional; {@code typeCode}/{@code status} are matched exactly (case-insensitive input),
     * {@code query} is a free-text search over answers/ids. Page size is capped at 100.
     */
    @Transactional(readOnly = true)
    public PagedResponse<SubmissionResponse> listSubmissions(String typeCode, String status, String query, int page, int size) {
        String statusFilter = "";
        if (StringUtils.hasText(status)) {
            try {
                statusFilter = SubmissionStatus.valueOf(status.trim().toUpperCase()).name();
            } catch (IllegalArgumentException e) {
                throw new OnboardingException("Unknown submission status '" + status + "'.");
            }
        }
        int safeSize = Math.min(Math.max(size, 1), 100);
        TenantAccess.Scope scope = TenantAccess.scope();
        Page<OnboardingSubmissionEntity> result = onboardingSubmissionRepository.search(
                StringUtils.hasText(typeCode) ? typeCode.trim().toUpperCase() : "",
                statusFilter,
                StringUtils.hasText(query) ? query.trim() : "",
                scope.unrestricted(), scope.tenantId(),
                PageRequest.of(Math.max(page, 0), safeSize));
        return PagedResponse.<SubmissionResponse>builder()
                .items(result.getContent().stream().map(this::toResponse).toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }

    public SubmissionResponse toResponse(OnboardingSubmissionEntity entity) {
        return SubmissionResponse.builder()
                .id(entity.getId())
                .reference(entity.getReference())
                .typeCode(entity.getTypeCode())
                .schemaVersion(entity.getSchemaVersion())
                .subjectId(entity.getSubjectId())
                .status(entity.getStatus())
                .answers(readAnswers(entity.getAnswers()))
                .workflowInstanceId(entity.getWorkflowInstanceId())
                .rejectionReason(entity.getRejectionReason())
                .returnReason(entity.getReturnReason())
                .previousWorkflowInstanceIds(StringUtils.hasText(entity.getPreviousWorkflowInstanceIds())
                        ? java.util.Arrays.asList(entity.getPreviousWorkflowInstanceIds().split(",")) : java.util.List.of())
                .tenantId(entity.getTenantId())
                .franchiseId(entity.getFranchiseId())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private OnboardingSubmissionEntity getOwnedSubmission(String typeCode, String id) {
        OnboardingSubmissionEntity entity = getById(id);
        if (!entity.getTypeCode().equals(typeCode)) {
            throw new NotFoundException("No onboarding submission found with id '" + id + "' for type '" + typeCode + "'.");
        }
        return entity;
    }

    /** Built-in default patterns per type, used only when a field doesn't set its own
     *  {@code pattern} — TEXT has no default of its own (a custom pattern is the only way to
     *  constrain it). PHONE assumes the client always prefixes a country dial code (E.164-ish:
     *  a leading '+', then 7-15 digits total) rather than a bare local number, matching how the
     *  rider apps' own PhoneCountryPicker composes the value it sends. */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.+-]+@[\\w-]+\\.[a-zA-Z]{2,}$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+[1-9]\\d{6,14}$");
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("^\\d+(\\.\\d{1,2})?$");

    /** @param deferDocuments true leaves a missing required DOCUMENT field unreported (it is added later); all other rules stay. */
    /**
     * A copy of the form with its document fields not required, for the answers mirror: a submission that defers documents has no
     * document yet, and the mirror writes a row only when every required column has a value, so the selfie must not count as required.
     */
    private OnboardingSchemaDefinition withDocumentsOptional(OnboardingSchemaDefinition definition) {
        OnboardingSchemaDefinition copy = objectMapper.convertValue(definition, OnboardingSchemaDefinition.class);
        if (copy.getSteps() != null) {
            copy.getSteps().stream().filter(step -> step.getFields() != null).flatMap(step -> step.getFields().stream())
                    .filter(field -> field.getType() == FieldType.DOCUMENT).forEach(field -> field.setRequired(false));
        }
        return copy;
    }

    /** The display label of each field key of the form, so a problem reads like the form's other errors. */
    private static java.util.function.UnaryOperator<String> fieldLabels(OnboardingSchemaDefinition definition) {
        Map<String, String> labels = new HashMap<>();
        if (definition.getSteps() != null) {
            for (var step : definition.getSteps()) {
                if (step.getFields() != null) {
                    step.getFields().forEach(field -> labels.putIfAbsent(field.getKey(), field.getLabel()));
                }
            }
        }
        return labels::get;
    }

    private List<String> findValidationErrors(OnboardingSchemaDefinition definition, Map<String, Object> answers, boolean deferDocuments) {
        List<String> errors = new ArrayList<>();
        java.util.Set<String> seenKeys = new java.util.HashSet<>();
        if (definition.getSteps() != null) {
            for (var step : definition.getSteps()) {
                if (step.getFields() != null) {
                    validateFields(step.getFields(), answers, deferDocuments, errors, seenKeys);
                }
            }
        }
        // Email and mobile are mandatory on every form, even one published before that rule or edited to drop them.
        requireContactIfAbsent(OnboardingConstants.ANSWER_MOBILE, OnboardingConstants.LABEL_MOBILE, seenKeys, answers, errors);
        requireContactIfAbsent(OnboardingConstants.ANSWER_EMAIL, OnboardingConstants.LABEL_EMAIL, seenKeys, answers, errors);
        return errors;
    }

    private void requireContactIfAbsent(String key, String label, java.util.Set<String> seenKeys,
                                        Map<String, Object> answers, List<String> errors) {
        if (!seenKeys.contains(key) && isBlank(answers.get(key))) {
            errors.add(label + ": is required");
        }
    }

    private static boolean isContactKey(String key) {
        return OnboardingConstants.ANSWER_MOBILE.equals(key) || OnboardingConstants.ANSWER_EMAIL.equals(key);
    }

    private void validateFields(List<SchemaField> fields, Map<String, Object> answers, boolean deferDocuments,
                                List<String> errors, java.util.Set<String> seenKeys) {
        {
            for (SchemaField field : fields) {
                seenKeys.add(field.getKey());
                Object value = answers.get(field.getKey());
                String label = field.getLabel() != null ? field.getLabel() : field.getKey();

                if (isBlank(value)) {
                    boolean required = field.isRequired() || isContactKey(field.getKey());
                    if (required && !(deferDocuments && field.getType() == FieldType.DOCUMENT)) {
                        errors.add(label + ": is required");
                    }
                    continue;
                }

                String error = validateFieldValue(field, value);
                if (error != null) {
                    errors.add(label + ": " + (field.getPatternErrorMessage() != null ? field.getPatternErrorMessage() : error));
                }
            }
        }
    }

    /** Returns null when [value] is valid for [field], otherwise a generic per-rule message
     *  (the caller substitutes the field's own patternErrorMessage instead, if it set one). */
    private String validateFieldValue(SchemaField field, Object value) {
        String text = value.toString();

        switch (field.getType()) {
            case EMAIL -> {
                if (!matches(field.getPattern(), EMAIL_PATTERN, text)) {
                    return "must be a valid email address";
                }
            }
            case PHONE -> {
                if (!matches(field.getPattern(), PHONE_PATTERN, text)) {
                    return "must be a valid phone number";
                }
            }
            case TEXT -> {
                if (field.getPattern() != null && !compile(field.getPattern()).matcher(text).matches()) {
                    return "does not match the required format";
                }
                // A name field of a form published before the default forms carried the name pattern.
                if (field.getPattern() == null && builtInAnswerRules.isPersonNameKey(field.getKey())
                        && !builtInAnswerRules.isValidPersonName(text)) {
                    return BuiltInAnswerRuleConstants.PERSON_NAME_PROBLEM;
                }
            }
            case NUMBER, CURRENCY -> {
                Double numeric = tryParseNumber(text);
                if (numeric == null || (field.getType() == FieldType.CURRENCY && !CURRENCY_PATTERN.matcher(text).matches())) {
                    return field.getType() == FieldType.CURRENCY ? "must be a valid amount" : "must be a valid number";
                }
                if (field.getMinValue() != null && numeric < field.getMinValue()) {
                    return "must be at least " + trimTrailingZero(field.getMinValue());
                }
                if (field.getMaxValue() != null && numeric > field.getMaxValue()) {
                    return "must be at most " + trimTrailingZero(field.getMaxValue());
                }
            }
            default -> {
                // DATE/SELECT/CHECKBOX/DOCUMENT — no format rule beyond required-presence today.
            }
        }

        if ((field.getType() == FieldType.TEXT || field.getType() == FieldType.PHONE || field.getType() == FieldType.EMAIL)) {
            if (field.getMinLength() != null && text.length() < field.getMinLength()) {
                return "must be at least " + field.getMinLength() + " characters";
            }
            if (field.getMaxLength() != null && text.length() > field.getMaxLength()) {
                return "must be at most " + field.getMaxLength() + " characters";
            }
        }

        return null;
    }

    private boolean matches(String customPattern, Pattern builtIn, String text) {
        return customPattern != null ? compile(customPattern).matcher(text).matches() : builtIn.matcher(text).matches();
    }

    private Pattern compile(String pattern) {
        try {
            return Pattern.compile(pattern);
        } catch (PatternSyntaxException e) {
            // An admin-authored pattern that doesn't even compile can't validate anything —
            // fail the field rather than let a broken pattern silently pass every value.
            throw new OnboardingException("Field pattern is not a valid regular expression: " + pattern);
        }
    }

    private Double tryParseNumber(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String trimTrailingZero(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private boolean isBlank(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String s) {
            return s.isBlank();
        }
        return false;
    }

    private String writeAnswers(Map<String, Object> answers) {
        try {
            return objectMapper.writeValueAsString(answers);
        } catch (JsonProcessingException e) {
            throw new OnboardingException("Unable to serialize submission answers.");
        }
    }

    private Map<String, Object> readAnswers(String json) {
        if (!StringUtils.hasText(json)) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            throw new OnboardingException("Unable to deserialize submission answers.");
        }
    }
}
