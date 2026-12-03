package com.railcab.searchsync.adapter.in.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceRecord;
import com.railcab.searchsync.support.InMemorySource;
import com.railcab.searchsync.support.InMemoryStores;
import com.railcab.searchsync.support.TestJobs;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.batch.infrastructure.item.ExecutionContext;

/** The reader saves the position of the last record it handed out and a reopened reader continues strictly after it. */
class SourceItemReaderTest {

    private final InMemorySource source = new InMemorySource();

    private SourceItemReader reader() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            rows.add(Map.of("id", "k" + i, "tenant", "t", "changed", Instant.parse("2026-01-01T00:00:00Z").plusSeconds(i)));
        }
        source.table("users", rows);
        return new SourceItemReader(source, TestJobs.users().source(), () -> ReadRequest.all(10),
                TestJobs.run(TestJobs.users(), TestJobs.options(SyncMode.FULL), new InMemoryStores.Rejected()));
    }

    @Test
    void aReopenedReaderContinuesAfterTheSavedCursor() throws Exception {
        SourceItemReader first = reader();
        ExecutionContext context = new ExecutionContext();
        first.open(context);
        assertThat(first.read().key()).isEqualTo("k1");
        assertThat(first.read().key()).isEqualTo("k2");
        first.update(context);
        first.close();
        assertThat(context.getString(BatchConstants.CTX_CURSOR_KEY)).isEqualTo("k2");

        SourceItemReader second = reader();
        second.open(context);
        List<Object> keys = new ArrayList<>();
        SourceRecord record;
        while ((record = second.read()) != null) {
            keys.add(record.key());
        }
        second.close();
        assertThat(keys).containsExactly("k3", "k4", "k5");
    }

    @Test
    void anUntouchedReaderSavesNothingAndStartsAtTheBeginning() throws Exception {
        SourceItemReader reader = reader();
        ExecutionContext context = new ExecutionContext();
        reader.open(context);
        reader.update(context);
        assertThat(context.containsKey(BatchConstants.CTX_CURSOR_KEY)).isFalse();
        assertThat(reader.read().key()).isEqualTo("k1");
        reader.close();
    }
}
