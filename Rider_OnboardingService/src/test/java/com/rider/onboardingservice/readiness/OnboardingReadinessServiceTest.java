package com.rider.onboardingservice.readiness;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.readiness.application.OnboardingReadinessService;
import com.rider.onboardingservice.readiness.application.ReviewProcessLookup;
import com.rider.onboardingservice.readiness.application.ReviewProcessLookupException;
import com.rider.onboardingservice.readiness.domain.ReadinessCheck;
import com.rider.onboardingservice.readiness.domain.ReadinessReport;
import com.rider.onboardingservice.readiness.domain.ReadinessStatus;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Every onboarding readiness check (PASS / FAIL / UNKNOWN / NOT_APPLICABLE), organization handling and failure isolation. */
class OnboardingReadinessServiceTest {

    private static final String MATRIMONY = "PASUPU_KUMKUMA_MATRIMONY_APP";
    private static final String RIDER = "BESTRIDE_RIDER_APP";
    private static final Instant NOW = Instant.parse("2026-10-26T10:15:30Z");
    private static final String FIX = "/onboarding-forms?application=" + MATRIMONY;

    private OnboardingTypeRepository types;
    private OnboardingSchemaRepository schemas;
    private ReviewProcessLookup processLookup;
    private OnboardingReadinessService service;
    private final List<OnboardingTypeEntity> stored = new ArrayList<>();

    @BeforeEach
    void setUp() {
        types = mock(OnboardingTypeRepository.class);
        schemas = mock(OnboardingSchemaRepository.class);
        when(types.findAll()).thenReturn(stored);
        when(schemas.findByTypeCodeAndStatus(anyString(), any())).thenReturn(Optional.empty());
        processLookup = mock(ReviewProcessLookup.class);
        when(processLookup.exists(anyString(), anyString())).thenReturn(true);
        service = new OnboardingReadinessService(types, schemas, processLookup, Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofSeconds(2));
    }

    private static OnboardingTypeEntity type(String code, boolean active, boolean review, String processKey) {
        OnboardingTypeEntity t = new OnboardingTypeEntity();
        t.setId("id-" + code);
        t.setCode(code);
        t.setDisplayName(code);
        t.setActive(active);
        t.setRequiresReview(review);
        t.setWorkflowProcessKey(processKey);
        return t;
    }

    private void published(String code) {
        OnboardingSchemaEntity s = new OnboardingSchemaEntity();
        s.setTypeCode(code);
        s.setStatus(SchemaStatus.PUBLISHED);
        when(schemas.findByTypeCodeAndStatus(code, SchemaStatus.PUBLISHED)).thenReturn(Optional.of(s));
    }

