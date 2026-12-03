package com.railcab.searchsync.application.plan;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** The source types available in this process: every {@link SourceReaderFactory} that was discovered. */
public final class SourceRegistry {

    private final Map<String, SourceReaderFactory> factories = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public SourceRegistry(Collection<SourceReaderFactory> discovered) {
        for (SourceReaderFactory factory : discovered) {
            SourceReaderFactory previous = factories.put(factory.type(), factory);
            if (previous != null) {
                throw new IllegalStateException("two source factories claim the type '" + factory.type() + "'");
            }
        }
    }

    /** The factory of a source type. */
    public SourceReaderFactory require(String type) {
        SourceReaderFactory factory = factories.get(type);
        if (factory == null) {
            throw new InvalidJobException("no source type '" + type + "' (available: " + factories.keySet() + ")");
        }
        return factory;
    }

    /** The registered type names. */
    public java.util.Set<String> types() {
        return java.util.Collections.unmodifiableSet(factories.keySet());
    }
}
