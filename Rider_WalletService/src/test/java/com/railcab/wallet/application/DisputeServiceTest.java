package com.railcab.wallet.application;

import java.math.BigDecimal;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.DisputeView;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Dispute;
import com.railcab.wallet.domain.model.DisputeOutcome;
import com.railcab.wallet.domain.model.DisputeStatus;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.DisputeRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Disputes: idempotent raising, four-eyes on money-moving outcomes, tenant scoping, claim-then-post. */
class DisputeServiceTest {

    private static final String TENANT = "org-a";
    private final Instant now = Instant.parse("2026-10-01T08:00:00Z");
    private final DisputeRepository disputes = mock(DisputeRepository.class);
    private final JournalRepository journals = mock(JournalRepository.class);
    private final AdminLedgerUseCase ledger = mock(AdminLedgerUseCase.class);
    private DisputeService service;

    @BeforeEach
    void setUp() {
        service = new DisputeService(disputes, journals, ledger, new IdempotencyService(), new MutableClock(now),
                mock(PlatformTransactionManager.class));
    }

    private static CallerIdentity admin(String id) {
        return new CallerIdentity(id, "ADMIN", List.of("ADMIN"), null, TENANT, false);
    }

    private Dispute dispute(UUID id, UUID journal, String subject, String raisedBy, DisputeStatus status) {
        return new Dispute(id, TENANT, journal, subject, Money.of("10"), "why", status, null, null, raisedBy, now, "k",
                null, null, null);
    }

    private Journal journal(UUID id, String tenant) {
        return new Journal(id, tenant, null, "s", "k", "h", "APP", "i", "ADMIN", "cust-9", null, null, null, null, null,
                "c", "d", null, Money.of("5"), now);
    }

    private static JournalView journalView(UUID id) {
        return new JournalView(id.toString(), null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, false);
    }

    // ---- list / raise ----