    private static ReadinessCheck check(ReadinessReport report, String id) {
        return report.checks().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void reportCarriesTheContractHeaderAndTheChecksInOrder() {
        ReadinessReport report = service.evaluate(" pasupu_kumkuma_matrimony_app ", " org-a ");

        assertEquals("onboarding", report.service());
        assertEquals(MATRIMONY, report.applicationCode());
        assertEquals("org-a", report.tenantId());
        assertEquals(NOW, report.evaluatedAt());
        assertEquals(List.of("ONBOARDING_TYPE_ACTIVE", "ONBOARDING_SCHEMA_PUBLISHED", "ONBOARDING_REVIEW_PROCESS_AVAILABLE"),
                report.checks().stream().map(ReadinessCheck::id).toList());
    }

    @Test
    void everythingConfiguredPasses() {
        stored.add(type("MATRIMONY_MEMBER", true, false, null));
        stored.add(type("MATRIMONY_AGENT_MEMBER", true, false, null));
        published("MATRIMONY_MEMBER");
        published("MATRIMONY_AGENT_MEMBER");

        ReadinessReport report = service.evaluate(MATRIMONY, "org-a");

        ReadinessCheck active = check(report, "ONBOARDING_TYPE_ACTIVE");
        assertEquals(ReadinessStatus.PASS, active.status());
        assertEquals("readiness.onboarding.typeActive.pass", active.messageKey());
        assertEquals(Map.of("activeTypes", "MATRIMONY_MEMBER,MATRIMONY_AGENT_MEMBER"), active.params());
        assertNull(active.fixPath(), "no fix path for PASS");
        ReadinessCheck schema = check(report, "ONBOARDING_SCHEMA_PUBLISHED");
        assertEquals(ReadinessStatus.PASS, schema.status());
        assertEquals("readiness.onboarding.schemaPublished.pass", schema.messageKey());
        assertEquals(Map.of("publishedTypes", "MATRIMONY_MEMBER,MATRIMONY_AGENT_MEMBER"), schema.params());
    }

    @Test
    void noActiveMappedTypeFailsTypeAndSchemaChecks() {
        stored.add(type("MATRIMONY_MEMBER", false, true, null));
        stored.add(type("CUSTOMER", true, true, null)); // another application's type is not counted

        ReadinessReport report = service.evaluate(MATRIMONY, "org-a");

        ReadinessCheck active = check(report, "ONBOARDING_TYPE_ACTIVE");
        assertEquals(ReadinessStatus.FAIL, active.status());
        assertEquals("readiness.onboarding.typeActive.fail", active.messageKey());
        assertEquals(Map.of("expectedTypes", "MATRIMONY_MEMBER,MATRIMONY_AGENT_MEMBER"), active.params());
        assertEquals(FIX, active.fixPath());
        ReadinessCheck schema = check(report, "ONBOARDING_SCHEMA_PUBLISHED");
        assertEquals(ReadinessStatus.FAIL, schema.status());
        assertEquals(Map.of("reason", "NO_ACTIVE_TYPE"), schema.params());
        assertEquals(FIX, schema.fixPath());
        ReadinessCheck review = check(report, "ONBOARDING_REVIEW_PROCESS_AVAILABLE");
        assertEquals(ReadinessStatus.NOT_APPLICABLE, review.status());
        assertNull(review.fixPath());
    }

    @Test
    void anActiveTypeWithoutAPublishedFormFailsAndIsListed() {
        stored.add(type("CUSTOMER", true, false, null));
        stored.add(type("DRIVER", true, true, null));
        published("CUSTOMER");

        ReadinessReport report = service.evaluate(RIDER, "org-a");

        assertEquals(ReadinessStatus.PASS, check(report, "ONBOARDING_TYPE_ACTIVE").status());
        ReadinessCheck schema = check(report, "ONBOARDING_SCHEMA_PUBLISHED");
        assertEquals(ReadinessStatus.FAIL, schema.status());
        assertEquals("readiness.onboarding.schemaPublished.fail", schema.messageKey());
        assertEquals(Map.of("missingTypes", "DRIVER"), schema.params());
        assertEquals("/onboarding-forms?application=" + RIDER, schema.fixPath());
    }

    @Test
    void inactiveTypesAreNotAskedForAForm() {
        stored.add(type("CUSTOMER", true, false, null));
        stored.add(type("DRIVER", false, true, null));
        published("CUSTOMER");

        ReadinessReport report = service.evaluate(RIDER, "org-a");

        assertEquals(ReadinessStatus.PASS, check(report, "ONBOARDING_SCHEMA_PUBLISHED").status());
        verify(schemas, never()).findByTypeCodeAndStatus(eq("DRIVER"), any());
    }

    @Test
    void whenEveryProcessKeyExistsTheReviewCheckPassesAndAskedForTheOrganization() {
        stored.add(type("CUSTOMER", true, true, null));
        stored.add(type("DRIVER", true, true, "onboarding-two-step-review"));

        ReadinessCheck review = check(service.evaluate(RIDER, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        assertEquals(ReadinessStatus.PASS, review.status());
        assertEquals("readiness.onboarding.reviewProcessAvailable.pass", review.messageKey());
        assertEquals(Map.of("processKeys", "generic-review,onboarding-two-step-review"), review.params());
        verify(processLookup).exists("generic-review", "org-a");
        verify(processLookup).exists("onboarding-two-step-review", "org-a");
    }

    @Test
    void aTypeWithoutItsOwnKeyIsCheckedAgainstTheDefaultReviewProcessAndSharedKeysAreAskedOnce() {
        stored.add(type("CUSTOMER", true, true, " "));
        stored.add(type("DRIVER", true, true, null));

        check(service.evaluate(RIDER, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        verify(processLookup, times(1)).exists("generic-review", "org-a");
    }

    @Test
    void aMissingProcessFailsAndIsListedWithTheFixRoute() {
        stored.add(type("CUSTOMER", true, true, null));
        stored.add(type("DRIVER", true, true, "custom-review"));
        when(processLookup.exists("custom-review", "org-a")).thenReturn(false);

        ReadinessCheck review = check(service.evaluate(RIDER, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        assertEquals(ReadinessStatus.FAIL, review.status());
        assertEquals("readiness.onboarding.reviewProcessAvailable.fail", review.messageKey());
        assertEquals(Map.of("missingKeys", "custom-review"), review.params());
        assertEquals("/onboarding-forms?application=" + RIDER, review.fixPath());
    }

    @Test
    void aWorkflowOutageIsUnknownNeverPass() {
        stored.add(type("CUSTOMER", true, true, null));
        when(processLookup.exists(anyString(), anyString()))
                .thenThrow(new ReviewProcessLookupException("down", false, null));

        ReadinessCheck review = check(service.evaluate(RIDER, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        assertEquals(ReadinessStatus.UNKNOWN, review.status());
        assertEquals("readiness.onboarding.reviewProcessAvailable.unknown", review.messageKey());
        assertEquals("WORKFLOW_UNAVAILABLE", review.params().get("reason"));
        assertEquals("generic-review", review.params().get("processKeys"));
    }

    @Test
    void aWorkflowTimeoutIsUnknownWithReasonTimeout() {
        stored.add(type("CUSTOMER", true, true, null));
        when(processLookup.exists(anyString(), anyString()))
                .thenThrow(new ReviewProcessLookupException("slow", true, null));

        ReadinessCheck review = check(service.evaluate(RIDER, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        assertEquals(ReadinessStatus.UNKNOWN, review.status());
        assertEquals("TIMEOUT", review.params().get("reason"));
    }

    @Test
    void workflowIsNotAskedWhenNoActiveTypeRequiresReview() {
        stored.add(type("CUSTOMER", true, false, null));
        stored.add(type("DRIVER", false, true, null));

        check(service.evaluate(RIDER, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        verifyNoInteractions(processLookup);
    }

    @Test
    void noReviewedTypeMakesTheReviewCheckNotApplicable() {
        stored.add(type("MATRIMONY_MEMBER", true, false, null));

        ReadinessCheck review = check(service.evaluate(MATRIMONY, "org-a"), "ONBOARDING_REVIEW_PROCESS_AVAILABLE");

        assertEquals(ReadinessStatus.NOT_APPLICABLE, review.status());
        assertEquals("readiness.onboarding.reviewProcessAvailable.not_applicable", review.messageKey());
        assertEquals(Map.of("reason", "NO_REVIEWED_TYPE"), review.params());
        assertNull(review.fixPath());
    }

    @Test
    void anApplicationWithoutOnboardingTypesIsNotApplicableEverywhereAndReadsNothing() {
        for (String app : List.of("FOOD_DELIVER_APP", "ECOMMERCE_APP", "CENTRALISED_WALLET_APP", "NO_SUCH_APP", "DMS")) {
            ReadinessReport report = service.evaluate(app, "org-a");
            assertEquals(3, report.checks().size());
            assertTrue(report.checks().stream().allMatch(c -> c.status() == ReadinessStatus.NOT_APPLICABLE && c.fixPath() == null),
                    app);
        }
        verifyNoInteractions(types, schemas);
    }

    @Test
    void blankParametersAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.evaluate(" ", "org-a"));
        assertThrows(IllegalArgumentException.class, () -> service.evaluate(MATRIMONY, null));
        verifyNoInteractions(types, schemas);
    }

    @Test
    void formsArePlatformWideSoEveryOrganizationIsEvaluatedTheSameAndOnlyItsOwnIdIsEchoed() {
        stored.add(type("MATRIMONY_MEMBER", true, false, null));
        published("MATRIMONY_MEMBER");

        ReadinessReport a = service.evaluate(MATRIMONY, "org-a");
        ReadinessReport b = service.evaluate(MATRIMONY, "org-b");

        assertEquals("org-a", a.tenantId());
        assertEquals("org-b", b.tenantId());
        assertEquals(a.checks(), b.checks());
    }

    @Test
    void aFailingStoreMakesOnlyTheAffectedChecksUnknown() {
        stored.add(type("CUSTOMER", true, true, null));
        when(schemas.findByTypeCodeAndStatus(anyString(), any())).thenThrow(new IllegalStateException("db down"));

        ReadinessReport report = service.evaluate(RIDER, "org-a");

        assertEquals(ReadinessStatus.PASS, check(report, "ONBOARDING_TYPE_ACTIVE").status());
        ReadinessCheck schema = check(report, "ONBOARDING_SCHEMA_PUBLISHED");
        assertEquals(ReadinessStatus.UNKNOWN, schema.status());
        assertEquals("readiness.onboarding.schemaPublished.unknown", schema.messageKey());
        assertEquals(Map.of("reason", "EVALUATION_FAILED"), schema.params());
        assertEquals("/onboarding-forms?application=" + RIDER, schema.fixPath());
        assertEquals(ReadinessStatus.PASS, check(report, "ONBOARDING_REVIEW_PROCESS_AVAILABLE").status());
    }

    @Test
    void aSlowStoreIsCutOffByTheTimeBudget() {
        OnboardingReadinessService fast = new OnboardingReadinessService(types, schemas, processLookup, Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMillis(100));
        when(types.findAll()).thenAnswer(inv -> {
            new java.util.concurrent.CountDownLatch(1).await(); // never released: only the budget ends it
            return stored;
        });

        long started = System.nanoTime();
        ReadinessReport report = fast.evaluate(RIDER, "org-a");
        long tookMs = (System.nanoTime() - started) / 1_000_000;

        assertTrue(tookMs < 2_000, "answered within the budget, took " + tookMs + " ms");
        assertTrue(report.checks().stream().allMatch(c -> c.status() == ReadinessStatus.UNKNOWN
                && "TIMEOUT".equals(c.params().get("reason"))));
    }
}
