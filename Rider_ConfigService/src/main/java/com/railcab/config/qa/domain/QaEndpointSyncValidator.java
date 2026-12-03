package com.railcab.config.qa.domain;

import java.util.List;
import java.util.Locale;

/** Validates a catalog sync. Pure and stateless; throws {@link QaValidationException} with up to 20 problems. */
public final class QaEndpointSyncValidator {

    private QaEndpointSyncValidator() {
    }

    /**
     * Checks a sync request.
     *
     * @param source  free text saying where the catalog came from, optional
     * @param entries the catalog entries
     * @throws QaValidationException when the entries are missing, too many, or an entry is wrong
     */
    public static void validate(String source, List<QaCatalogEntry> entries) {
        QaProblems p = new QaProblems();
        if (source != null && source.length() > QaConstants.MAX_SYNC_SOURCE) {
            p.add("source: at most " + QaConstants.MAX_SYNC_SOURCE + " characters");
        }
        if (entries == null) {
            p.add("entries: must be an array");
        } else if (entries.size() > QaConstants.MAX_SYNC_ENTRIES) {
            p.add("entries: at most " + QaConstants.MAX_SYNC_ENTRIES + " entries");
        } else {
            for (int i = 0; i < entries.size() && !p.full(); i++) {
                entry(entries.get(i), "entries[" + i + "]", p);
            }
        }
        p.throwIfAny();
    }

    private static void entry(QaCatalogEntry e, String at, QaProblems p) {
        if (e == null) {
            p.add(at + ": must be an object");
            return;
        }
        if (e.path() == null || !e.path().startsWith("/") || e.path().length() > QaConstants.MAX_ENDPOINT_PATH
                || e.path().chars().anyMatch(Character::isWhitespace)) {
            p.add(at + ".path: must start with / and be at most " + QaConstants.MAX_ENDPOINT_PATH + " characters without spaces");
        }
        if (e.operation() != null && !QaConstants.OPERATIONS.contains(e.operation())) {
            p.add(at + ".operation: must be CREATE, READ, LIST, UPDATE, DELETE or MANAGE");
        }
        if (e.method() != null && e.method().stream().anyMatch(m -> m == null
                || !QaConstants.HTTP_METHODS.contains(m.toUpperCase(Locale.ROOT)))) {
            p.add(at + ".method: each must be one of " + String.join(", ", QaConstants.METHOD_ORDER));
        } else if ((e.method() == null || e.method().isEmpty()) && e.methods().isEmpty()) {
            p.add(at + ".method: give the methods or a known operation");
        }
        text(e.privilegeName(), at + ".privilegeName", QaConstants.MAX_CATALOG_NAME, p);
        text(e.service(), at + ".service", QaConstants.MAX_CATALOG_MODULE, p);
        text(e.module(), at + ".module", QaConstants.MAX_CATALOG_MODULE, p);
        text(e.subModule(), at + ".subModule", QaConstants.MAX_SUB_MODULE_LENGTH, p);
        text(e.description(), at + ".description", QaConstants.MAX_CATALOG_TEXT, p);
    }

    private static void text(String value, String at, int max, QaProblems p) {
        if (value != null && value.length() > max) {
            p.add(at + ": at most " + max + " characters");
        }
    }
}
