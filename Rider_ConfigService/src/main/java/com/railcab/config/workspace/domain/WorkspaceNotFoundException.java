package com.railcab.config.workspace.domain;

/** No item with this id is visible to the caller (it does not exist, or belongs to another organization or user). */
public class WorkspaceNotFoundException extends RuntimeException {

    public WorkspaceNotFoundException(String id) {
        super("Workspace item not found: " + id);
    }
}
