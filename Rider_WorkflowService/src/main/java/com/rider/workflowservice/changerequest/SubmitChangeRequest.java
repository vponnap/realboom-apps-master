package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/workflow/change-requests}. {@code before} and {@code after} are the full previous and
 * proposed values of the record, each a JSON object of at most 256 KB; this service never interprets them.
 *
 * @param subjectType       what kind of record this is, e.g. {@code PRICING_CONFIG}
 * @param subjectId         which record of that kind
 * @param title             one line for the checker's list
 * @param summary           optional longer explanation of the change
 * @param before            the current value of the record, exactly as its owner returns it
 * @param after             the value the maker wants it to become
 * @param callbackUrl       where the owner is told to apply the change once approved (http or https)
 * @param flowKey           optional process that reviews it; defaults to {@code change-approval}
 * @param previousRequestId optional earlier request this one replaces (for example a STALE or REJECTED one)
 * @param comment           optional note from the maker to the checker
 */
public record SubmitChangeRequest(
        @NotBlank @Size(max = ChangeRequestConstants.MAX_SUBJECT_TYPE) String subjectType,
        @NotBlank @Size(max = ChangeRequestConstants.MAX_SUBJECT_ID) String subjectId,
        @NotBlank @Size(max = ChangeRequestConstants.MAX_TITLE) String title,
        String summary,
        @NotNull JsonNode before,
        @NotNull JsonNode after,
        @NotBlank @Size(max = ChangeRequestConstants.MAX_CALLBACK_URL) String callbackUrl,
        @Size(max = ChangeRequestConstants.MAX_FLOW_KEY) String flowKey,
        String previousRequestId,
        String comment
) {
}
