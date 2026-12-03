package com.railcab.searchsync.adapter.in.batch;

import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.domain.error.InvalidRecordException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.source.SourceRecord;
import com.railcab.searchsync.domain.store.RejectionStage;
import org.springframework.batch.core.listener.SkipListener;

/** Records a skipped (invalid) record in the rejected-record store with the run id. */
public final class RejectingSkipListener implements SkipListener<SourceRecord, BulkAction> {

    private final RunContext run;

    public RejectingSkipListener(RunContext run) {
        this.run = run;
    }

    @Override
    public void onSkipInProcess(SourceRecord item, Throwable t) {
        String key = t instanceof InvalidRecordException invalid ? invalid.key() : null;
        String stage = t instanceof InvalidRecordException invalid ? invalid.stage() : RejectionStage.PROCESS;
        run.reject(key, stage, t.getMessage());
        run.onSkipped();
    }
}
