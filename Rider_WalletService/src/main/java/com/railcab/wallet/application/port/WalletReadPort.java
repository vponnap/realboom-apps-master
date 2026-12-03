package com.railcab.wallet.application.port;

import com.railcab.wallet.application.view.AccountView;
import com.railcab.wallet.application.view.AgentCustomer;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.AllocationView;
import com.railcab.wallet.application.view.AppTotals;
import com.railcab.wallet.application.view.EntryView;
import com.railcab.wallet.application.view.JournalEntryLine;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.LotView;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.ReconciliationRunView;
import com.railcab.wallet.application.view.SettlementCell;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read model of the ledger (queries only). Lists are sorted {@code posted_at DESC, id DESC} (or the equivalent
 * creation time) and paginated by the caller's page and capped size.
 */
public interface WalletReadPort {

    /** What went in and out of one user's wallet through one kind of journal (entries summed). */
    record UserFlow(String userId, JournalType journalType, Direction direction, BigDecimal amount) {
    }

    /** The current wallet balance of every given user that has a wallet (users with no wallet are absent). */
    java.util.Map<String, BigDecimal> walletBalances(String tenantId, java.util.Collection<String> userIds);

    /**
     * The posted wallet movements of the given users that matter for a team view (grants, loads, purchases, transfers,
     * consumption, refunds), grouped by user, journal type and direction; null filters do not filter.
     */
    List<UserFlow> userFlows(String tenantId, java.util.Collection<String> userIds, String appCode, Instant from, Instant to);

    /** Filter of an account's entries; null fields do not filter. */
    record EntryFilter(UUID accountId, String appCode, Direction direction, JournalType journalType, Instant from,
                       Instant to) {
    }

    /** Filter of the journal explorer; null fields do not filter. */
    record JournalFilter(String tenantId, JournalType type, String appCode, String customerUserId, String agentUserId,
                         JournalStatus status, Instant from, Instant to) {
    }

    /** Filter of the account search; null fields do not filter. */
    record AccountFilter(String tenantId, OwnerType ownerType, String ownerId, AccountType type, AccountStatus status,
                         String appCode) {
    }

    /** Filter of the agent link list; null fields do not filter. */
    record LinkFilter(String tenantId, String customerUserId, String agentUserId, LinkStatus status) {
    }

    /** Sum of the entries on per-app system accounts, grouped for the reports. */
    record SystemTotal(String appCode, AccountType accountType, JournalType journalType, Direction direction,
                       BigDecimal amount) {
    }

    /** Liability totals of customers, agents and drivers ({@code driverDues} is what drivers owe: an asset, not a liability). */
    record PartyTotals(Money customerOutstanding, Money customerHeld, Money agentFloat, Money agentEarnings,
                       long customerCount, long agentCount, Money driverEarnings, Money driverDues) {

        /** Totals of a ledger with no driver earnings yet. */
        public PartyTotals(Money customerOutstanding, Money customerHeld, Money agentFloat, Money agentEarnings,
                           long customerCount, long agentCount) {
            this(customerOutstanding, customerHeld, agentFloat, agentEarnings, customerCount, agentCount, Money.ZERO, Money.ZERO);
        }
    }

    List<AppTotals> perApp(UUID accountId);

    PageResult<EntryView> entries(EntryFilter filter, int page, int size);

    List<JournalEntryLine> journalLines(UUID journalId);

    List<LotView> lotsCreatedBy(UUID journalId);

    List<AllocationView> allocationsOf(UUID journalId);

    PageResult<JournalView> journals(JournalFilter filter, int page, int size);

    PageResult<AccountView> accounts(AccountFilter filter, int page, int size);

    List<AccountView> accountsOfOwner(String tenantId, String ownerId);

    PageResult<AgentCustomer> agentCustomers(String tenantId, String agentUserId, int page, int size);

    PageResult<AgentLinkView> links(LinkFilter filter, int page, int size);

    List<SystemTotal> systemTotals(String tenantId, Instant from, Instant to);

    List<SettlementCell> settlement(String tenantId, Instant from, Instant to);

    PartyTotals partyTotals(String tenantId);

    PageResult<ReconciliationRunView> reconciliationRuns(int page, int size);

    Optional<ReconciliationRunView> lastReconciliation();

    /** One share of a booked sale, as the SALE journal recorded it. */
    record SaleShareRecord(String party, String userId, BigDecimal amount) {
    }

    /** A booked sale (SALE journal) of the organization: its request type, status (POSTED / REVERSED), gross and shares. */
    record SaleRecord(String eventId, String requestType, String status, BigDecimal gross, List<SaleShareRecord> shares) {
    }

    /** The SALE journals of the given event ids in the organization (any not booked are simply absent). */
    List<SaleRecord> sales(String tenantId, java.util.Collection<String> eventIds);

    /**
     * The organization's SALE journals posted in [from, to), oldest first (stable on id), one page: read by Rider_FranchiseService's
     * nightly reconciliation to find sales Wallet booked that its own split log does not have.
     */
    List<SaleRecord> salesPostedBetween(String tenantId, Instant from, Instant to, int limit, long offset);

    /**
     * Offline sales cash of one agent for one application: collected (their offline sales), handed over (their handovers) and when
     * it last moved. Held is the difference.
     */
    record OfflineHolding(String collectorUserId, String appCode, BigDecimal collected, BigDecimal handedOver, Instant lastMovedAt) {

        public BigDecimal held() {
            return collected.subtract(handedOver);
        }
    }

    /** The organization's offline holdings, most held first, optionally of one application and only those still held. */
    PageResult<OfflineHolding> offlineHoldings(String tenantId, String appCode, boolean heldOnly, int page, int size);

    /** Up to {@code limit} users of the organization whose spendable wallet still holds unspent wallet-ride earnings (RIDE_EARNING lots). */
    List<String> usersWithRideEarnings(String tenantId, int limit);

    /**
     * Keyset page of {@link #usersWithRideEarnings}: up to {@code limit} such users whose id sorts after {@code afterUserId}
     * (null = from the start), in id order, so a pass reaches every driver once even when some keep their lots.
     */
    List<String> usersWithRideEarningsAfter(String tenantId, String afterUserId, int limit);

    /** Up to {@code limit} organizations, in id order, where some spendable wallet still holds unspent wallet-ride earnings. */
    List<String> tenantsWithRideEarnings(int limit);
}
