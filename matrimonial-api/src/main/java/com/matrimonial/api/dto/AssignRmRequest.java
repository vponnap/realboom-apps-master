package com.matrimonial.api.dto;

import lombok.Data;

@Data
public class AssignRmRequest {

    /**
     * Optional - if omitted, the calling ops user assigns themselves.
     */
    private String opsUserId;

    /**
     * When true, no one is named: a case is opened in the workflow service, which allocates a relationship manager
     * by the configured policy (round robin, least loaded) and reports them back.
     */
    private boolean auto;
}
