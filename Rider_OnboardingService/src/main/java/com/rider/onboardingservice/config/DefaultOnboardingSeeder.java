package com.rider.onboardingservice.config;

import com.rider.onboardingservice.service.OnboardingConstants;
import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.OnboardingTypeRequest;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingTypeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds a default CUSTOMER + DRIVER onboarding type, each with a published v1 schema, on a
 * fresh deployment -- so CustomerApp/DriverApp's OnboardingFormScreen has something real to
 * render out of the box instead of always hitting NotFoundException on GET active-schema.
 * Ops admins can still edit/version these further via AdminWeb's onboarding-types screen --
 * this is a starting point, not a fixed/immutable schema. The actual step/field trees live in
 * {@link DefaultOnboardingDefinitions}, shared with AdminWeb's "Load Defaults" builder action
 * (see AdminOnboardingSchemaController's default-schema endpoint) since this seeder only ever
 * runs once per type -- a later change to the definitions here does NOT retroactively update
 * an already-published schema; "Load Defaults" is how an admin re-syncs one by hand.
 *
 * Application-level (CommandLineRunner), not a SQL migration -- matches Rider_UAM's
 * UamBootstrapRunner (seeds permissions/roles/bootstrap admin via its own repositories the
 * same way, not raw INSERTs) and Rider_AdminAPI's DefaultAdminSeeder equivalent, rather than
 * hand-writing JSONB literals in Flyway. Runs every boot; idempotent via checking the type and
 * the schema INDEPENDENTLY (not just "does the type exist") -- a type with zero schema
 * versions (e.g. created via AdminWeb's "New Type" form before ever authoring a draft) must
 * still get the default schema seeded under it, not be skipped forever just because the type
 * row is already there. Never touches a type that already has at least one schema version --
 * that's the actual "ops admin has customized this" signal.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DefaultOnboardingSeeder implements CommandLineRunner {

    /** Default Rider_WorkflowService process for the Driver type (shipped in that service's processes/). */
    static final String DRIVER_REVIEW_PROCESS = OnboardingConstants.DRIVER_REVIEW_PROCESS_KEY;

    private final OnboardingTypeRepository onboardingTypeRepository;
    private final OnboardingTypeService onboardingTypeService;
    private final OnboardingSchemaService onboardingSchemaService;

    @Override
    public void run(String... args) {
        // A CommandLineRunner exception fails the whole application context by default -- a bug
        // or unexpected pre-existing row shape in this best-effort seeding must never take the
        // entire service down (and one type's failure must not block the other's).
        trySeed(OnboardingDomainConstants.TYPE_CUSTOMER, "Customer Onboarding", false, null, DefaultOnboardingDefinitions.customerDefinition());
        // Drivers are reviewed in two steps (verify documents, then final approval): the default process
        // that ships with Rider_WorkflowService. Edit it there; this only names it.
        trySeed(OnboardingDomainConstants.TYPE_DRIVER, "Driver Onboarding", true, DRIVER_REVIEW_PROCESS, DefaultOnboardingDefinitions.driverDefinition());
        // Matrimony members are verified by a person before the account exists, like drivers: the submission goes to the
        // generic review process and only an approval creates the account (and sends the sign-in details). An admin can
        // pick another process, or change this, in the onboarding-types screen; V6 turns it on for a type seeded earlier.
        trySeed(ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE, "Matrimony Member Onboarding", true, null,
                DefaultOnboardingDefinitions.matrimonyMemberDefinition());
        // The agent's "Add customer" form: definition only, nobody submits to it, so no review.
        trySeed(ApplicationProvisioningConstants.MATRIMONY_AGENT_MEMBER_TYPE, "Matrimony Agent-Assisted Registration", false,
                null, DefaultOnboardingDefinitions.matrimonyAgentMemberDefinition());
    }

    private void trySeed(String code, String displayName, boolean requiresReview, String reviewProcessKey, OnboardingSchemaDefinition definition) {
        try {
            seedIfAbsent(code, displayName, requiresReview, reviewProcessKey, definition);
        } catch (Exception e) {
            log.error("Failed to seed default {} onboarding config -- continuing startup regardless.", code, e);
        }
    }

    private void seedIfAbsent(String code, String displayName, boolean requiresReview, String reviewProcessKey, OnboardingSchemaDefinition definition) {
        if (!onboardingTypeRepository.existsByCode(code)) {
            OnboardingTypeRequest typeRequest = new OnboardingTypeRequest();
            typeRequest.setCode(code);
            typeRequest.setDisplayName(displayName);
            typeRequest.setRequiresReview(requiresReview);
            typeRequest.setWorkflowProcessKey(reviewProcessKey);
            onboardingTypeService.create(typeRequest);
            log.info("Seeded default {} onboarding type.", code);
        } else if (reviewProcessKey != null) {
            // A type seeded before review processes existed: give it the default, never overriding a choice.
            onboardingTypeService.setWorkflowProcessKeyIfAbsent(code, reviewProcessKey);
        }

        if (!onboardingSchemaService.listVersions(code).isEmpty()) {
            republishIfMissingProvisioningField(code, definition);
            return;
        }

        var draft = onboardingSchemaService.createDraft(code, definition);
        onboardingSchemaService.publish(code, draft.getVersion());
        log.info("Seeded a published v1 onboarding schema for {}.", code);
    }

    /**
     * Self-heals a published schema that predates the 'mobile' field: AccountProvisioningService
     * needs that exact key to create the Rider_UAM account, so every submission against such a
     * schema ends in ACCOUNT_CREATION_FAILED no matter what the applicant fills in. Publishes the
     * defaults as a new version (the old one is archived, existing submissions stay pinned to it).
     * Only triggers on that specific gap -- a schema that already has 'mobile' is never touched,
     * so genuine admin customizations are preserved.
     */
    private void republishIfMissingProvisioningField(String code, OnboardingSchemaDefinition definition) {
        OnboardingSchemaDefinition published;
        try {
            published = onboardingSchemaService.readDefinition(onboardingSchemaService.getActivePublishedEntity(code));
        } catch (Exception e) {
            return; // nothing published (e.g. draft-only) -- not this method's concern
        }
        // The agent's form also needs the consent the agent gives that they collected the fee.
        String missing = !hasField(published, "mobile") ? "mobile"
                : ApplicationProvisioningConstants.MATRIMONY_AGENT_MEMBER_TYPE.equals(code) && !hasField(published, "consentCollected")
                        ? "consentCollected" : null;
        if (missing == null) {
            return;
        }
        var draft = onboardingSchemaService.createDraft(code, definition);
        onboardingSchemaService.publish(code, draft.getVersion());
        log.warn("Published {} onboarding schema had no '{}' field -- published defaults as v{}.", code, missing,
                draft.getVersion());
    }

    private static boolean hasField(OnboardingSchemaDefinition published, String key) {
        return published.getSteps() != null && published.getSteps().stream()
                .filter(step -> step.getFields() != null)
                .flatMap(step -> step.getFields().stream())
                .anyMatch(field -> key.equals(field.getKey()));
    }
}