    @Test
    void listFiltersAndMapsViews() {
        UUID id = UUID.randomUUID();
        when(disputes.list(eq(TENANT), eq(DisputeStatus.OPEN), anyInt()))
                .thenReturn(List.of(dispute(id, UUID.randomUUID(), "s", "a1", DisputeStatus.OPEN)));
        when(disputes.list(eq(TENANT), eq(null), anyInt())).thenReturn(List.of());
        assertThat(service.list(admin("a1"), "open")).extracting(DisputeView::id).containsExactly(id.toString());
        assertThat(service.list(admin("a1"), "")).isEmpty();
        assertThatThrownBy(() -> service.list(admin("a1"), "x")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void raiseWithTheSameKeyReturnsTheExistingDispute() {
        Dispute existing = dispute(UUID.randomUUID(), null, "s", "a1", DisputeStatus.OPEN);
        when(disputes.findByKey(TENANT, "a1", "key-1")).thenReturn(Optional.of(existing));
        DisputeView view = service.raise(admin("a1"), "key-1", null, null, null, null);
        assertThat(view.id()).isEqualTo(existing.id().toString());
        verify(disputes, never()).insert(any());
    }

    @Test
    void raiseRequiresKeySubjectOrJournalAndReason() {
        when(disputes.findByKey(any(), any(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.raise(admin("a1"), null, null, "s", null, "r"))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
        assertThatThrownBy(() -> service.raise(admin("a1"), "k", " ", " ", null, "r"))
                .hasMessageContaining("Name the posting");
        assertThatThrownBy(() -> service.raise(admin("a1"), "k", null, "s", null, " "))
                .hasMessageContaining("reason");
        assertThatThrownBy(() -> service.raise(admin("a1"), "k", null, "s", null, "x".repeat(501)))
                .hasMessageContaining("too long");
        assertThatThrownBy(() -> service.raise(admin("a1"), "k", null, "s", new BigDecimal("-1"), "r"))
                .isInstanceOf(WalletDomainException.class);
        verify(disputes, never()).insert(any());
    }

    @Test
    void raiseAboutAPostingOfAnotherOrganizationIsNotFound() {
        UUID j = UUID.randomUUID();
        when(disputes.findByKey(any(), any(), any())).thenReturn(Optional.empty());
        when(journals.findById(j)).thenReturn(Optional.of(journal(j, "org-b")));
        assertThatThrownBy(() -> service.raise(admin("a1"), "k", j.toString(), null, null, "r"))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> service.raise(admin("a1"), "k", "not-uuid", null, null, "r"))
                .isInstanceOf(WalletDomainException.class);
        verify(disputes, never()).insert(any());
    }

    @Test
    void raiseTakesTheSubjectFromThePostingWhenNotNamed() {
        UUID j = UUID.randomUUID();
        when(disputes.findByKey(any(), any(), any())).thenReturn(Optional.empty());
        when(journals.findById(j)).thenReturn(Optional.of(journal(j, TENANT)));
        DisputeView view = service.raise(admin("a1"), " k ", j.toString(), null, new BigDecimal("7.50"), " reason ");
        ArgumentCaptor<Dispute> saved = ArgumentCaptor.forClass(Dispute.class);
        verify(disputes).insert(saved.capture());
        assertThat(saved.getValue().subjectUserId()).isEqualTo("cust-9");
        assertThat(saved.getValue().reason()).isEqualTo("reason");
        assertThat(saved.getValue().requestKey()).isEqualTo("k");
        assertThat(saved.getValue().raisedBy()).isEqualTo("a1");
        assertThat(saved.getValue().amount()).isEqualTo(Money.of("7.50"));
        assertThat(view.status()).isEqualTo("OPEN");
    }

    // ---- resolve ----

    @Test
    void resolveValidatesInputAndTenantAndState() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> service.resolve(admin("a2"), "bad", "REJECTED", "n", null, null))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "nope", "n", null, null))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "REJECTED", " ", null, null))
                .hasMessageContaining("note");
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "REJECTED", "x".repeat(501), null, null))
                .hasMessageContaining("too long");
        when(disputes.findById(TENANT, id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "REJECTED", "n", null, null))
                .hasMessageContaining("Dispute not found");
        when(disputes.findById(TENANT, id))
                .thenReturn(Optional.of(dispute(id, null, "s", "a1", DisputeStatus.RESOLVED)));
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "REJECTED", "n", null, null))
                .hasMessageContaining("already resolved");
    }

    @Test
    void theRaiserCannotMoveMoneyForTheirOwnDisputeButMayReject() {
        UUID id = UUID.randomUUID();
        when(disputes.findById(TENANT, id))
                .thenReturn(Optional.of(dispute(id, UUID.randomUUID(), "s", "a1", DisputeStatus.OPEN)));
        assertThatThrownBy(() -> service.resolve(admin("a1"), id.toString(), "REVERSED", "n", null, null))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.FOUR_EYES_REQUIRED));
        assertThatThrownBy(() -> service.resolve(admin("a1"), id.toString(), "WRITTEN_OFF", "n", "APP", new BigDecimal("1")))
                .isInstanceOf(WalletDomainException.class);
        verify(disputes, never()).resolve(any(), any(), any(), any(), any(), any());

        when(disputes.resolve(eq(TENANT), eq(id), eq(DisputeOutcome.REJECTED), eq("n"), eq("a1"), any())).thenReturn(true);
        assertThat(service.resolve(admin("a1"), id.toString(), "rejected", "n", null, null)).isNotNull();
        verify(ledger, never()).reverse(any(), any(), any(), any());
    }

    @Test
    void resolveRefusesWhenAnotherAdministratorClaimedItFirst() {
        UUID id = UUID.randomUUID();
        when(disputes.findById(TENANT, id))
                .thenReturn(Optional.of(dispute(id, null, "s", "a1", DisputeStatus.OPEN)));
        when(disputes.resolve(any(), any(), any(), any(), any(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "REJECTED", "n", null, null))
                .hasMessageContaining("already resolved");
    }

    @Test
    void reversalPostsOnceWithAKeyDerivedFromTheDisputeAndAttachesTheJournal() {
        UUID id = UUID.randomUUID();
        UUID posting = UUID.randomUUID();
        UUID reversal = UUID.randomUUID();
        when(disputes.findById(TENANT, id))
                .thenReturn(Optional.of(dispute(id, posting, "s", "a1", DisputeStatus.OPEN)));
        when(disputes.resolve(any(), any(), any(), any(), any(), any())).thenReturn(true);
        when(ledger.reverse(any(), anyString(), anyString(), any())).thenReturn(journalView(reversal));

        service.resolve(admin("a2"), id.toString(), "REVERSED", "wrong amount", null, null);

        ArgumentCaptor<WalletCommands.Reversal> cmd = ArgumentCaptor.forClass(WalletCommands.Reversal.class);
        verify(ledger).reverse(any(), eq("dispute-" + id), eq(id.toString()), cmd.capture());
        assertThat(cmd.getValue().journalId()).isEqualTo(posting.toString());
        assertThat(cmd.getValue().reason()).contains("wrong amount").contains(id.toString());
        verify(disputes).attachJournal(id, reversal);
    }

    @Test
    void reversingADisputeWithoutAPostingFailsInsideTheTransaction() {
        UUID id = UUID.randomUUID();
        when(disputes.findById(TENANT, id)).thenReturn(Optional.of(dispute(id, null, "s", "a1", DisputeStatus.OPEN)));
        when(disputes.resolve(any(), any(), any(), any(), any(), any())).thenReturn(true);
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "REVERSED", "n", null, null))
                .hasMessageContaining("about a posting");
        verify(ledger, never()).reverse(any(), any(), any(), any());
    }

    @Test
    void writeOffNeedsAPersonAndPostsForThatPerson() {
        UUID id = UUID.randomUUID();
        UUID written = UUID.randomUUID();
        when(disputes.resolve(any(), any(), any(), any(), any(), any())).thenReturn(true);
        when(disputes.findById(TENANT, id)).thenReturn(Optional.of(dispute(id, null, null, "a1", DisputeStatus.OPEN)));
        assertThatThrownBy(() -> service.resolve(admin("a2"), id.toString(), "WRITTEN_OFF", "n", "APP", new BigDecimal("5")))
                .hasMessageContaining("Name the person");

        when(disputes.findById(TENANT, id)).thenReturn(Optional.of(dispute(id, null, "col-1", "a1", DisputeStatus.OPEN)));
        when(ledger.writeOff(any(), anyString(), anyString(), any())).thenReturn(journalView(written));
        service.resolve(admin("a2"), id.toString(), "WRITTEN_OFF", "short cash", "APP", new BigDecimal("5"));
        ArgumentCaptor<WalletCommands.WriteOff> cmd = ArgumentCaptor.forClass(WalletCommands.WriteOff.class);
        verify(ledger).writeOff(any(), eq("dispute-" + id), eq(id.toString()), cmd.capture());
        assertThat(cmd.getValue().collectorUserId()).isEqualTo("col-1");
        assertThat(cmd.getValue().amount()).isEqualByComparingTo("5");
        verify(disputes).attachJournal(id, written);
    }
}
