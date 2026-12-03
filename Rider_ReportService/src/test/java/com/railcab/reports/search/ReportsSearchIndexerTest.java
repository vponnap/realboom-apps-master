package com.railcab.reports.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.RedisStreamCommands.XAddOptions;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.Record;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;

/** Publishing to the search service's stream: the message shape it reads, best effort, and switchable off. */
@SuppressWarnings({"unchecked", "rawtypes"})
class ReportsSearchIndexerTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final StreamOperations streams = mock(StreamOperations.class);
    private final ReportsSearchProperties properties = new ReportsSearchProperties();
    private final ReportsSearchIndexer indexer = new ReportsSearchIndexer(redis, properties, new ObjectMapper());

    @BeforeEach
    void setUp() {
        doReturn(streams).when(redis).opsForStream();
    }

    private static ReportsMetadata report() {
        ReportsMetadata report = new ReportsMetadata();
        report.setId("r1");
        report.setOwnerTenantId("org-1");
        report.setProductName("Matrimony");
        return report;
    }

    @Test
    void aSavedRecordIsPublishedAsAnIndexMessageOnTheConfiguredStream() throws Exception {
        properties.setStreamName("my:stream");

        indexer.index(report());

        ArgumentCaptor<MapRecord> record = ArgumentCaptor.forClass(MapRecord.class);
        verify(streams).add(record.capture(), any(XAddOptions.class));
        MapRecord<String, String, String> message = (MapRecord<String, String, String>) record.getValue();
        assertThat(message.getStream()).isEqualTo("my:stream");
        Map<String, String> fields = message.getValue();
        assertThat(fields).containsEntry("operation", "INDEX").containsEntry("model", "REPORT").containsEntry("modelKey", "r1");
        Map<String, Object> payload = new ObjectMapper().readValue(fields.get("payload"), Map.class);
        assertThat(payload).containsEntry("ownerKey", "org-1").containsEntry("text1", "Matrimony");
    }

    @Test
    void aDeletedRecordIsPublishedAsADeleteMessage() {
        indexer.remove("REPORT", "r1");

        ArgumentCaptor<MapRecord> record = ArgumentCaptor.forClass(MapRecord.class);
        verify(streams).add(record.capture(), any(XAddOptions.class));
        Map<String, String> fields = ((MapRecord<String, String, String>) record.getValue()).getValue();
        assertThat(fields).containsEntry("operation", "DELETE").containsEntry("model", "REPORT").containsEntry("modelKey", "r1");
    }

    @Test
    void nothingIsPublishedWhenIndexingIsSwitchedOff() {
        properties.setIndexingEnabled(false);

        indexer.index(report());
        indexer.remove("REPORT", "r1");

        verifyNoInteractions(streams);
    }

    @Test
    void aRecordThatIsNotIndexedOrHasNoIdSendsNothing() {
        indexer.index("not a report record");
        indexer.index(new ReportsMetadata());
        indexer.index(null);

        verify(streams, never()).add(any(MapRecord.class), any(XAddOptions.class));
    }

    @Test
    void aRedisFailureNeverReachesTheCaller() {
        doThrow(new IllegalStateException("redis down")).when(streams).add(any(MapRecord.class), any(XAddOptions.class));

        assertThatCode(() -> indexer.index(report())).doesNotThrowAnyException();
        assertThatCode(() -> indexer.remove("REPORT", "r1")).doesNotThrowAnyException();
    }

    @Test
    void everyAddCapsTheStreamApproximatelyAtTheConfiguredLength() {
        properties.setStreamMaxLength(500);

        indexer.index(report());
        indexer.remove("REPORT", "r1");

        ArgumentCaptor<XAddOptions> options = ArgumentCaptor.forClass(XAddOptions.class);
        verify(streams, org.mockito.Mockito.times(2)).add(any(MapRecord.class), options.capture());
        assertThat(options.getAllValues()).allSatisfy(o -> {
            assertThat(o.getMaxlen()).isEqualTo(500L);
            assertThat(o.isApproximateTrimming()).isTrue();
        });
    }

    @Test
    void theDefaultCapIsAHundredThousand() {
        assertThat(new ReportsSearchProperties().getStreamMaxLength()).isEqualTo(100_000L);
    }
}
