package com.railcab.searchsync.support;

import com.railcab.searchsync.domain.store.RejectedRecord;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import com.railcab.searchsync.domain.store.WatermarkStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory watermark and rejected-record stores for tests. */
public final class InMemoryStores {

    private InMemoryStores() {
    }

    /** Watermarks by job and scope. */
    public static final class Watermarks implements WatermarkStore {
        public final Map<String, Instant> values = new HashMap<>();

        @Override
        public Optional<Instant> find(String job, String scope) {
            return Optional.ofNullable(values.get(job + "|" + scope));
        }

        @Override
        public void save(String job, String scope, Instant watermark, String runId) {
            values.put(job + "|" + scope, watermark);
        }
    }

    /** Rejected records in a list. */
    public static final class Rejected implements RejectedRecordStore {
        public final List<RejectedRecord> records = new ArrayList<>();

        @Override
        public void record(RejectedRecord rejected) {
            records.add(rejected);
        }

        @Override
        public long countForRun(String runId) {
            return records.stream().filter(r -> r.runId().equals(runId)).count();
        }

        @Override
        public int purgeOlderThan(Instant cutoff) {
            int before = records.size();
            records.removeIf(r -> r.at().isBefore(cutoff));
            return before - records.size();
        }
    }
}
