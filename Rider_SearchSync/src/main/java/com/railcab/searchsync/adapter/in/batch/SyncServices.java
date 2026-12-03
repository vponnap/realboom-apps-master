package com.railcab.searchsync.adapter.in.batch;

import com.railcab.searchsync.application.mapping.FieldMapper;
import com.railcab.searchsync.application.sync.Sleeper;
import com.railcab.searchsync.domain.document.DocumentSerializer;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import com.railcab.searchsync.domain.store.WatermarkStore;
import java.time.Clock;

/**
 * The collaborators the job assembly needs, bundled so the factory has a short constructor.
 *
 * @param gateway    the search index
 * @param serializer document serialisation
 * @param watermarks watermark store
 * @param rejected   rejected-record store
 * @param settings   process-wide settings
 * @param sleeper    retry waiting
 * @param mapper     field mapping engine
 * @param clock      time source
 */
public record SyncServices(SearchIndexGateway gateway, DocumentSerializer serializer, WatermarkStore watermarks,
                           RejectedRecordStore rejected, SyncSettings settings, Sleeper sleeper, FieldMapper mapper,
                           Clock clock) {
}
