package com.railcab.config.workspace.domain;

/** The caller sees the item but may not do this to it (for example edit or delete another user's item). */
public class WorkspaceAccessDeniedException extends RuntimeException {

    public WorkspaceAccessDeniedException(String message) {
        super(message);
    }
}
