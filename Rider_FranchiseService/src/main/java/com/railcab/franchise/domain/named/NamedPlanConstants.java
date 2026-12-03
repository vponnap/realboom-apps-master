package com.railcab.franchise.domain.named;

/** Fixed limits of named plans. */
public final class NamedPlanConstants {

    /** Longest plan name. */
    public static final int MAX_NAME_LENGTH = 120;

    /** Longest plan code (the column and {@link com.railcab.franchise.domain.rule.RuleScope#PLAN_CODE_PATTERN}). */
    public static final int MAX_CODE_LENGTH = 60;

    /** Most named plans one list returns; an organization keeps a handful per kind and application. */
    public static final int MAX_LIST = 500;

    private NamedPlanConstants() {
    }
}
