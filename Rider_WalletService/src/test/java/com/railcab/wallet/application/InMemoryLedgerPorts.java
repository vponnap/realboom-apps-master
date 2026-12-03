package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Hold;
import com.railcab.wallet.domain.model.HoldStatus;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.model.LotAllocation;
import com.railcab.wallet.domain.model.AllocationStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OutboxEvent;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import com.railcab.wallet.domain.port.FloatTermsRepository;
import com.railcab.wallet.domain.port.HoldRepository;
import com.railcab.wallet.domain.model.FloatTerms;
import com.railcab.wallet.domain.model.PartnerFloat;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.LotRepository;
import com.railcab.wallet.domain.port.OutboxRepository;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Single-threaded in-memory implementation of every persistence port the posting service uses, so the posting rules
 * can be exercised without a database. Mirrors the adapters' semantics (unique idempotency key, FIFO lot order,
 * one ACTIVE link per customer).
 */
final class InMemoryLedgerPorts {

    final Map<AccountKey, UUID> accountIds = new HashMap<>();
    final Map<UUID, Account> accountsById = new LinkedHashMap<>();
    final Map<UUID, Journal> journalsById = new LinkedHashMap<>();
    final Map<UUID, List<LedgerEntry>> entriesByJournal = new LinkedHashMap<>();
    final Map<UUID, CreditLot> lotsById = new LinkedHashMap<>();
    final Map<UUID, LotAllocation> allocationsById = new LinkedHashMap<>();
    final Map<UUID, com.railcab.wallet.domain.model.SettlementStatus> settlementByJournal = new HashMap<>();
    final Map<UUID, Hold> holdsById = new LinkedHashMap<>();
    final Map<UUID, AgentLink> linksById = new LinkedHashMap<>();
    final List<OutboxEvent> outboxEvents = new ArrayList<>();
    /** Every lockAll call, in call order, with the ids in the order they were locked. */
    final List<List<UUID>> lockCalls = new ArrayList<>();
    /** Every open-lot page read, as its page number. */
    final List<Integer> lotPagesRead = new ArrayList<>();

    final Map<UUID, FloatTerms> floatTermsByAccount = new LinkedHashMap<>();

    /** Terms of partner floats, with the same organization filter as the JDBC adapter. */
    final FloatTermsRepository floatTerms = new FloatTermsRepository() {
        @Override
        public Optional<FloatTerms> find(String tenantId, UUID accountId) {
            return Optional.ofNullable(floatTermsByAccount.get(accountId)).filter(t -> t.tenantId().equals(tenantId));
        }

        @Override
        public void saveAlertThreshold(String tenantId, UUID accountId, Money threshold, Instant now) {
            FloatTerms old = floatTermsByAccount.get(accountId);
            floatTermsByAccount.put(accountId, new FloatTerms(accountId, tenantId, threshold,
                    old == null ? null : old.creditLimitSetBy(), old == null ? null : old.creditLimitSetAt(),
                    old == null ? null : old.creditLimitReason()));
        }

        @Override
        public void recordCreditLimit(String tenantId, UUID accountId, String setBy, String reason, Instant now) {
            FloatTerms old = floatTermsByAccount.get(accountId);
            floatTermsByAccount.put(accountId, new FloatTerms(accountId, tenantId, old == null ? null : old.alertThreshold(),
                    setBy, now, reason));
        }

        @Override
        public List<PartnerFloat> belowAlert(String tenantId, int offset, int limit) {
            return accountsById.values().stream()
                    .filter(a -> a.tenantId().equals(tenantId) && a.accountType() == AccountType.AGENT_FLOAT
                            && a.status() == AccountStatus.ACTIVE)
                    .map(a -> new PartnerFloat(a, floatTermsByAccount.get(a.id())))
                    .filter(PartnerFloat::belowAlert)
                    .sorted(Comparator.comparing(f -> f.account().balance()))
                    .skip(offset).limit(limit).toList();
        }

        @Override
        public long countBelowAlert(String tenantId) {
            return belowAlert(tenantId, 0, Integer.MAX_VALUE).size();
        }
    };

