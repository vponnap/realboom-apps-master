package com.railcab.wallet.domain.port;

import java.util.Map;

/** The approval process of the platform (Rider_WorkflowService change requests), as the wallet uses it. */
public interface ApprovalWorkflow {

    /**
     * What is sent for approval.
     *
     * @param subjectType what kind of record this is
     * @param subjectId   which one
     * @param title       one line for the reviewer's list
     * @param summary     a longer explanation
     * @param before      the state before (the reviewer sees it next to {@code after})
     * @param after       what will be posted when approved
     * @param callbackUrl where the wallet is told to post it once approved
     * @param flowKey     the approval flow that reviews it
     */
    record Submission(String subjectType, String subjectId, String title, String summary, Map<String, Object> before,
                      Map<String, Object> after, String callbackUrl, String flowKey) {
    }

    /** The request the approval process created. */
    record Submitted(String changeRequestId, String status) {
    }

    /** Sends a request for approval as the person who holds {@code bearerToken}; they become the maker. */
    Submitted submit(Submission submission, String bearerToken);
}
