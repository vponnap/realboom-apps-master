package com.railcab.config.setting;

import java.util.regex.Pattern;

/** Constants shared by the setting services. */
public final class SettingConstants {

    private SettingConstants() {
    }

    /** Change request subject type used with Rider_WorkflowService. */
    public static final String SUBJECT_TYPE = "CONFIG_SETTING";

    /** Path (below the callback base URL) Workflow calls to apply an approved change. */
    public static final String APPLY_PATH = "/api/v1/config/internal/changes/apply";

    /** Allowed shape of a city code (stored upper case). */
    public static final Pattern CITY_CODE = Pattern.compile("^[A-Z0-9_-]{2,20}$");

    /** Longest reason accepted. */
    public static final int MAX_REASON_LENGTH = 500;

    /** Page size used by the history and changes feed when the caller gives none. */
    public static final int DEFAULT_PAGE_SIZE = 50;

    /** Most rows one {@code /internal/changes} answer carries. */
    public static final int MAX_CHANGES_PER_FEED = 1000;

    /** Recent changes shown on the setting detail. */
    public static final int RECENT_CHANGES = 10;

    /** Scheduler lock names. */
    public static final String LOCK_ACTIVATION = "config-scheduled-activation";
    public static final String LOCK_OUTBOX = "config-outbox-relay";

    /** Lease length of the scheduled-activation lock. */
    public static final long ACTIVATION_LOCK_TTL_MS = 60_000;

    /** Most due values activated in one round. */
    public static final int ACTIVATION_BATCH = 200;

    /** Longest value accepted, in characters. */
    public static final int MAX_VALUE_LENGTH = 20_000;

    /** Id of the single row of the global change counter. */
    public static final int VERSION_COUNTER_ID = 1;

    /** City placeholder that matches nothing, used when resolving without a city. */
    public static final String NO_CITY = "*";

    /** Separator of the parts of a change-request subject id ({@code key|scope|cityCode}). */
    public static final String SUBJECT_ID_SEPARATOR = "|";

    /* Fields of a setting snapshot (hashed for stale checks and sent to Workflow as before/after). */
    public static final String SNAPSHOT_TENANT_ID = "tenantId";
    public static final String SNAPSHOT_KEY = "key";
    public static final String SNAPSHOT_SCOPE = "scope";
    public static final String SNAPSHOT_CITY_CODE = "cityCode";
    public static final String SNAPSHOT_VALUE = "value";
    public static final String SNAPSHOT_VERSION = "version";
    public static final String SNAPSHOT_ACTION = "action";
    public static final String SNAPSHOT_REASON = "reason";
    public static final String SNAPSHOT_MAKER = "maker";
    public static final String SNAPSHOT_EFFECTIVE_FROM = "effectiveFrom";
}
