package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.legal.LegalEntityType;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfileConstants;
import com.railcab.franchise.domain.legal.LegalProfileDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.TaxIdDraft;
import com.railcab.franchise.domain.legal.LegalProfileStore;
import com.railcab.franchise.domain.legal.LegalProfileValidationException;
import com.railcab.franchise.support.RecordingAudit;

/** The legal profile use case: first save, update, optimistic locking, owner and administrator access, audit. */
class FranchiseLegalProfileServiceTest {

    private static final String TENANT = "org-a";
    private static final String OWNER = "owner-1";
    private static final String ADMIN = "admin-1";
    private static final String FRANCHISE = "f1";
    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");

    private final FranchiseStore franchises = mock(FranchiseStore.class);
    private final LegalProfileStore store = mock(LegalProfileStore.class);
    private final RecordingAudit audit = new RecordingAudit();
    private FranchiseLegalProfileService service;

    @BeforeEach
    void setUp() {
        TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
        service = new FranchiseLegalProfileService(franchises, store, audit, tx, Clock.fixed(NOW, ZoneOffset.UTC));
        when(franchises.findAnyStatus(TENANT, FRANCHISE)).thenReturn(Optional.of(
                new FranchiseView(FRANCHISE, "RBM-00001", "RBM-00001", OWNER, "SUSPENDED", 0, 0, List.of())));
    }

    private static LegalProfileDraft draft(Long version) {
        return new LegalProfileDraft("LLP", " Acme LLP ", null, null, "IN", true, List.of(new TaxIdDraft("pan", "abcde1234f")), List.of(), version);
    }

    private static LegalProfile saved(long version) {
        return new LegalProfile(LegalEntityType.LLP, "Acme LLP", null, null, "IN", true,
                List.of(new LegalProfile.TaxId(com.railcab.franchise.domain.legal.TaxIdType.PAN, "ABCDE1234F")), List.of(), version, NOW, ADMIN);
    }

