package com.rider.onboardingservice.answers;

import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;

import java.util.Map;

/**
 * Keeps the answers of every onboarding type in a store of their own (one table, or one collection, per type) next to the
 * canonical copy in {@code onboarding_submissions.answers}, so a type's answers can be queried, reported on and joined by
 * field. Which database does it is a deployment choice ({@code onboarding.answers.store}); the callers only know this
 * interface:
 * <ul>
 *   <li>{@code sql}  - {@link SqlSubmissionAnswerStore}: a table per type, a typed column per field, new columns added when
 *       a schema version is published.</li>
 *   <li>{@code none} - {@link NoOpSubmissionAnswerStore}: only the JSON copy is kept.</li>
 *   <li>A document database (for example MongoDB) is another implementation of this interface: a collection per type needs
 *       no schema change at all, so {@link #syncSchema} would only create the collection and its index.</li>
 * </ul>
 * The JSON copy stays the source of truth, so implementations must never let a failure here break an applicant's request.
 */
public interface SubmissionAnswerStore {

    /** Makes the type's store match the schema: creates it, and adds whatever a newly published version needs. */
    void syncSchema(String typeCode, OnboardingSchemaDefinition definition);

    /**
     * Writes the answers of one <i>completed</i> submission (inserts, or replaces what was saved before): call it when a
     * submission is submitted after its required-field check, or recorded as completed, never for a draft save. An
     * implementation may skip a row whose required answers are missing (logging which fields), never failing the caller.
     */
    void save(String submissionId, String typeCode, int schemaVersion, Map<String, Object> answers,
              OnboardingSchemaDefinition definition);
}
