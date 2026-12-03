package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * One change request with both snapshots and the computed field-level difference, for a checker to review.
 *
 * @param request the request itself
 * @param before  the previous value
 * @param after   the proposed value
 * @param diff    what differs, with counts of added, removed and changed fields
 */
public record ChangeRequestDetail(ChangeRequestView request, JsonNode before, JsonNode after, JsonDiff.Result diff) {
}
