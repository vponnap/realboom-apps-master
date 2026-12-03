package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.domain.index.BulkAction;
import java.nio.charset.StandardCharsets;

/**
 * The exact number of bytes an action adds to a bulk request body (NDJSON): the action line, the source line (index and
 * merge) and the two newlines. Used to cut requests by size instead of by item count.
 */
public final class BulkSizing {

    private static final String ACTION_LINE_FORMAT = "{\"%s\":{\"_index\":%s,\"_id\":%s}}";
    private static final String MERGE_PREFIX = "{\"doc\":";
    private static final String MERGE_SUFFIX = ",\"doc_as_upsert\":true}";

    private BulkSizing() {
    }

    /** The bytes of one action in a request to {@code index}. */
    public static int bytesOf(BulkAction.Type type, String index, String id, String source) {
        String verb = switch (type) {
            case INDEX -> "index";
            case MERGE -> "update";
            case DELETE -> "delete";
        };
        int total = utf8(String.format(ACTION_LINE_FORMAT, verb, quote(index), quote(id))) + 1;
        if (type == BulkAction.Type.INDEX) {
            total += utf8(source) + 1;
        } else if (type == BulkAction.Type.MERGE) {
            total += utf8(MERGE_PREFIX) + utf8(source) + utf8(MERGE_SUFFIX) + 1;
        }
        return total;
    }

    /** The source line of a merge action as sent to Elasticsearch. */
    public static String mergeBody(String source) {
        return MERGE_PREFIX + source + MERGE_SUFFIX;
    }

    private static int utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    /** A JSON string literal. */
    static String quote(String text) {
        StringBuilder out = new StringBuilder(text.length() + 2).append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
