package com.railcab.searchsync.adapter.in.batch;

import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCursor;
import com.railcab.searchsync.domain.source.SourceCursorReader;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import com.railcab.searchsync.domain.source.SourceRecord;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.ItemStreamReader;

/**
 * Spring Batch reader over a {@link SourceReaderFactory}. The position of the last record handed out is saved in the step's
 * execution context at every chunk commit, so a restarted step continues strictly after it (keyset resume, no re-reading
 * from the start and no offset).
 */
public final class SourceItemReader implements ItemStreamReader<SourceRecord> {

    private final SourceReaderFactory factory;
    private final SourceSpec spec;
    private final Supplier<ReadRequest> request;
    private final RunContext run;
    private SourceCursorReader reader;
    private SourceCursor last;

    /**
     * Creates the reader.
     *
     * @param factory the source factory
     * @param spec    what to read (the active or the archive source)
     * @param request builds the request when the step opens (the read window is known only after the prepare step)
     * @param run     the run, for counters
     */
    public SourceItemReader(SourceReaderFactory factory, SourceSpec spec, Supplier<ReadRequest> request, RunContext run) {
        this.factory = factory;
        this.spec = spec;
        this.request = request;
        this.run = run;
    }

    @Override
    public void open(ExecutionContext context) throws ItemStreamException {
        ReadRequest base = request.get();
        SourceCursor resume = null;
        if (context.containsKey(BatchConstants.CTX_CURSOR_KEY)) {
            Object key = factory.decodeKey(context.getString(BatchConstants.CTX_CURSOR_KEY));
            Instant updated = context.containsKey(BatchConstants.CTX_CURSOR_UPDATED)
                    ? Instant.parse(context.getString(BatchConstants.CTX_CURSOR_UPDATED)) : null;
            resume = new SourceCursor(updated, key);
            last = resume;
        }
        reader = factory.open(spec, resume == null ? base : base.resumingAfter(resume));
    }

    @Override
    public SourceRecord read() {
        SourceRecord record = reader.next();
        if (record == null) {
            return null;
        }
        last = new SourceCursor(record.updatedAt(), record.key());
        run.onRead(record.updatedAt());
        return record;
    }

    @Override
    public void update(ExecutionContext context) throws ItemStreamException {
        if (last == null) {
            return;
        }
        context.putString(BatchConstants.CTX_CURSOR_KEY, factory.encodeKey(last.key()));
        if (last.updatedAt() != null) {
            context.putString(BatchConstants.CTX_CURSOR_UPDATED, last.updatedAt().toString());
        }
    }

    @Override
    public void close() throws ItemStreamException {
        if (reader != null) {
            reader.close();
        }
    }
}
