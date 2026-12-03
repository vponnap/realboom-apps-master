package com.railcab.searchsync.domain.source;

/** An open, forward-only read of a source. Not thread safe. */
public interface SourceCursorReader extends AutoCloseable {

    /** The next record, or null when the source is exhausted. */
    SourceRecord next();

    /** Releases the underlying cursor/connection; never throws. */
    @Override
    void close();
}