    final AccountRepository accounts = new AccountRepository() {
        @Override
        public UUID ensure(AccountKey key, Instant now) {
            return accountIds.computeIfAbsent(key, k -> {
                UUID id = UUID.randomUUID();
                accountsById.put(id, new Account(id, k.accountType().accountNoPrefix() + "-" + id, k.ownerType(),
                        k.ownerId(), k.accountType(), k.appCode(), k.tenantId(), k.accountType().normalSide(),
                        Money.ZERO, Money.ZERO, AccountStatus.ACTIVE, 0, now, now));
                return id;
            });
        }

        @Override
        public Account lock(UUID id) {
            return Optional.ofNullable(accountsById.get(id)).orElseThrow();
        }

        @Override
        public List<Account> lockAll(List<UUID> idsInLockOrder) {
            lockCalls.add(List.copyOf(idsInLockOrder));
            return idsInLockOrder.stream().map(this::lock).toList();
        }

        @Override
        public Set<UUID> systemAccountIds(Collection<UUID> ids) {
            return ids.stream().filter(id -> accountsById.containsKey(id) && accountsById.get(id).isSystem())
                    .collect(Collectors.toSet());
        }

        @Override
        public void update(Account account) {
            accountsById.put(account.id(), account);
        }

        @Override
        public Optional<Account> find(AccountKey key) {
            return Optional.ofNullable(accountIds.get(key)).map(accountsById::get);
        }

        @Override
        public Optional<Account> findById(UUID id) {
            return Optional.ofNullable(accountsById.get(id));
        }
    };

