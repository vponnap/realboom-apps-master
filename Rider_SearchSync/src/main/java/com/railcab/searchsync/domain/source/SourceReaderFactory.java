package com.railcab.searchsync.domain.source;

import com.railcab.searchsync.domain.job.SourceSpec;
import java.util.Collection;
import java.util.Set;

/**
 * Port and SPI of a source type. Any Spring bean implementing this interface is discovered by the registry; a new source
 * type (for example a REST API) is one implementation, with no change to the engine.
 *
 * <p>Implementations must read with keyset (seek) pagination, bind every dynamic value, and never build a query from
 * operator-supplied request values.
 */
public interface SourceReaderFactory {

    /** The {@code source.type} this factory serves. */
    String type();

    /** What this source type can do beyond reading. */
    Set<SourceCapability> capabilities();

    /**
     * Checks the parts of the spec this source type puts into queries (names, static fragments) before any read; throws
     * {@code InvalidJobException} for anything unsafe or malformed.
     */
    default void validate(SourceSpec spec) {
    }

    /** Opens a reader for the spec and request. */
    SourceCursorReader open(SourceSpec spec, ReadRequest request);

    /** Text form of a key, stored in a batch execution context; {@link #decodeKey(String)} reverses it. */
    String encodeKey(Object key);

    /** The native key for its stored text form. */
    Object decodeKey(String encoded);

    /**
     * Which of the given key texts (as they appear in document ids) still exist in the source, honouring the spec's
     * base filter. Required for the KEY_LOOKUP capability.
     */
    default Set<String> existingKeys(SourceSpec spec, Collection<String> keys) {
        throw new UnsupportedOperationException(type() + " does not support key lookup");
    }

    /**
     * Throws when the source has no index whose first field is the spec's updated-at field. Required for INDEX_CHECK.
     */
    default void verifyUpdatedAtIndex(SourceSpec spec) {
        throw new UnsupportedOperationException(type() + " does not support index checks");
    }
}
