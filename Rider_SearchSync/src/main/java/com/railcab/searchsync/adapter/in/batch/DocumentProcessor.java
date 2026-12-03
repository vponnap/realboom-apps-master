package com.railcab.searchsync.adapter.in.batch;

import com.railcab.searchsync.application.mapping.DocumentFactory;
import com.railcab.searchsync.application.sync.ActionFactory;
import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.source.SourceRecord;
import org.springframework.batch.infrastructure.item.ItemProcessor;

/** Maps a source record to a sized bulk action; an invalid record throws and is skipped (and recorded) by the step. */
public final class DocumentProcessor implements ItemProcessor<SourceRecord, BulkAction> {

    private final DocumentFactory documents;
    private final ActionFactory actions;
    private final RunContext run;

    public DocumentProcessor(DocumentFactory documents, ActionFactory actions, RunContext run) {
        this.documents = documents;
        this.actions = actions;
        this.run = run;
    }

    @Override
    public BulkAction process(SourceRecord item) {
        SearchDocument document = documents.build(run.job(), item);
        run.onTransformed(document.ownerKey() != null);
        return actions.write(document);
    }
}
