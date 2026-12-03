package com.railcab.searchsync.application.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.error.InvalidRecordException;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.Ownership;
import com.railcab.searchsync.domain.job.Transform;
import com.railcab.searchsync.domain.job.WriteMode;
import com.railcab.searchsync.domain.source.SourceRecord;
import com.railcab.searchsync.support.TestJobs;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The tenant value is carried into ownerKey exactly as the owning services do; bad rows are rejected, not written. */
class DocumentFactoryTest {

    private final DocumentFactory factory = new DocumentFactory(new FieldMapper(new TransformEngine(Map.of())), TestJobs.CLOCK);

    private static SourceRecord row(Object key, String name, String tenant) {
        Map<String, Object> values = new HashMap<>();
        values.put("id", key);
        values.put("name", name);
        values.put("email", "A@B.COM");
        values.put("tenant", tenant);
        return new SourceRecord(key, null, values);
    }

    @Test
    void theTenantValueBecomesTheOwnerKey() {
        SearchDocument doc = factory.build(TestJobs.users(), row("u1", "Asha", "org-7"));
        assertThat(doc.ownerKey()).isEqualTo("org-7");
        assertThat(doc.id()).isEqualTo("user:u1");
        assertThat(doc.slots()).containsEntry("text1", "Asha").containsEntry("text2", "a@b.com");
    }

    @Test
    void aMissingTenantLeavesNoOwnerKeyLikeTheServiceDoes() {
        SearchDocument legacy = factory.build(TestJobs.users(), row("u1", "Asha", null));
        assertThat(legacy.ownerKey()).isEqualTo("default");
        assertThat(legacy.tenantId()).isEqualTo("default");
    }

    @Test
    void aSystemJobNeverWritesAnOwnerKeyEvenIfTheRowHasATenantField() {
        JobSpec system = new JobSpec("t", "TENANT", Ownership.SYSTEM, WriteMode.INDEX,
                new com.railcab.searchsync.domain.job.SourceSpec("memory", "mem", "t", null, null, null, "id", null, null, null, null, null),
                List.of(FieldMapping.copy("text1", "name")), TestJobs.users().target(), null);
        assertThat(factory.build(system, row("t1", "Acme", "org-7")).ownerKey()).isNull();
    }

    @Test
    void aRowWithoutAKeyOrWithATooLongIdIsRejectedWithItsStage() {
        assertThatThrownBy(() -> factory.build(TestJobs.users(), row(null, "x", "o")))
                .isInstanceOf(InvalidRecordException.class).hasMessage("SOURCE_KEY_MISSING");
        String longKey = "k".repeat(600);
        assertThatThrownBy(() -> factory.build(TestJobs.users(), row(longKey, "x", "o")))
                .isInstanceOf(InvalidRecordException.class).hasMessage("ID_EXCEEDS_512_BYTES");
    }

    @Test
    void aValueThatDoesNotFitItsSlotRejectsTheRecord() {
        JobSpec job = new JobSpec("t", "TENANT", Ownership.SYSTEM, WriteMode.INDEX,
                new com.railcab.searchsync.domain.job.SourceSpec("memory", "mem", "t", null, null, null, "id", null, null, null, null, null),
                List.of(FieldMapping.of("number1", Transform.COPY, "name")), TestJobs.users().target(), null);
        assertThatThrownBy(() -> factory.build(job, row("t1", "not-a-number", null)))
                .isInstanceOf(InvalidRecordException.class).hasMessageContaining("INVALID_VALUE");
    }
}
