package com.railcab.config.workspace.adapter.out;

/** Stored field names used in queries by the workspace JPA and Mongo adapters. */
public final class WorkspacePersistenceConstants {

    private WorkspacePersistenceConstants() {
    }

    public static final String FIELD_ID = "id";
    /** Mongo primary key field. */
    public static final String FIELD_MONGO_ID = "_id";
    public static final String FIELD_CREATED_AT = "createdAt";
    public static final String FIELD_TENANT_ID = "tenantId";
    public static final String FIELD_OWNER_ID = "ownerId";
    public static final String FIELD_ASSIGNEE_ID = "assigneeId";
    public static final String FIELD_VISIBILITY = "visibility";
    public static final String FIELD_KIND = "kind";
    public static final String FIELD_STATUS = "status";
    public static final String FIELD_PRIORITY = "priority";
    public static final String FIELD_REF_TYPE = "refType";
    public static final String FIELD_REF_ID = "refId";
    public static final String FIELD_DUE_AT = "dueAt";
    public static final String FIELD_REMIND_AT = "remindAt";
}
