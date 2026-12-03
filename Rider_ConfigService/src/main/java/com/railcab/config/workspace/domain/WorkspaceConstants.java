package com.railcab.config.workspace.domain;

import java.util.regex.Pattern;

/** Fixed limits of the operations workspace (notes, to-dos, tasks, record notes and handover notes). */
public final class WorkspaceConstants {

    public static final int MAX_TITLE_LENGTH = 200;
    public static final int MAX_BODY_LENGTH = 4000;
    public static final int MAX_REF_TYPE_LENGTH = 40;
    public static final int MAX_REF_ID_LENGTH = 100;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    /** What a record type looks like: letters, digits, dot, dash, underscore (for example MATRIMONY_PROFILE). */
    public static final Pattern REF_TYPE_PATTERN = Pattern.compile("[A-Za-z0-9._-]+");

    private WorkspaceConstants() {
    }
}
