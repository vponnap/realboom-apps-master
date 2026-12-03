package com.railcab.searchsync.domain.document;

import com.railcab.searchsync.domain.job.SyncConstants;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** The deterministic document id, identical to Rider_SearchAPI's {@code SearchIndexService.compositeId}. */
public final class DocumentIds {

    private DocumentIds() {
    }

    /** {@code model.toLowerCase() + ":" + modelKey}. */
    public static String of(String model, String modelKey) {
        return model.toLowerCase(Locale.ROOT) + SyncConstants.ID_SEPARATOR + modelKey;
    }

    /** Whether the id fits the Elasticsearch {@code _id} limit. */
    public static boolean fitsLimit(String id) {
        return id.getBytes(StandardCharsets.UTF_8).length <= SyncConstants.MAX_ID_BYTES;
    }

    /** The model key of an id of the given model, or null when the id is not of that model. */
    public static String keyOf(String model, String id) {
        String prefix = model.toLowerCase(Locale.ROOT) + SyncConstants.ID_SEPARATOR;
        return id != null && id.startsWith(prefix) ? id.substring(prefix.length()) : null;
    }
}
