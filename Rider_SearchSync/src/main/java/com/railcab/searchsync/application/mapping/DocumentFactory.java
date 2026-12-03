package com.railcab.searchsync.application.mapping;

import com.railcab.searchsync.domain.document.DocumentIds;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.error.InvalidRecordException;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.rules.Values;
import com.railcab.searchsync.domain.source.SourceRecord;
import com.railcab.searchsync.domain.store.RejectionConstants;
import com.railcab.searchsync.domain.store.RejectionStage;
import java.time.Clock;
import java.util.Map;

/** Builds the search document for a source record of a job, or rejects the record. */
public final class DocumentFactory {

    private final FieldMapper mapper;
    private final Clock clock;

    public DocumentFactory(FieldMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Maps a record to its document.
     *
     * @throws InvalidRecordException when the record has no key, the id is too long, or a value does not fit its slot
     */
    public SearchDocument build(JobSpec job, SourceRecord record) {
        String key = Values.keyText(record.key());
        if (key == null || key.isBlank()) {
            throw new InvalidRecordException(null, RejectionStage.PROCESS, RejectionConstants.SOURCE_KEY_MISSING);
        }
        String id = DocumentIds.of(job.model(), key);
        if (!DocumentIds.fitsLimit(id)) {
            throw new InvalidRecordException(key, RejectionStage.PROCESS, RejectionConstants.ID_EXCEEDS_512_BYTES);
        }
        try {
            Map<String, Object> payload = mapper.payload(job, record.values());
            return SlotDocumentAssembler.assemble(job.model(), key, payload, clock.instant(), job.ownership().isOrganization());
        } catch (RuntimeException e) {
            throw new InvalidRecordException(key, RejectionStage.PROCESS,
                    RejectionConstants.INVALID_VALUE_PREFIX + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}
