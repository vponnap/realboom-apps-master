package com.rider.onboardingservice.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * The step -> field tree that admins author for an onboarding type, e.g.:
 * <pre>
 * {
 *   "steps": [
 *     { "key": "personal_info", "title": "Personal Details", "fields": [
 *         { "key": "fullName", "label": "Full Name", "type": "TEXT", "required": true }
 *     ] }
 *   ]
 * }
 * </pre>
 * This same tree is (de)serialized to/from OnboardingSchemaEntity#definition (JSONB) and is
 * also the exact request/response body for the schema-authoring admin endpoints — see that
 * entity's javadoc for why no separate DTO/mapping layer exists.
 */
@Data
@NoArgsConstructor
public class OnboardingSchemaDefinition {
    private List<SchemaStep> steps = new ArrayList<>();
}
