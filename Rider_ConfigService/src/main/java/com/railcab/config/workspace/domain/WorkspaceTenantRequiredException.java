package com.railcab.config.workspace.domain;

/** The session has no organization, so there is no workspace to use. */
public class WorkspaceTenantRequiredException extends RuntimeException {

    public WorkspaceTenantRequiredException() {
        super("Sign in to an organization to use the workspace");
    }
}