    @Test
    void aFranchiseWithoutAProfileAnswersAnEmptyOne() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.empty());

        LegalProfile p = service.get(TENANT, FRANCHISE);

        assertThat(p).isEqualTo(LegalProfile.empty());
        assertThat(p.taxRegistered()).isFalse();
        assertThat(p.version()).isNull();
    }

    @Test
    void theFirstSaveInsertsTheNormalisedProfileAndAuditsACreation() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.empty(), Optional.of(saved(1)));
        when(store.insert(eq(TENANT), eq(FRANCHISE), any(), eq(ADMIN), eq(NOW))).thenReturn(true);

        LegalProfile p = service.update(TENANT, ADMIN, FRANCHISE, draft(null));

        assertThat(p.version()).isEqualTo(1L);
        verify(store).insert(eq(TENANT), eq(FRANCHISE), org.mockito.ArgumentMatchers.argThat(w ->
                "Acme LLP".equals(w.legalName()) && w.taxIds().get(0).value().equals("ABCDE1234F")), eq(ADMIN), eq(NOW));
        assertThat(audit.actions()).containsExactly(LegalProfileConstants.AUDIT_CREATED);
        assertThat(audit.last().subjectType()).isEqualTo(LegalProfileConstants.AUDIT_SUBJECT);
        assertThat(audit.last().subjectId()).isEqualTo(FRANCHISE);
        assertThat(audit.last().actorUserId()).isEqualTo(ADMIN);
        assertThat(audit.last().tenantId()).isEqualTo(TENANT);
        assertThat(audit.last().before()).isNull();
        assertThat(audit.last().after()).isEqualTo(saved(1));
    }

    @Test
    void anUpdateWithTheStoredVersionReplacesTheProfileAndAuditsBeforeAndAfter() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.of(saved(1)), Optional.of(saved(2)));
        when(store.update(eq(TENANT), eq(FRANCHISE), any(), eq(1L), eq(ADMIN), eq(NOW))).thenReturn(true);

        LegalProfile p = service.update(TENANT, ADMIN, FRANCHISE, draft(1L));

        assertThat(p.version()).isEqualTo(2L);
        assertThat(audit.actions()).containsExactly(LegalProfileConstants.AUDIT_UPDATED);
        assertThat(audit.last().before()).isEqualTo(saved(1));
        assertThat(audit.last().after()).isEqualTo(saved(2));
    }

    @Test
    void aStaleVersionIsA409AndNothingIsWrittenOrAudited() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.of(saved(3)));

        assertConflict(() -> service.update(TENANT, ADMIN, FRANCHISE, draft(2L)));
        // A first save (version null) when a profile already exists is stale too.
        assertConflict(() -> service.update(TENANT, ADMIN, FRANCHISE, draft(null)));
        verify(store, never()).update(any(), any(), any(), anyLong(), any(), any());
        verify(store, never()).insert(any(), any(), any(), any(), any());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void aVersionGivenWhenNothingIsSavedOrALostRaceIsA409() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.empty());
        assertConflict(() -> service.update(TENANT, ADMIN, FRANCHISE, draft(1L)));

        // Another save got in between the read and the write.
        when(store.insert(any(), any(), any(), any(), any())).thenReturn(false);
        assertConflict(() -> service.update(TENANT, ADMIN, FRANCHISE, draft(null)));
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.of(saved(1)));
        when(store.update(any(), any(), any(), anyLong(), any(), any())).thenReturn(false);
        assertConflict(() -> service.update(TENANT, ADMIN, FRANCHISE, draft(1L)));
        assertThat(audit.changes).isEmpty();
    }

    private static void assertConflict(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(FranchiseException.class, e -> {
            assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
            assertThat(e.getMessage()).isEqualTo(LegalProfileConstants.STALE_VERSION);
        });
    }

    @Test
    void anInvalidProfileIsRefusedBeforeAnythingIsRead() {
        assertThatThrownBy(() -> service.update(TENANT, ADMIN, FRANCHISE,
                new LegalProfileDraft("TRUST", null, null, null, null, null, null, null, null)))
                .isInstanceOf(LegalProfileValidationException.class);
        verify(store, never()).find(anyString(), anyString());
    }

    @Test
    void theOwnerMayReadAndUpdateTheirOwnFranchise() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.of(saved(1)), Optional.of(saved(1)), Optional.of(saved(2)));
        when(store.update(eq(TENANT), eq(FRANCHISE), any(), eq(1L), eq(OWNER), eq(NOW))).thenReturn(true);

        assertThat(service.getMine(TENANT, OWNER, FRANCHISE).version()).isEqualTo(1L);
        assertThat(service.updateMine(TENANT, OWNER, FRANCHISE, draft(1L)).version()).isEqualTo(2L);
        assertThat(audit.last().actorUserId()).isEqualTo(OWNER);
    }

    @Test
    void anOwnerIsAnswered404ForSomeoneElsesFranchiseAndNothingIsReadOrWritten() {
        assertNotFound(() -> service.getMine(TENANT, "someone-else", FRANCHISE));
        assertNotFound(() -> service.updateMine(TENANT, "someone-else", FRANCHISE, draft(null)));
        assertNotFound(() -> service.getMine(TENANT, null, FRANCHISE));
        // Even an invalid body is answered 404 first, so the franchise cannot be probed.
        assertNotFound(() -> service.updateMine(TENANT, "someone-else", FRANCHISE,
                new LegalProfileDraft("TRUST", null, null, null, null, null, null, null, null)));
        verify(store, never()).find(anyString(), anyString());
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void theAdministratorReachesAnyFranchiseOfTheOrganizationButNotAMissingOne() {
        when(store.find(TENANT, FRANCHISE)).thenReturn(Optional.of(saved(4)));
        assertThat(service.get(TENANT, FRANCHISE).version()).isEqualTo(4L);

        when(franchises.findAnyStatus(TENANT, "missing")).thenReturn(Optional.empty());
        assertNotFound(() -> service.get(TENANT, "missing"));
        assertNotFound(() -> service.update(TENANT, ADMIN, "missing", draft(null)));
        assertNotFound(() -> service.get(TENANT, " "));
        assertNotFound(() -> service.get(TENANT, null));
        // Another organization's franchise is not found from this one.
        assertNotFound(() -> service.get("org-b", FRANCHISE));
    }

    private static void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(FranchiseException.class,
                e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }
}
