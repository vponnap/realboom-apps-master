package com.rider.admin.audit.outbox;

import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentAuditOutboxRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-06-15T10:00:00Z");

    private DocumentStore store;
    private DocumentAuditOutboxRepository repo;

    @BeforeEach
    void setUp() {
        store = mock(DocumentStore.class);
        repo = new DocumentAuditOutboxRepository(store);
    }

    @Test
    void savesCountsAndFindsDueOldestFirst() {
        AuditOutboxEntry e = new AuditOutboxEntry();
        when(store.count(eq(AuditOutboxEntry.class), any())).thenReturn(7L);
        when(store.find(eq(AuditOutboxEntry.class), any(), any(Sort.class), anyInt(), anyLong())).thenReturn(List.of(e));

        repo.save(e);

        assertThat(repo.count()).isEqualTo(7);
        assertThat(repo.findDue(NOW, 50)).containsExactly(e);
        verify(store).save(e);
        ArgumentCaptor<DocQuery> q = ArgumentCaptor.forClass(DocQuery.class);
        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(store).find(eq(AuditOutboxEntry.class), q.capture(), sort.capture(), eq(50), eq(0L));
        assertThat(q.getValue().clauses()).singleElement()
                .satisfies(c -> assertThat(c.field()).isEqualTo("nextAttemptAt"));
        assertThat(sort.getValue().getOrderFor("createdAt")).isNotNull();
    }

    @Test
    void deletesByIdsAndByRetentionCutoff() {
        when(store.delete(eq(AuditOutboxEntry.class), any())).thenReturn(3L);

        repo.deleteByIds(List.of());
        verify(store, never()).delete(any(), any());

        repo.deleteByIds(List.of("a", "b"));
        assertThat(repo.deleteCreatedBefore(NOW)).isEqualTo(3);
    }

    @Test
    void firstAcquireCreatesTheLeaseRowThenFlipsItConditionally() {
        when(store.findById(AuditOutboxLease.class, AuditOutboxConstants.LEASE_ID)).thenReturn(Optional.empty());
        when(store.update(eq(AuditOutboxLease.class), any(), any())).thenReturn(1L);

        assertThat(repo.tryAcquireLease("me", NOW, NOW.plusSeconds(60))).isTrue();

        verify(store).save(any(AuditOutboxLease.class));
        verify(store).update(eq(AuditOutboxLease.class), any(),
                eq(Map.of("owner", "me", "leaseUntil", NOW.plusSeconds(60))));
    }

    @Test
    void aHeldLeaseIsNotAcquiredAndNotRecreated() {
        when(store.findById(AuditOutboxLease.class, AuditOutboxConstants.LEASE_ID))
                .thenReturn(Optional.of(new AuditOutboxLease()));
        when(store.update(eq(AuditOutboxLease.class), any(), any())).thenReturn(0L);

        assertThat(repo.tryAcquireLease("me", NOW, NOW.plusSeconds(60))).isFalse();

        verify(store, never()).save(any());
    }

    @Test
    void releaseOnlyTouchesTheOwnersLease() {
        repo.releaseLease("me");

        verify(store).update(eq(AuditOutboxLease.class), any(), eq(Map.of("leaseUntil", Instant.EPOCH)));
    }
}
