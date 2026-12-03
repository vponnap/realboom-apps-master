package com.railcab.config.qa.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * One API endpoint (a method and a path pattern) with how the automated API tests have used it. Rows come from the
 * gateway privilege catalog (documented) or from calls that matched nothing in it (undocumented). Platform-wide data.
 *
 * @param id             generated UUID
 * @param method         HTTP method
 * @param path           the catalog pattern (for example {@code /api/v1/uam/users/{id}}), or the normalised path when undocumented
 * @param privilegeName  catalog privilege name, null when undocumented
 * @param privilegeId    catalog privilege id, null when undocumented
 * @param service        owning service slug, may be null
 * @param module         catalog module ({@link QaConstants#UNDOCUMENTED_MODULE} when undocumented)
 * @param subModule      catalog sub-module
 * @param operation      catalog operation (CREATE, READ, LIST, UPDATE, DELETE, MANAGE), may be null
 * @param description    catalog description, may be null
 * @param documented     whether the current catalog has it
 * @param hitCount       scenario executions that called it
 * @param callCount      calls made to it
 * @param lastHitAt      start of the newest run that called it, null when never
 * @param lastHitRunId   that run
 * @param mappedTestKeys keys of the test cases that called it, newest first, at most 50
 * @param firstSeenAt    when the row was created
 * @param syncedAt       last catalog sync that listed it, null for an undocumented row
 */
public record QaEndpoint(String id, String method, String path, String privilegeName, Integer privilegeId, String service,
                         String module, String subModule, String operation, String description, boolean documented,
                         long hitCount, long callCount, Instant lastHitAt, String lastHitRunId, List<String> mappedTestKeys,
                         Instant firstSeenAt, Instant syncedAt) {

    /** The lookup key of a row: method and path. */
    public String key() {
        return key(method, path);
    }

    public static String key(String method, String path) {
        return method + " " + path;
    }

    /** Whether any scenario has called it. */
    public boolean tested() {
        return hitCount > 0;
    }

    /** The same row with the catalog fields of a sync (the hit history is kept). */
    public QaEndpoint withCatalog(String name, Integer pid, String serviceSlug, String moduleName, String subModuleName,
                                  String op, String text, Instant at) {
        return new QaEndpoint(id, method, path, name, pid, serviceSlug, moduleName, subModuleName, op, text, true, hitCount,
                callCount, lastHitAt, lastHitRunId, mappedTestKeys, firstSeenAt, at);
    }

    /** The same row no longer in the catalog (the hit history is kept). */
    public QaEndpoint retired() {
        return new QaEndpoint(id, method, path, privilegeName, privilegeId, service, module, subModule, operation, description,
                false, hitCount, callCount, lastHitAt, lastHitRunId, mappedTestKeys, firstSeenAt, syncedAt);
    }

    /**
     * The same row after calls from one run: more scenario executions and calls, the run as the newest when it started
     * at or after the current newest, and the test case keys put first (newest first, at most 50, no repeats).
     */
    public QaEndpoint withHits(long scenarios, long calls, Instant runStartedAt, String runId, List<String> testKeys) {
        boolean newest = lastHitAt == null || !runStartedAt.isBefore(lastHitAt);
        LinkedHashSet<String> keys = new LinkedHashSet<>(testKeys);
        keys.addAll(mappedTestKeys);
        List<String> kept = new ArrayList<>(keys).subList(0, Math.min(keys.size(), QaConstants.MAX_MAPPED_TEST_KEYS));
        return new QaEndpoint(id, method, path, privilegeName, privilegeId, service, module, subModule, operation, description,
                documented, hitCount + scenarios, callCount + calls, newest ? runStartedAt : lastHitAt,
                newest ? runId : lastHitRunId, List.copyOf(kept), firstSeenAt, syncedAt);
    }

    /** The same row with the hit history of an undocumented row that turned out to be this endpoint. */
    public QaEndpoint mergedWith(QaEndpoint other) {
        if (other.lastHitAt() == null) {
            return this;
        }
        return withHits(other.hitCount(), other.callCount(), other.lastHitAt(), other.lastHitRunId(), other.mappedTestKeys());
    }
}
