package com.rider.onboardingservice.readiness.application;

import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.readiness.application.ReadinessCheckRunner.CheckTask;
import com.rider.onboardingservice.readiness.domain.ReadinessCheck;
import com.rider.onboardingservice.readiness.domain.ReadinessReport;
import com.rider.onboardingservice.readiness.domain.ReadinessStatus;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.service.OnboardingConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reports the onboarding facts of one business application for one organization (docs/APPLICATION_READINESS.md). Read-only:
 * it never writes, and a missing configuration is a FAIL, never an exception.
 *
 * <p>Checks, for the onboarding types mapped to the application in {@link OnboardingReadinessConstants#TYPES_BY_APPLICATION}
 * (an application with no mapped type gets NOT_APPLICABLE for every check):
 * <ul>
 *   <li>{@code ONBOARDING_TYPE_ACTIVE}: PASS when at least one mapped type exists and is active, else FAIL.</li>
 *   <li>{@code ONBOARDING_SCHEMA_PUBLISHED}: PASS when every active mapped type has a PUBLISHED form version; FAIL listing
 *       the type codes without one, or FAIL with reason NO_ACTIVE_TYPE when no mapped type is active.</li>
 *   <li>{@code ONBOARDING_REVIEW_PROCESS_AVAILABLE}: for the active mapped types that require review, their process key
 *       (the type's own, or {@code generic-review} which submissions start when a type names none) is asked of
 *       Rider_WorkflowService through {@link ReviewProcessLookup}: PASS when every key exists (params {@code processKeys}),
 *       FAIL listing {@code missingKeys} when one does not, UNKNOWN with reason WORKFLOW_UNAVAILABLE (or TIMEOUT) only
 *       when the workflow service cannot answer, never PASS on a guess; NOT_APPLICABLE when no active mapped type
 *       requires review.</li>
 * </ul>
 *
 * <p><b>Organizations:</b> onboarding types and form versions are platform-wide in this service (the
 * {@code onboarding_types} and {@code onboarding_schemas} tables carry no organization, type codes are unique across the
 * platform), so every organization is evaluated against the same shared forms. The {@code tenantId} is echoed in the report
 * and no per-organization record is ever read, so nothing of one organization can be counted for another.
 */
public class OnboardingReadinessService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingReadinessService.class);

    private final OnboardingTypeRepository types;
    private final OnboardingSchemaRepository schemas;
    private final ReviewProcessLookup processLookup;
    private final Clock clock;
    private final Duration timeBudget;

    public OnboardingReadinessService(OnboardingTypeRepository types, OnboardingSchemaRepository schemas,
                                      ReviewProcessLookup processLookup, Clock clock, Duration timeBudget) {
        this.types = types;
        this.schemas = schemas;
        this.processLookup = processLookup;
        this.clock = clock;
        this.timeBudget = timeBudget;
    }

    /**
     * Evaluates every onboarding check.
     *
     * @param applicationCode business application code, e.g. {@code PASUPU_KUMKUMA_MATRIMONY_APP}
     * @param tenantId        organization id
     * @throws IllegalArgumentException when either value is blank
     */
    public ReadinessReport evaluate(String applicationCode, String tenantId) {
        requireText(applicationCode, "applicationCode");
        requireText(tenantId, "tenantId");
        String application = applicationCode.trim().toUpperCase(Locale.ROOT);
        String organization = tenantId.trim();
        List<String> mappedTypes = OnboardingReadinessConstants.TYPES_BY_APPLICATION.getOrDefault(application, List.of());
        String fixPath = OnboardingReadinessConstants.FIX_PATH_ONBOARDING_FORMS
                + OnboardingReadinessConstants.APPLICATION_QUERY + application;
        List<ReadinessCheck> checks = mappedTypes.isEmpty()
                ? notApplicable()
                : ReadinessCheckRunner.runAll(List.of(
                        new CheckTask(OnboardingReadinessConstants.CHECK_TYPE_ACTIVE,
                                OnboardingReadinessConstants.KEY_TYPE_ACTIVE, fixPath,
                                () -> typeActive(mappedTypes, fixPath)),
                        new CheckTask(OnboardingReadinessConstants.CHECK_SCHEMA_PUBLISHED,
                                OnboardingReadinessConstants.KEY_SCHEMA_PUBLISHED, fixPath,
                                () -> schemaPublished(mappedTypes, fixPath)),
                        new CheckTask(OnboardingReadinessConstants.CHECK_REVIEW_PROCESS_AVAILABLE,
                                OnboardingReadinessConstants.KEY_REVIEW_PROCESS_AVAILABLE, fixPath,
                                () -> reviewProcessAvailable(mappedTypes, organization, fixPath))),
                timeBudget);
        return new ReadinessReport(OnboardingReadinessConstants.SERVICE, application, organization, clock.instant(), checks);
    }

    private ReadinessCheck typeActive(List<String> mappedTypes, String fixPath) {
        List<String> active = activeTypes(mappedTypes).stream().map(OnboardingTypeEntity::getCode).toList();
        if (active.isEmpty()) {
            return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_TYPE_ACTIVE, OnboardingReadinessConstants.KEY_TYPE_ACTIVE,
                    ReadinessStatus.FAIL, Map.of(OnboardingReadinessConstants.PARAM_EXPECTED_TYPES, join(mappedTypes)), fixPath);
        }
        return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_TYPE_ACTIVE, OnboardingReadinessConstants.KEY_TYPE_ACTIVE,
                ReadinessStatus.PASS, Map.of(OnboardingReadinessConstants.PARAM_ACTIVE_TYPES, join(active)), fixPath);
    }

    private ReadinessCheck schemaPublished(List<String> mappedTypes, String fixPath) {
        List<String> active = activeTypes(mappedTypes).stream().map(OnboardingTypeEntity::getCode).toList();
        if (active.isEmpty()) {
            return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_SCHEMA_PUBLISHED,
                    OnboardingReadinessConstants.KEY_SCHEMA_PUBLISHED, ReadinessStatus.FAIL,
                    Map.of(OnboardingReadinessConstants.PARAM_REASON, OnboardingReadinessConstants.REASON_NO_ACTIVE_TYPE),
                    fixPath);
        }
        List<String> missing = active.stream()
                .filter(code -> schemas.findByTypeCodeAndStatus(code, SchemaStatus.PUBLISHED).isEmpty())
                .toList();
        if (!missing.isEmpty()) {
            return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_SCHEMA_PUBLISHED,
                    OnboardingReadinessConstants.KEY_SCHEMA_PUBLISHED, ReadinessStatus.FAIL,
                    Map.of(OnboardingReadinessConstants.PARAM_MISSING_TYPES, join(missing)), fixPath);
        }
        return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_SCHEMA_PUBLISHED,
                OnboardingReadinessConstants.KEY_SCHEMA_PUBLISHED, ReadinessStatus.PASS,
                Map.of(OnboardingReadinessConstants.PARAM_PUBLISHED_TYPES, join(active)), fixPath);
    }

    private ReadinessCheck reviewProcessAvailable(List<String> mappedTypes, String tenantId, String fixPath) {
        List<OnboardingTypeEntity> reviewed = activeTypes(mappedTypes).stream()
                .filter(OnboardingTypeEntity::isRequiresReview)
                .toList();
        if (reviewed.isEmpty()) {
            return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_REVIEW_PROCESS_AVAILABLE,
                    OnboardingReadinessConstants.KEY_REVIEW_PROCESS_AVAILABLE, ReadinessStatus.NOT_APPLICABLE,
                    Map.of(OnboardingReadinessConstants.PARAM_REASON, OnboardingReadinessConstants.REASON_NO_REVIEWED_TYPE),
                    fixPath);
        }
        Set<String> processKeys = reviewed.stream()
                .map(OnboardingReadinessService::processKeyOf)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        List<String> keys = List.copyOf(processKeys);
        List<String> missing = new ArrayList<>();
        try {
            for (String key : keys) {
                if (!processLookup.exists(key, tenantId)) {
                    missing.add(key);
                }
            }
        } catch (ReviewProcessLookupException e) {
            String reason = e.isTimeout() ? OnboardingReadinessConstants.REASON_TIMEOUT
                    : OnboardingReadinessConstants.REASON_WORKFLOW_UNAVAILABLE;
            log.warn("Review process lookup could not be answered: {}", reason);
            Map<String, String> params = new LinkedHashMap<>();
            params.put(OnboardingReadinessConstants.PARAM_REASON, reason);
            params.put(OnboardingReadinessConstants.PARAM_PROCESS_KEYS, join(keys));
            return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_REVIEW_PROCESS_AVAILABLE,
                    OnboardingReadinessConstants.KEY_REVIEW_PROCESS_AVAILABLE, ReadinessStatus.UNKNOWN, params, fixPath);
        }
        if (!missing.isEmpty()) {
            return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_REVIEW_PROCESS_AVAILABLE,
                    OnboardingReadinessConstants.KEY_REVIEW_PROCESS_AVAILABLE, ReadinessStatus.FAIL,
                    Map.of(OnboardingReadinessConstants.PARAM_MISSING_KEYS, join(missing)), fixPath);
        }
        return ReadinessCheck.of(OnboardingReadinessConstants.CHECK_REVIEW_PROCESS_AVAILABLE,
                OnboardingReadinessConstants.KEY_REVIEW_PROCESS_AVAILABLE, ReadinessStatus.PASS,
                Map.of(OnboardingReadinessConstants.PARAM_PROCESS_KEYS, join(keys)), fixPath);
    }

    /** The mapped types that exist and are active, in mapping order. */
    private List<OnboardingTypeEntity> activeTypes(List<String> mappedTypes) {
        Map<String, OnboardingTypeEntity> byCode = types.findAll().stream()
                .filter(Objects::nonNull)
                .filter(t -> t.getCode() != null && mappedTypes.contains(t.getCode()))
                .collect(Collectors.toMap(OnboardingTypeEntity::getCode, t -> t, (a, b) -> a));
        return mappedTypes.stream().map(byCode::get).filter(Objects::nonNull).filter(OnboardingTypeEntity::isActive).toList();
    }

    /** The review process of a type: its own key, else the default one submissions use. */
    private static String processKeyOf(OnboardingTypeEntity type) {
        String key = type.getWorkflowProcessKey();
        return key != null && !key.isBlank() ? key.trim() : OnboardingConstants.DEFAULT_REVIEW_PROCESS_KEY;
    }

    private static List<ReadinessCheck> notApplicable() {
        return List.of(
                ReadinessCheck.of(OnboardingReadinessConstants.CHECK_TYPE_ACTIVE, OnboardingReadinessConstants.KEY_TYPE_ACTIVE,
                        ReadinessStatus.NOT_APPLICABLE, Map.of(), null),
                ReadinessCheck.of(OnboardingReadinessConstants.CHECK_SCHEMA_PUBLISHED,
                        OnboardingReadinessConstants.KEY_SCHEMA_PUBLISHED, ReadinessStatus.NOT_APPLICABLE, Map.of(), null),
                ReadinessCheck.of(OnboardingReadinessConstants.CHECK_REVIEW_PROCESS_AVAILABLE,
                        OnboardingReadinessConstants.KEY_REVIEW_PROCESS_AVAILABLE, ReadinessStatus.NOT_APPLICABLE, Map.of(),
                        null));
    }

    private static String join(List<String> values) {
        return String.join(OnboardingReadinessConstants.LIST_SEPARATOR, values);
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
