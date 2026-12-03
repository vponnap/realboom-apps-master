package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.AllocationStatus;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.LinkSource;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.model.LotAllocation;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Posting rules of design section 6 exercised on in-memory ports: every journal type is posted once and each one
 * must balance (sum of debits = sum of credits = total), cached balances must equal the entries, and lots must
 * be drawn FIFO across apps.
 */
class PostingRulesTest {

    private static final String TENANT = "t1";
    private static final String AGENT = "agent-1";
    private static final String CUSTOMER = "cust-1";
    private static final Money NO_DAILY_CAP = Money.of("1000000");

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private PostingService posting;
    private int keys;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, mock(PlatformTransactionManager.class));
    }

    private CommandContext ctx() {
        return ctx("admin-1", "ADMIN");
    }

    private Account wallet(String userId) {
        return ports.accounts.find(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, userId)).orElseThrow();
    }

    private Account revenue(String app) {
        return ports.accounts.find(AccountKey.system(TENANT, AccountType.SYS_APP_REVENUE, app)).orElseThrow();
    }

    @Test
    void rideSettlementSplitsTheFareInOneBalancedJournalAndGivesTheDriverALot() {
        posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("1000"), "welcome");

        JournalView settled = posting.settleRide(ctx(), CUSTOMER, "driver-1", "BESTRIDE", Money.of("250"), Money.of("25"),
                "RIDE", "ride-1", "Ride ride-1");

        assertThat(settled.journalType()).isEqualTo("RIDE_SETTLEMENT");
        assertThat(wallet(CUSTOMER).balance()).isEqualTo(Money.of("750"));
        assertThat(wallet("driver-1").balance()).isEqualTo(Money.of("225"));
        assertThat(revenue("BESTRIDE").balance()).isEqualTo(Money.of("25"));
        assertThat(ports.lots.openLotsOldestFirst(wallet("driver-1").id(), 0, 100)).singleElement()
                .satisfies(lot -> assertThat(lot.remainingAmount()).isEqualTo(Money.of("225")));
    }

    @Test
    void rideSettlementWithNoFeeLeavesRevenueOut() {
        posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("10"), "welcome");

        posting.settleRide(ctx(), CUSTOMER, "driver-1", "BESTRIDE", Money.of("0.04"), Money.ZERO, "RIDE", "ride-1", null);

        assertThat(wallet("driver-1").balance()).isEqualTo(Money.of("0.04"));
        // no revenue line, so the app's shared revenue account is neither created nor locked
        assertThat(ports.accounts.find(AccountKey.system(TENANT, AccountType.SYS_APP_REVENUE, "BESTRIDE"))).isEmpty();
        assertThat(ports.lockCalls.get(ports.lockCalls.size() - 1))
                .containsExactlyInAnyOrder(wallet(CUSTOMER).id(), wallet("driver-1").id());
    }

    @Test
    void rideSettlementWithAFeeLocksTheWalletsFirstAndRevenueLast() {
        posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("100"), "welcome");

        posting.settleRide(ctx(), CUSTOMER, "driver-1", "BESTRIDE", Money.of("80"), Money.of("8"), "RIDE", "ride-1", null);

        List<UUID> order = ports.lockCalls.get(ports.lockCalls.size() - 1);
        assertThat(order).hasSize(3);
        assertThat(order.subList(0, 2)).isSorted()
                .containsExactlyInAnyOrder(wallet(CUSTOMER).id(), wallet("driver-1").id());
        assertThat(order.get(2)).isEqualTo(revenue("BESTRIDE").id());
    }

    @Test
    void everyPostingLocksPartyAccountsBeforeSystemAccountsEachInIdOrder() {
        posting.floatTopUp(ctx(), AGENT, "MATRIMONY", Money.of("1000"), "prepaid");
        posting.agentLoad(ctx(), AGENT, CUSTOMER, "BESTRIDE", Money.of("300"), null, NO_DAILY_CAP);
        posting.purchase(ctx(), CUSTOMER, "MATRIMONY", Money.of("50"), "pay-1");
        JournalView consume = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("40"), "RIDE", "r-1", null);
        posting.refund(ctx(), UUID.fromString(consume.journalId()), Money.of("10"), "late");
        JournalView hold = posting.openHold(ctx(), CUSTOMER, "BESTRIDE", Money.of("20"), "RIDE", "r-2", Duration.ofMinutes(5));
        posting.captureHold(ctx(), ports.holds.findByJournal(id(hold)).orElseThrow().id(), Money.of("15"));

        assertThat(ports.lockCalls).isNotEmpty().allSatisfy(order -> {
            List<Boolean> system = order.stream().map(id -> ports.accountsById.get(id).isSystem()).toList();
            int firstSystem = system.indexOf(true);
            List<UUID> party = firstSystem < 0 ? order : order.subList(0, firstSystem);
            List<UUID> shared = firstSystem < 0 ? List.of() : order.subList(firstSystem, order.size());
            assertThat(shared).allMatch(id -> ports.accountsById.get(id).isSystem());
            assertThat(party).isSorted();
            assertThat(shared).isSorted();
        });
    }

    @Test
    void consumeReadsOpenLotsOnlyUntilTheAmountIsCovered_andDrawsExactlyTheOldest() {
        for (int i = 0; i < WalletApplicationConstants.LOT_FETCH_BATCH * 2 + 5; i++) {
            posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("1"), "lot " + i);
            clock.advance(Duration.ofSeconds(1));
        }
        List<UUID> oldestFirst = ports.lots.openLotsOldestFirst(wallet(CUSTOMER).id(), 0, 1000).stream()
                .map(CreditLot::id).toList();

        ports.lotPagesRead.clear();
        JournalView small = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("3"), "RIDE", "r-1", null);
        assertThat(ports.lotPagesRead).containsExactly(0);
        assertThat(ports.lots.allocationsByJournal(id(small))).extracting(LotAllocation::lotId)
                .containsExactlyElementsOf(oldestFirst.subList(0, 3));

        ports.lotPagesRead.clear();
        int needed = WalletApplicationConstants.LOT_FETCH_BATCH + 2;
        JournalView large = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of(String.valueOf(needed)), "RIDE", "r-2", null);
        assertThat(ports.lotPagesRead).containsExactly(0, 1);
        assertThat(ports.lots.allocationsByJournal(id(large))).extracting(LotAllocation::lotId)
                .containsExactlyElementsOf(oldestFirst.subList(3, 3 + needed));
    }

    @Test
    void consumeOfMoreThanAllLotsHoldReadsEveryPageAndFailsAsBefore() {
        for (int i = 0; i < WalletApplicationConstants.LOT_FETCH_BATCH + 1; i++) {
            posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("1"), "lot " + i);
        }
        // the cached balance covers it, the lots do not: the draw must still see every lot and refuse
        Account wallet = wallet(CUSTOMER);
        ports.accountsById.put(wallet.id(), wallet.withBalance(Money.of("100"), clock.instant()));
        ports.lotPagesRead.clear();

        assertThatThrownBy(() -> posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("30"), "RIDE", "r-1", null))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE));
        assertThat(ports.lotPagesRead).containsExactly(0, 1);
    }

    @Test
    void rideSettlementMovesNothingWhenTheRiderCannotPay() {
        posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("100"), "welcome");

        assertThatThrownBy(() -> posting.settleRide(ctx(), CUSTOMER, "driver-1", "BESTRIDE", Money.of("100.01"),
                Money.of("10"), "RIDE", "ride-1", null))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE));

        assertThat(wallet(CUSTOMER).balance()).isEqualTo(Money.of("100"));
        assertThat(wallet("driver-1").balance()).isEqualTo(Money.ZERO);
    }

    @Test
    void reversingARideSettlementGivesEveryoneTheirMoneyBack() {
        posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("100"), "welcome");
        JournalView settled = posting.settleRide(ctx(), CUSTOMER, "driver-1", "BESTRIDE", Money.of("80"), Money.of("8"),
                "RIDE", "ride-1", null);

        posting.reverse(ctx(), UUID.fromString(settled.journalId()), "wrong fare");

        assertThat(wallet(CUSTOMER).balance()).isEqualTo(Money.of("100"));
        assertThat(wallet("driver-1").balance()).isEqualTo(Money.ZERO);
        assertThat(revenue("BESTRIDE").balance()).isEqualTo(Money.ZERO);
    }

    private CommandContext ctx(String userId, String role) {
        clock.advance(Duration.ofSeconds(1));
        String key = "k-" + (++keys);
        return new CommandContext(TENANT, userId, role, userId, key, "hash-" + key, "corr-" + key);
    }

    private static UUID id(JournalView view) {
        return UUID.fromString(view.journalId());
    }

    @Test
    void everyJournalTypeBalancesAndBalancesMatchTheEntries() {
        posting.floatTopUp(ctx(), AGENT, "MATRIMONY", Money.of("10000"), "prepaid");
        posting.agentLoad(ctx(), AGENT, CUSTOMER, "MATRIMONY", Money.of("300"), "first load", NO_DAILY_CAP);
        posting.grant(ctx(), CUSTOMER, "FOOD", Money.of("200"), "welcome");
        posting.purchase(ctx(), CUSTOMER, "MATRIMONY", Money.of("1000"), "pay-1");
        JournalView consume = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("450"), "RIDE", "r-1", "ride");
        JournalView hold = posting.openHold(ctx(), CUSTOMER, "BESTRIDE", Money.of("100"), "RIDE", "r-2",
                Duration.ofHours(1));
        UUID holdId = ports.holds.findByJournal(id(hold)).orElseThrow().id();
        posting.captureHold(ctx(), holdId, Money.of("60"));
        JournalView hold2 = posting.openHold(ctx(), CUSTOMER, "BESTRIDE", Money.of("50"), "RIDE", "r-3",
                Duration.ofHours(1));
        posting.releaseHold(ctx(), ports.holds.findByJournal(id(hold2)).orElseThrow().id());
        posting.refund(ctx(), id(consume), Money.of("100"), "partial");
        UUID walletId = ports.account(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, CUSTOMER)).id();
        posting.adjust(ctx(), walletId, Direction.CREDIT, Money.of("10"), "MATRIMONY", "goodwill");
        posting.adjust(ctx(), walletId, Direction.DEBIT, Money.of("5"), "MATRIMONY", "correction");
        JournalView consume2 = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("30"), "RIDE", "r-4", null);
        posting.reverse(ctx(), id(consume2), "mistake");

        posting.offlineCollection(ctx(), AGENT, "MATRIMONY", Money.of("1500"), "ONBOARDING_FEE", "p-1", "cash");
        posting.offlineSettlement(ctx(), AGENT, "MATRIMONY", Money.of("1500"), "ONBOARDING_FEE", "p-1", "received");
        posting.offlineCollection(ctx(), AGENT, "MATRIMONY", Money.of("90"), "ONBOARDING_FEE", "p-2", "cash lost");
        posting.writeOff(ctx(), AGENT, "MATRIMONY", Money.of("90"), "DISPUTE", "d-1", "lost in transit");

        JournalView shared = posting.transfer(ctx(), CUSTOMER, "MATRIMONY",
                List.of(new TransferLeg("cust-3", Money.of("40")), new TransferLeg("cust-4", Money.of("10"))), "team budget");
        posting.reverse(ctx(), id(shared), "undo the test transfer");
        JournalView rideFare = posting.settleRide(ctx(), CUSTOMER, "cust-4", "MATRIMONY", Money.of("10"), Money.of("1"),
                "RIDE", "ride-1", null);
        posting.reverse(ctx(), id(rideFare), "undo the test ride");
        posting.openingBalance(ctx(), CUSTOMER, "MATRIMONY", Money.of("80"), "PAYMENT_SERVICE", "acct-5");
        posting.refundCredit(ctx(), CUSTOMER, "MATRIMONY", Money.of("20"), "pay-9", "refund-9");
        posting.franchiseCommission(ctx(), "MATRIMONY", "franchise-1", "event-1", java.util.Map.of("cust-3", Money.of("5")));
        posting.franchiseAgentAllocation(ctx(), "cust-3", "MATRIMONY", Money.of("40"), "franchise-1", "member-1");
        posting.partnerFloat(ctx(), JournalType.PARTNER_FLOAT_DEBIT, AGENT, "MATRIMONY", Direction.DEBIT, Money.of("70"),
                "FRANCHISE_SALE", "sale-1", "sale");
        posting.partnerFloat(ctx(), JournalType.PARTNER_FLOAT_CREDIT, AGENT, "MATRIMONY", Direction.CREDIT, Money.of("20"),
                "FRANCHISE_SALE", "sale-1", "part refund");
        posting.partnerFloat(ctx(), JournalType.PARTNER_FLOAT_SETTLEMENT, AGENT, "MATRIMONY", Direction.DEBIT, Money.of("30"),
                "SETTLEMENT", "s-1", "settled");

        // driver earnings: a cash fee becomes dues, a gateway ride recovers them, a wallet ride pays into earnings, a payout and its return
        posting.rideCashSale(ctx(), "drv-1", "BESTRIDE", Money.of("15"), "ride-c1");
        posting.rideGatewaySale(ctx(), "drv-1", "BESTRIDE", Money.of("200"), Money.of("30"), "ride-g1");
        posting.settleRideToEarnings(ctx(), CUSTOMER, "drv-1", "BESTRIDE", Money.of("20"), Money.of("2"), "RIDE", "ride-w1", null);
        posting.driverPayout(ctx(), "drv-1", "BESTRIDE", Money.of("100"), "po-1");
        posting.driverPayoutReturn(ctx(), "drv-1", "BESTRIDE", Money.of("100"), "po-1");
        // a gateway sale with every party's share
        posting.sale(ctx(), new WalletCommands.Sale("MATRIMONY", "MARRIAGE_CONFIRMED", "evt-s1", new BigDecimal("100.00"), WalletCommands.SaleSource.GATEWAY,
                null, List.of()), Money.of("100"), List.of(
                new PostingService.SaleLine(WalletCommands.SaleParty.PLATFORM, null, Money.of("40")),
                new PostingService.SaleLine(WalletCommands.SaleParty.OWNER, "owner-1", Money.of("30")),
                new PostingService.SaleLine(WalletCommands.SaleParty.AGENT, null, Money.of("12")),
                new PostingService.SaleLine(WalletCommands.SaleParty.TAX, null, Money.of("18"))));
        // half of it refunded, every share in proportion
        posting.saleRefund(ctx(), new WalletCommands.SaleRefund("MATRIMONY", "evt-s1", "evt-s1-refund", new BigDecimal("50.00"), List.of()),
                Money.of("50"), List.of(
                new PostingService.SaleLine(WalletCommands.SaleParty.PLATFORM, null, Money.of("20")),
                new PostingService.SaleLine(WalletCommands.SaleParty.OWNER, "owner-1", Money.of("15")),
                new PostingService.SaleLine(WalletCommands.SaleParty.AGENT, null, Money.of("6")),
                new PostingService.SaleLine(WalletCommands.SaleParty.TAX, null, Money.of("9"))));
        // a success fee paid in cash to the agent, then the agent hands the cash over
        posting.sale(ctx(), new WalletCommands.Sale("MATRIMONY", "MARRIAGE_CONFIRMED", "evt-s2", new BigDecimal("50.00"), WalletCommands.SaleSource.OFFLINE,
                "agent-9", List.of()), Money.of("50"), List.of(new PostingService.SaleLine(WalletCommands.SaleParty.PLATFORM, null, Money.of("50"))));
        posting.offlineSaleHandover(ctx(), "agent-9", "MATRIMONY", Money.of("50"), "receipt-1", "handed to the branch");
        // a driver whose old wallet ride earnings are moved to the payout balance before payouts come from Wallet
        posting.settleRide(ctx(), CUSTOMER, "drv-2", "BESTRIDE", Money.of("40"), Money.of("4"), "RIDE", "ride-old", null);
        posting.transferRideEarnings(ctx(), "drv-2");
        // a gateway sale whose franchise and agent shares wait for the money, then settle; the agent is paid out and the bank returns it
        posting.sale(ctx(), new WalletCommands.Sale("MATRIMONY", "MARRIAGE_CONFIRMED", "evt-s3", new BigDecimal("90.00"), WalletCommands.SaleSource.GATEWAY,
                null, List.of()), Money.of("90"), List.of(new PostingService.SaleLine(WalletCommands.SaleParty.OWNER, "fr-1", Money.of("60"),
                WalletCommands.SharePartyType.FRANCHISE), new PostingService.SaleLine(WalletCommands.SaleParty.AGENT, "agent-7", Money.of("30"),
                WalletCommands.SharePartyType.AGENT)), true);
        posting.settleSale(ctx(), "evt-s3");
        posting.earningsPayout(ctx(), AccountType.AGENT_EARNINGS, "agent-7", "MATRIMONY", Money.of("20"), "po-a1", false);
        posting.earningsPayout(ctx(), AccountType.AGENT_EARNINGS, "agent-7", "MATRIMONY", Money.of("20"), "po-a1", true);
        // a driver subscription paid from earnings (the rest becomes dues), then its cashback paid by the platform
        posting.sale(ctx(), new WalletCommands.Sale("BESTRIDE", "DRIVER_SUBSCRIPTION", "driver-subscription:s1:2026-11-01", new BigDecimal("100.00"),
                WalletCommands.SaleSource.EARNINGS, "drv-3", List.of()), Money.of("100"), List.of(new PostingService.SaleLine(
                WalletCommands.SaleParty.PLATFORM, null, Money.of("100"))));
        posting.promotionCredit(ctx(), "drv-3", "BESTRIDE", Money.of("50"), "DRIVER_SUBSCRIPTION_CASHBACK", "driver-subscription-cashback:s1:2026-11-01");

        // every journal type was posted, except AGENT_COMMISSION: the wallet holds no commission logic, the type only
        // describes journals posted before the commission engine was removed (they can still be read and reversed)
        Set<JournalType> types = ports.journalsById.values().stream().map(Journal::type)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(JournalType.class)));
        Set<JournalType> expected = EnumSet.allOf(JournalType.class);
        expected.remove(JournalType.AGENT_COMMISSION);
        assertThat(types).containsExactlyInAnyOrderElementsOf(expected);

        // every journal balances and its total equals the debit side
        for (Journal journal : ports.journalsById.values()) {
            List<LedgerEntry> entries = ports.journals.entries(journal.id());
            assertThat(entries).as(journal.type() + " entries").hasSizeGreaterThanOrEqualTo(2);
            Money debits = sum(entries, Direction.DEBIT);
            Money credits = sum(entries, Direction.CREDIT);
            assertThat(debits).as(journal.type() + " debits = credits").isEqualTo(credits);
            assertThat(journal.totalAmount()).as(journal.type() + " total").isEqualTo(debits);
            assertThat(entries).allMatch(e -> e.amount().isPositive());
        }

        // cached balances equal the entries, and balanceAfter of the last entry equals the balance
        for (Account account : ports.accountsById.values()) {
            List<LedgerEntry> entries = ports.entriesByJournal.values().stream().flatMap(List::stream)
                    .filter(e -> e.accountId().equals(account.id())).toList();
            Money fromEntries = entries.stream()
                    .map(e -> e.direction() == account.normalSide() ? e.amount() : e.amount().negate())
                    .reduce(Money.ZERO, Money::plus);
            assertThat(account.balance()).as(account.accountNo()).isEqualTo(fromEntries);
            if (!entries.isEmpty()) {
                assertThat(entries.get(entries.size() - 1).balanceAfter()).isEqualTo(account.balance());
            }
        }

        Account wallet = ports.accountsById.get(walletId);
        // 1195.00 before the driver-earnings postings, less the 20.00 wallet ride paid into earnings and the 40.00 old-style ride
        assertThat(wallet.balance().toString()).isEqualTo("1135.00");
        // cash fee 15 -> dues; gateway share 170 recovers them (155 earned); wallet ride share 18 -> 173; payout 100 returned
        assertThat(ports.account(AccountKey.party(TENANT, AccountType.DRIVER_EARNINGS, "drv-1")).balance().toString()).isEqualTo("173.00");
        assertThat(ports.account(AccountKey.party(TENANT, AccountType.DRIVER_DUES, "drv-1")).balance().isZero()).isTrue();
        assertThat(ports.account(AccountKey.party(TENANT, AccountType.CUSTOMER_HELD, CUSTOMER)).balance().isZero())
                .isTrue();
        assertThat(ports.lotsById.values().stream().filter(lot -> lot.customerAccountId().equals(walletId))
                .map(CreditLot::remainingAmount).reduce(Money.ZERO, Money::plus))
                .as("lots hold exactly the wallet balance").isEqualTo(wallet.balance());
        // no agent commission: the agent who loaded the customer earns nothing from the wallet
        assertThat(ports.accounts.find(AccountKey.party(TENANT, AccountType.AGENT_EARNINGS, AGENT))).isEmpty();
        assertThat(ports.account(AccountKey.party(TENANT, AccountType.AGENT_FLOAT, AGENT)).balance().toString())
                .isEqualTo("9620.00");

        // the reversed consume is marked REVERSED
        assertThat(ports.journalsById.get(id(consume2)).status()).isEqualTo(JournalStatus.REVERSED);
        // one outbox event per journal
        assertThat(ports.outboxEvents).hasSize(ports.journalsById.size());
    }

    @Test
    void purchaseConsumeAndCaptureOfALinkedCustomerPostNoCommission() {
        ports.links.insertIfNoActive(new AgentLink(UUID.randomUUID(), TENANT, CUSTOMER, AGENT, "MATRIMONY",
                LinkSource.AGENT_LOAD, LinkStatus.ACTIVE, clock.instant(), null, null));
        posting.purchase(ctx(), CUSTOMER, "MATRIMONY", Money.of("100"), "pay-1");
        JournalView consume = posting.consume(ctx(), CUSTOMER, "MATRIMONY", Money.of("40"), "ORDER", "o-1", null);
        JournalView hold = posting.openHold(ctx(), CUSTOMER, "MATRIMONY", Money.of("30"), "ORDER", "o-2",
                Duration.ofMinutes(5));
        posting.captureHold(ctx(), ports.holds.findByJournal(id(hold)).orElseThrow().id(), Money.of("20"));

        assertThat(ports.journalsById.values()).extracting(Journal::type)
                .containsExactly(JournalType.PURCHASE, JournalType.CONSUME, JournalType.HOLD, JournalType.HOLD_CAPTURE);
        assertThat(ports.accounts.find(AccountKey.party(TENANT, AccountType.AGENT_EARNINGS, AGENT))).isEmpty();
        assertThat(ports.accounts.find(AccountKey.system(TENANT, AccountType.SYS_COMMISSION_EXPENSE, "MATRIMONY")))
                .isEmpty();
        assertThat(wallet(CUSTOMER).balance()).isEqualTo(Money.of("40"));
        assertThat(revenue("MATRIMONY").balance()).isEqualTo(Money.of("60"));
        // each posting locks only its own accounts: no commission accounts join the lock set
        assertThat(ports.lockCalls.get(ports.lockCalls.size() - 1)).hasSize(3);
        assertThat(ports.journalsById.get(id(consume)).status()).isEqualTo(JournalStatus.POSTED);
    }

    @Test
    void agentLoadNoLongerLinksTheCustomerToTheAgent() {
        posting.floatTopUp(ctx(), AGENT, "MATRIMONY", Money.of("1000"), "prepaid");
        posting.agentLoad(ctx(), AGENT, CUSTOMER, "MATRIMONY", Money.of("300"), null, NO_DAILY_CAP);

        assertThat(ports.linksById).isEmpty();
        assertThat(wallet(CUSTOMER).balance()).isEqualTo(Money.of("300"));
    }

    @Test
    void consumeDrawsLotsFifoAcrossApps() {
        posting.floatTopUp(ctx(), AGENT, "MATRIMONY", Money.of("1000"), "prepaid");
        posting.agentLoad(ctx(), AGENT, CUSTOMER, "MATRIMONY", Money.of("300"), null, NO_DAILY_CAP);
        posting.grant(ctx(), CUSTOMER, "FOOD", Money.of("200"), "welcome");
        posting.grant(ctx(), CUSTOMER, "BESTRIDE", Money.of("500"), "promo");

        JournalView consume = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("450"), "RIDE", "r-1", null);

        List<LotAllocation> allocations = ports.lots.allocationsByJournal(id(consume));
        Map<UUID, CreditLot> lots = ports.lotsById;
        assertThat(allocations).extracting(a -> lots.get(a.lotId()).sourceAppCode())
                .containsExactly("MATRIMONY", "FOOD");
        assertThat(allocations).extracting(a -> a.amount().toString()).containsExactly("300.00", "150.00");
        assertThat(allocations).allMatch(a -> a.status() == AllocationStatus.ALLOCATED
                && a.consumingAppCode().equals("BESTRIDE"));
        assertThat(lots.values()).extracting(l -> l.remainingAmount().toString())
                .containsExactly("0.00", "50.00", "500.00");
    }

    @Test
    void replayReturnsTheStoredJournalAndADifferentRequestConflicts() {
        posting.grant(ctx(), CUSTOMER, "MATRIMONY", Money.of("100"), "x");
        CommandContext first = ctx();
        JournalView original = posting.consume(first, CUSTOMER, "BESTRIDE", Money.of("10"), "RIDE", "r", null);

        JournalView again = posting.consume(first, CUSTOMER, "BESTRIDE", Money.of("10"), "RIDE", "r", null);
        assertThat(again.replayed()).isTrue();
        assertThat(again.journalId()).isEqualTo(original.journalId());

        CommandContext otherBody = new CommandContext(first.tenantId(), first.initiatedByUserId(),
                first.initiatedByRole(), first.scope(), first.idempotencyKey(), "another-hash", null);
        assertThatThrownBy(() -> posting.consume(otherBody, CUSTOMER, "BESTRIDE", Money.of("11"), "RIDE", "r", null))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));
    }

    @Test
    void refundIsCappedAtTheConsumedAmountLessEarlierRefunds() {
        posting.grant(ctx(), CUSTOMER, "MATRIMONY", Money.of("100"), "x");
        JournalView consume = posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("40"), "RIDE", "r", null);
        posting.refund(ctx(), id(consume), Money.of("30"), "part");

        assertThatThrownBy(() -> posting.refund(ctx(), id(consume), Money.of("10.01"), "too much"))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.LIMIT_EXCEEDED));
        posting.refund(ctx(), id(consume), Money.of("10"), "rest");
        assertThat(ports.account(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, CUSTOMER)).balance())
                .isEqualTo(Money.of("100"));
    }

    @Test
    void customerCanNotOverdraw() {
        posting.grant(ctx(), CUSTOMER, "MATRIMONY", Money.of("10"), "x");
        assertThatThrownBy(() -> posting.consume(ctx(), CUSTOMER, "BESTRIDE", Money.of("10.01"), "RIDE", "r", null))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE));
    }

    @Test
    void agentLoadRespectsTheDailyCap() {
        posting.floatTopUp(ctx(), AGENT, "MATRIMONY", Money.of("1000"), "prepaid");
        posting.agentLoad(ctx(AGENT, "AGENT"), AGENT, CUSTOMER, "MATRIMONY", Money.of("60"), null, Money.of("100"));
        assertThatThrownBy(() -> posting.agentLoad(ctx(AGENT, "AGENT"), AGENT, CUSTOMER, "MATRIMONY", Money.of("40.01"), null,
                Money.of("100")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.LIMIT_EXCEEDED));
    }

    private static Money sum(List<LedgerEntry> entries, Direction direction) {
        return entries.stream().filter(e -> e.direction() == direction).map(LedgerEntry::amount)
                .reduce(Money.ZERO, Money::plus);
    }
}
