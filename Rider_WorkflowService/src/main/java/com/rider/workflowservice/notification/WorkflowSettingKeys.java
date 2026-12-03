package com.rider.workflowservice.notification;

/**
 * Keys of the workflow settings in Rider_ConfigService's catalogue ({@code config-definitions.json}).
 * The names are queryable history there; never rename them.
 */
public final class WorkflowSettingKeys {

    /** Comma-separated NMS channels used by a step that sets no {@code rider:notifyChannels}. */
    public static final String NOTIFICATION_DEFAULT_CHANNELS = "workflow.notificationDefaultChannels";

    /** The allocation strategy (POOL, ROUND_ROBIN or LEAST_LOADED) used for a process that has no entry of its own. */
    public static final String ALLOCATION_DEFAULT_STRATEGY = "workflow.allocation.defaultStrategy";

    /** Per-process strategies written as {@code processKey=STRATEGY} pairs separated by commas or line breaks. */
    public static final String ALLOCATION_RULES = "workflow.allocation.rules";

    private WorkflowSettingKeys() {
    }
}
