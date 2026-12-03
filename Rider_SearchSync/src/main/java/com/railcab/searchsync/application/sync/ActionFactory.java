package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.application.mapping.FieldMapper;
import com.railcab.searchsync.domain.document.DocumentSerializer;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.WriteMode;
import java.util.List;

/** Turns documents (and ids to delete) into sized bulk actions for one job and target index. */
public final class ActionFactory {

    private final DocumentSerializer serializer;
    private final JobSpec job;
    private final String index;
    private final List<String> mappedSlots;

    public ActionFactory(DocumentSerializer serializer, JobSpec job, String index) {
        this.serializer = serializer;
        this.job = job;
        this.index = index;
        this.mappedSlots = FieldMapper.mappedSlots(job);
    }

    /** A factory that can only build delete actions (no document serialisation needed). */
    public static ActionFactory forDeletes(JobSpec job, String index) {
        return new ActionFactory(null, job, index);
    }

    /** The write action for a document: a full index or a merge, as the job says. */
    public BulkAction write(SearchDocument document) {
        if (job.writeMode() == WriteMode.MERGE) {
            String source = serializer.toMergeJson(document, mappedSlots);
            return new BulkAction(BulkAction.Type.MERGE, document.id(), source,
                    BulkSizing.bytesOf(BulkAction.Type.MERGE, index, document.id(), source));
        }
        String source = serializer.toIndexJson(document);
        return new BulkAction(BulkAction.Type.INDEX, document.id(), source,
                BulkSizing.bytesOf(BulkAction.Type.INDEX, index, document.id(), source));
    }

    /** A delete action for a document id. */
    public BulkAction delete(String id) {
        return new BulkAction(BulkAction.Type.DELETE, id, null, BulkSizing.bytesOf(BulkAction.Type.DELETE, index, id, null));
    }
}