    final JournalRepository journals = new JournalRepository() {
        @Override
        public Optional<Journal> findByKey(String tenantId, String scope, String idempotencyKey) {
            return journalsById.values().stream().filter(j -> j.tenantId().equals(tenantId)
                    && j.idempotencyScope().equals(scope) && j.idempotencyKey().equals(idempotencyKey)).findFirst();
        }

        @Override
        public Optional<Journal> findById(UUID id) {
            return Optional.ofNullable(journalsById.get(id));
        }

        @Override
        public void insert(Journal journal, List<LedgerEntry> entries) {
            if (findByKey(journal.tenantId(), journal.idempotencyScope(), journal.idempotencyKey()).isPresent()) {
                throw new DuplicateKeyException("uk_journal_idempotency");
            }
            journalsById.put(journal.id(), journal);
            entriesByJournal.put(journal.id(), List.copyOf(entries));
        }

        @Override
        public List<LedgerEntry> entries(UUID journalId) {
            return entriesByJournal.getOrDefault(journalId, List.of());
        }

        @Override
        public void markReversed(UUID journalId) {
            Journal j = journalsById.get(journalId);
            journalsById.put(journalId, new Journal(j.id(), j.tenantId(), j.type(), j.idempotencyScope(),
                    j.idempotencyKey(), j.requestHash(), j.appCode(), j.initiatedByUserId(), j.initiatedByRole(),
                    j.subjectUserId(), j.referenceType(), j.referenceId(), JournalStatus.REVERSED,
                    j.reversalOfJournalId(), j.relatedJournalId(), j.correlationId(), j.description(), j.metadata(),
                    j.totalAmount(), j.postedAt()));
        }

        @Override
        public Money sumPostedTotals(String tenantId, JournalType type, String initiatedByUserId, Instant since) {
            return journalsById.values().stream().filter(j -> j.tenantId().equals(tenantId) && j.type() == type
                            && j.status() == JournalStatus.POSTED && j.initiatedByUserId().equals(initiatedByUserId)
                            && !j.postedAt().isBefore(since))
                    .map(Journal::totalAmount).reduce(Money.ZERO, Money::plus);
        }

        @Override
        public Money sumRefunds(UUID originalJournalId) {
            return journalsById.values().stream().filter(j -> j.type() == JournalType.REFUND
                            && j.status() == JournalStatus.POSTED && originalJournalId.equals(j.relatedJournalId()))
                    .map(Journal::totalAmount).reduce(Money.ZERO, Money::plus);
        }

        @Override
        public boolean existsPosted(String tenantId, JournalType type, String subjectUserId, String appCode) {
            return journalsById.values().stream().anyMatch(j -> j.tenantId().equals(tenantId) && j.type() == type
                    && j.status() == JournalStatus.POSTED && subjectUserId.equals(j.subjectUserId())
                    && appCode.equals(j.appCode()));
        }

        @Override
        public Money offlineSalesHeldBy(String tenantId, String appCode, String collectorUserId) {
            Money held = Money.ZERO;
            for (Journal j : journalsById.values()) {
                if (!j.tenantId().equals(tenantId) || j.status() != JournalStatus.POSTED
                        || (j.type() != JournalType.SALE && j.type() != JournalType.SALE_REFUND
                        && j.type() != JournalType.OFFLINE_SALE_HANDOVER)
                        || j.metadata() == null || !collectorUserId.equals(j.metadata().get("collectorUserId"))) {
                    continue;
                }
                for (LedgerEntry e : entriesByJournal.getOrDefault(j.id(), List.of())) {
                    Account account = accountsById.get(e.accountId());
                    if (account != null && account.accountType() == com.railcab.wallet.domain.model.AccountType.SYS_OFFLINE_SALES
                            && appCode.equals(account.appCode())) {
                        held = e.direction() == Direction.DEBIT ? held.plus(e.amount()) : held.minus(e.amount());
                    }
                }
            }
            return held;
        }

        @Override
        public Optional<Journal> findPostedByRelated(UUID relatedJournalId, JournalType type) {
            return journalsById.values().stream().filter(j -> j.type() == type && j.status() == JournalStatus.POSTED
                    && relatedJournalId.equals(j.relatedJournalId())).findFirst();
        }

        @Override
        public Optional<Journal> findPostedByReference(String tenantId, JournalType type, String referenceId) {
            return journalsById.values().stream().filter(j -> j.tenantId().equals(tenantId) && j.type() == type
                    && j.status() == JournalStatus.POSTED && referenceId.equals(j.referenceId())).findFirst();
        }

        @Override
        public List<Journal> findAllByRelated(UUID relatedJournalId, JournalType type) {
            return journalsById.values().stream().filter(j -> j.type() == type && relatedJournalId.equals(j.relatedJournalId()))
                    .sorted(Comparator.comparing(Journal::postedAt)).toList();
        }

        @Override
        public Optional<Journal> findReversalOf(UUID journalId) {
            return journalsById.values().stream().filter(j -> journalId.equals(j.reversalOfJournalId())).findFirst();
        }

        @Override
        public Optional<Journal> findLatestByReference(String tenantId, JournalType type, String referenceId) {
            return journalsById.values().stream().filter(j -> j.tenantId().equals(tenantId) && j.type() == type
                    && referenceId.equals(j.referenceId())).reduce((a, b) -> b);
        }

        @Override
        public Optional<com.railcab.wallet.domain.model.SettlementStatus> settlementStatus(UUID journalId) {
            return Optional.ofNullable(settlementByJournal.get(journalId));
        }

        @Override
        public void setSettlement(UUID journalId, com.railcab.wallet.domain.model.SettlementStatus status, Instant settledAt) {
            settlementByJournal.put(journalId, status);
        }

        @Override
        public boolean moveSettlement(UUID journalId, com.railcab.wallet.domain.model.SettlementStatus from,
                                      com.railcab.wallet.domain.model.SettlementStatus to, Instant at) {
            if (settlementByJournal.get(journalId) != from) {
                return false;
            }
            settlementByJournal.put(journalId, to);
            return true;
        }

        @Override
        public List<com.railcab.wallet.domain.model.PendingSalesSummary> pendingSalesBefore(Instant cutoff, int limit) {
            return List.of();
        }

        @Override
        public List<com.railcab.wallet.domain.model.PendingCashSale> pendingCashSales(int limit) {
            return journalsById.values().stream()
                    .filter(j -> j.type() == JournalType.SALE && j.status() == JournalStatus.POSTED
                            && settlementByJournal.get(j.id()) == com.railcab.wallet.domain.model.SettlementStatus.PENDING
                            && j.metadata() != null && "CASH".equals(String.valueOf(j.metadata().get("source"))))
                    .sorted(Comparator.comparing(Journal::postedAt))
                    .limit(limit)
                    .map(j -> new com.railcab.wallet.domain.model.PendingCashSale(j.tenantId(), j.id(), j.referenceId(),
                            j.subjectUserId(), entriesByJournal.getOrDefault(j.id(), List.of()).stream()
                            .filter(e -> e.direction() == com.railcab.wallet.domain.model.Direction.DEBIT
                                    && accountsById.get(e.accountId()).accountType() == AccountType.DRIVER_DUES)
                            .map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus), j.postedAt()))
                    .toList();
        }
    };

    final LotRepository lots = new LotRepository() {
        @Override
        public void insertLot(CreditLot lot) {
            lotsById.put(lot.id(), lot);
        }

        @Override
        public void updateLot(CreditLot lot) {
            lotsById.put(lot.id(), lot);
        }

        @Override
        public List<CreditLot> openLotsOldestFirst(UUID customerAccountId, int page, int size) {
            lotPagesRead.add(page);
            // LinkedHashMap keeps insertion order, the stand-in for the seq tie-breaker
            return lotsById.values().stream().filter(l -> l.customerAccountId().equals(customerAccountId)
                            && l.remainingAmount().isPositive())
                    .sorted(Comparator.comparing(CreditLot::createdAt))
                    .skip((long) page * size).limit(size).toList();
        }

        @Override
        public List<CreditLot> lotsBySourceJournal(UUID journalId) {
            return lotsById.values().stream().filter(l -> l.sourceJournalId().equals(journalId)).toList();
        }

        @Override
        public Map<UUID, CreditLot> lotsByIds(Collection<UUID> ids) {
            Map<UUID, CreditLot> out = new HashMap<>();
            ids.forEach(id -> Optional.ofNullable(lotsById.get(id)).ifPresent(l -> out.put(id, l)));
            return out;
        }

        @Override
        public void insertAllocation(LotAllocation allocation) {
            allocationsById.put(allocation.id(), allocation);
        }

        @Override
        public void updateAllocation(LotAllocation allocation) {
            allocationsById.put(allocation.id(), allocation);
        }

        @Override
        public List<LotAllocation> allocationsByJournal(UUID journalId) {
            return allocationsById.values().stream().filter(a -> a.journalId().equals(journalId)).toList();
        }

        @Override
        public List<LotAllocation> heldAllocations(UUID holdId) {
            return allocationsById.values().stream().filter(a -> holdId.equals(a.holdId())
                    && a.status() == AllocationStatus.HELD).toList();
        }
    };

    final HoldRepository holds = new HoldRepository() {
        @Override
        public void insert(Hold hold) {
            holdsById.put(hold.id(), hold);
        }

        @Override
        public void update(Hold hold) {
            holdsById.put(hold.id(), hold);
        }

        @Override
        public Optional<Hold> findById(UUID id) {
            return Optional.ofNullable(holdsById.get(id));
        }

        @Override
        public Optional<Hold> findByJournal(UUID journalId) {
            return holdsById.values().stream().filter(h -> h.holdJournalId().equals(journalId)
                    || journalId.equals(h.closeJournalId())).findFirst();
        }

        @Override
        public List<UUID> findExpiredOpen(Instant now, int limit) {
            return holdsById.values().stream().filter(h -> h.status() == HoldStatus.OPEN && !h.expiresAt().isAfter(now))
                    .limit(limit).map(Hold::id).toList();
        }
    };

    final AgentLinkRepository links = new AgentLinkRepository() {
        @Override
        public Optional<AgentLink> findActive(String tenantId, String customerUserId) {
            return linksById.values().stream().filter(l -> l.tenantId().equals(tenantId)
                    && l.customerUserId().equals(customerUserId) && l.status() == LinkStatus.ACTIVE).findFirst();
        }

        @Override
        public boolean insertIfNoActive(AgentLink link) {
            if (findActive(link.tenantId(), link.customerUserId()).isPresent()) {
                return false;
            }
            linksById.put(link.id(), link);
            return true;
        }

        @Override
        public Optional<AgentLink> findById(UUID id) {
            return Optional.ofNullable(linksById.get(id));
        }

        @Override
        public void update(AgentLink link) {
            linksById.put(link.id(), link);
        }
    };

    final OutboxRepository outbox = new OutboxRepository() {
        @Override
        public void append(OutboxEvent event) {
            outboxEvents.add(event);
        }

        @Override
        public List<Pending> fetchPending(int limit) {
            return outboxEvents.stream().limit(limit).map(e -> new Pending(e, 0)).toList();
        }

        @Override
        public void markSent(UUID id, Instant sentAt) {
            outboxEvents.removeIf(e -> e.id().equals(id));
        }

        @Override
        public void markFailed(UUID id, int attempts, String error, boolean giveUp) {
        }
    };

    Account account(AccountKey key) {
        return accounts.find(key).orElseThrow();
    }
}
