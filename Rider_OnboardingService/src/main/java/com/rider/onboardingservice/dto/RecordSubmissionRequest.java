package com.rider.onboardingservice.dto;

import com.rider.onboardingservice.service.SubmissionRecordConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * A signup that was completed by another service (for example a customer an agent added in the matrimony ops app) and
 * is recorded here as an already approved submission, so its answers are stored with every other onboarding answer.
 * The organization is never part of the body: it is the one the calling service acts for (see {@code JwtAuthFilter}).
 *
 * @param typeCode  the onboarding type, e.g. {@code MATRIMONY_AGENT_MEMBER}; must exist and be active
 * @param subjectId the Rider_UAM user id of the account the signup created
 * @param answers   the form answers by schema field key
 * @param source    optional label of where the signup was completed, e.g. {@code AGENT}; logged for tracing only
 */
@Schema(description = "A signup completed elsewhere, recorded as an approved onboarding submission")
public record RecordSubmissionRequest(
        @Schema(example = "MATRIMONY_AGENT_MEMBER")
        @NotBlank @Size(max = SubmissionRecordConstants.MAX_TYPE_CODE_LENGTH) String typeCode,
        @Schema(description = "Rider_UAM user id of the account the signup created")
        @NotBlank @Size(max = SubmissionRecordConstants.MAX_SUBJECT_ID_LENGTH) String subjectId,
        @NotNull Map<String, Object> answers,
        @Schema(example = "AGENT")
        @Size(max = SubmissionRecordConstants.MAX_SOURCE_LENGTH)
        @Pattern(regexp = SubmissionRecordConstants.SOURCE_PATTERN) String source) {
}
