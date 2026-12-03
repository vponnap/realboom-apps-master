package com.railcab.config.workspace.domain;

/** Who sees an item inside its organization. */
public enum WorkspaceVisibility {
    /** Only the owner (and the assignee, if any). */
    PRIVATE,
    /** Every member of the organization who may read the workspace. */
    SHARED
}
