package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.view.AccountPerApp;
import com.railcab.wallet.application.view.AccountView;
import com.railcab.wallet.application.view.AdminUserWallet;
import com.railcab.wallet.application.view.AgentCustomer;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.AgentSummary;
import com.railcab.wallet.application.view.EntryView;
import com.railcab.wallet.application.view.JournalDetail;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.application.view.AgentAppView;
import com.railcab.wallet.application.view.WalletAppView;
import com.railcab.wallet.application.view.WalletSummary;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read use cases for customers, agents and admins. Customer and agent views are always scoped to the token's
 * user id; nothing here creates an account (accounts appear on the first credit).
 */
@Service
public class WalletQueryService {

    private final WalletReadPort read;
    private final AccountRepository accounts;
    private final JournalRepository journals;
    private final AgentLinkRepository links;
    private final WalletAppRepository apps;
    private final SystemAccountProvisioner systemAccounts;

    public WalletQueryService(WalletReadPort read, AccountRepository accounts, JournalRepository journals,
                              AgentLinkRepository links, WalletAppRepository apps, SystemAccountProvisioner systemAccounts) {
        this.read = read;
        this.accounts = accounts;
        this.journals = journals;
        this.links = links;
        this.apps = apps;
        this.systemAccounts = systemAccounts;
    }

    /**
     * Page request after capping.
     *
     * @param page zero-based page
     * @param size page size (1..100)
     */
    public record Paging(int page, int size) {
        /** @return the paging with page at least 0 and size between 1 and 100 (default 20) */
        public static Paging of(Integer page, Integer size) {
            int p = page == null || page < 0 ? 0 : page;
            int s = size == null || size <= 0 ? WalletApplicationConstants.DEFAULT_PAGE_SIZE
                    : Math.min(size, WalletApplicationConstants.MAX_PAGE_SIZE);
            return new Paging(p, s);
        }
    }

    /**
     * Time window of a list; either side may be open.
     *
     * @param from inclusive start
     * @param to   exclusive end
     */
    public record Window(Instant from, Instant to) {
    }

    // ---------------------------------------------------------------- customer

    /** @return the wallet of a user (zero balances when the user has no account yet) */
    public WalletSummary walletOf(String tenantId, String userId) {
        Optional<Account> wallet = accounts.find(AccountKey.party(tenantId, AccountType.CUSTOMER_WALLET, userId));
        Optional<Account> held = accounts.find(AccountKey.party(tenantId, AccountType.CUSTOMER_HELD, userId));
        return new WalletSummary(userId,
                wallet.map(a -> a.id().toString()).orElse(null),
                wallet.map(Account::accountNo).orElse(null),
                wallet.map(a -> a.status().name()).orElse(AccountStatus.ACTIVE.name()),
                ViewFormat.amount(wallet.map(Account::balance).orElse(Money.ZERO)),
                ViewFormat.amount(held.map(Account::balance).orElse(Money.ZERO)),
                wallet.map(a -> read.perApp(a.id())).orElse(List.of()));
    }

    /** @return the entries of the caller's CUSTOMER_WALLET account */
    public PageResult<EntryView> myTransactions(CallerIdentity caller, String app, String direction, String type,
                                                Window window, Paging paging) {
        return entriesOf(caller.tenantId(), AccountType.CUSTOMER_WALLET, caller.userId(), app, direction, type, window,
                paging);
    }

    /** @return a journal whose subject is the caller (404 otherwise) */
    public JournalDetail myJournal(CallerIdentity caller, String journalId) {
        UUID id = Inputs.pathId(journalId, "Journal");
        Journal journal = journals.findById(id)
                .filter(j -> j.tenantId().equals(caller.tenantId()) && caller.userId().equals(j.subjectUserId()))
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Journal not found"));
        return detail(journal);
    }

    // ---------------------------------------------------------------- agent

    /** @return an agent's float and earnings */
    public AgentSummary agentSummary(String tenantId, String agentUserId) {
        Optional<Account> flt = accounts.find(AccountKey.party(tenantId, AccountType.AGENT_FLOAT, agentUserId));
        Optional<Account> earnings = accounts.find(AccountKey.party(tenantId, AccountType.AGENT_EARNINGS, agentUserId));
        Money balance = flt.map(Account::balance).orElse(Money.ZERO);
        Money limit = flt.map(Account::creditLimit).orElse(Money.ZERO);
        return new AgentSummary(agentUserId, flt.map(a -> a.id().toString()).orElse(null),
                ViewFormat.amount(balance), ViewFormat.amount(limit), ViewFormat.amount(balance.plus(limit)),
                earnings.map(a -> a.id().toString()).orElse(null),
                ViewFormat.amount(earnings.map(Account::balance).orElse(Money.ZERO)),
                flt.map(a -> a.status().name()).orElse(AccountStatus.ACTIVE.name()),
                flt.map(a -> read.perApp(a.id())).orElse(List.of()),
                earnings.map(a -> read.perApp(a.id())).orElse(List.of()));
    }

    /** @return entries of the agent's FLOAT (default) or EARNINGS account */
    public PageResult<EntryView> agentTransactions(CallerIdentity agent, String account, String app, String direction,
                                                   Window window, Paging paging) {
        AccountType type = WalletApplicationConstants.ACCOUNT_SELECTOR_EARNINGS.equalsIgnoreCase(account) ? AccountType.AGENT_EARNINGS : AccountType.AGENT_FLOAT;
        if (account != null && !account.isBlank() && !WalletApplicationConstants.ACCOUNT_SELECTOR_EARNINGS.equalsIgnoreCase(account)
                && !WalletApplicationConstants.ACCOUNT_SELECTOR_FLOAT.equalsIgnoreCase(account)) {
            throw Inputs.invalid("account must be FLOAT or EARNINGS");
        }
        return entriesOf(agent.tenantId(), type, agent.userId(), app, direction, null, window, paging);
    }

    /** @return commission entries of the agent's earnings account */
    public PageResult<EntryView> agentEarnings(CallerIdentity agent, String app, Window window, Paging paging) {
        return entriesOf(agent.tenantId(), AccountType.AGENT_EARNINGS, agent.userId(), app, null, null, window, paging);
    }

    /**
     * The entries of an agent's or a franchise's earnings account (AGENT_EARNINGS / FRANCHISE_EARNINGS), or of its pending twin when
     * {@code pending} is set, for a service that has checked who may see them (Rider_FranchiseService's "my earnings").
     */
    public PageResult<EntryView> earningsEntries(String tenantId, String ownerType, String ownerId, boolean pending, String app,
                                                 Window window, Paging paging) {
        AccountType settled = com.railcab.wallet.domain.model.EarningsPayout.earningsAccountOf(PayoutUseCase.payoutOwner(ownerType));
        return entriesOf(tenantId, pending ? settled.pendingTwin() : settled, Inputs.required(ownerId, "ownerId"), app, null, null,
                window, paging);
    }

    /** @return the customers linked to the agent with lifetime aggregates */
    public PageResult<AgentCustomer> agentCustomers(CallerIdentity agent, Paging paging) {
        return read.agentCustomers(agent.tenantId(), agent.userId(), paging.page(), paging.size());
    }

    // ---------------------------------------------------------------- admin

    /** @return accounts matching the filter */
    public PageResult<AccountView> accounts(String tenantId, String ownerType, String ownerId, String type,
                                            String status, String appCode, Paging paging) {
        if (tenantId != null && com.railcab.wallet.domain.model.OwnerType.SYSTEM.name().equalsIgnoreCase(ownerType) && paging.page() == 0) {
            // The organization's system accounts exist for every app as soon as an admin looks at them, not after a first posting.
            systemAccounts.ensureForTenant(tenantId);
        }
        return read.accounts(new WalletReadPort.AccountFilter(tenantId,
                Inputs.optionalEnum(com.railcab.wallet.domain.model.OwnerType.class, ownerType, "ownerType"),
                blankToNull(ownerId), Inputs.optionalEnum(AccountType.class, type, "type"),
                Inputs.optionalEnum(AccountStatus.class, status, "status"), blankToNull(appCode)),
                paging.page(), paging.size());
    }

    /** @return the entries of any account of the tenant */
    public PageResult<EntryView> accountEntries(String tenantId, String accountId, String app, String direction,
                                                Window window, Paging paging) {
        UUID id = Inputs.pathId(accountId, "Account");
        accounts.findById(id).filter(a -> tenantId == null || a.tenantId().equals(tenantId))
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Account not found"));
        return read.entries(new WalletReadPort.EntryFilter(id, blankToNull(app),
                Inputs.optionalEnum(Direction.class, direction, "direction"), null, window.from(), window.to()),
                paging.page(), paging.size());
    }

    /** @return every account of a user with per-app totals and the user's ACTIVE agent link */
    public AdminUserWallet userWallet(String tenantId, String userId) {
        List<AccountView> owned = read.accountsOfOwner(tenantId, userId);
        List<AccountPerApp> perApp = owned.stream()
                .map(a -> new AccountPerApp(a.accountId(), read.perApp(UUID.fromString(a.accountId())))).toList();
        AgentLinkView link = links.findActive(tenantId, userId).map(AgentLinkView::of).orElse(null);
        return new AdminUserWallet(userId, owned, perApp, link);
    }

    /** @return journals matching the filter */
    public PageResult<JournalView> journals(String tenantId, String type, String app, String user, String agent,
                                            String status, Window window, Paging paging) {
        return read.journals(new WalletReadPort.JournalFilter(tenantId,
                Inputs.optionalEnum(com.railcab.wallet.domain.model.JournalType.class, type, "type"),
                blankToNull(app), blankToNull(user), blankToNull(agent),
                Inputs.optionalEnum(com.railcab.wallet.domain.model.JournalStatus.class, status, "status"),
                window.from(), window.to()), paging.page(), paging.size());
    }

    /** @return one journal with entries, lots and allocations */
    public JournalDetail journal(String tenantId, String journalId) {
        UUID id = Inputs.pathId(journalId, "Journal");
        Journal journal = journals.findById(id).filter(j -> tenantId == null || j.tenantId().equals(tenantId))
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Journal not found"));
        return detail(journal);
    }

    /**
     * The registered apps an agent can add credits in: enabled and allowed to issue. Each says whether the agent's own
     * access includes it, because a load still needs the agent to hold the app.
     */
    public List<AgentAppView> issuingApps(CallerIdentity agent) {
        return apps.findAll().stream()
                .filter(a -> a.enabled() && a.canIssue())
                .map(a -> new AgentAppView(a.appCode(), a.displayName(), agent.hasApp(a.appCode())))
                .toList();
    }

    /** @return every app */
    public List<WalletAppView> apps() {
        return apps.findAll().stream().map(WalletAppView::of).toList();
    }

    /** @return agent links */
    public PageResult<AgentLinkView> links(String tenantId, String customer, String agent, String status,
                                           Paging paging) {
        return read.links(new WalletReadPort.LinkFilter(tenantId, blankToNull(customer), blankToNull(agent),
                Inputs.optionalEnum(com.railcab.wallet.domain.model.LinkStatus.class, status, "status")),
                paging.page(), paging.size());
    }

    // ---------------------------------------------------------------- helpers

    private PageResult<EntryView> entriesOf(String tenantId, AccountType type, String ownerId, String app,
                                            String direction, String journalType, Window window, Paging paging) {
        Direction dir = Inputs.optionalEnum(Direction.class, direction, "direction");
        var jType = Inputs.optionalEnum(com.railcab.wallet.domain.model.JournalType.class, journalType, "type");
        Optional<Account> account = accounts.find(AccountKey.party(tenantId, type, ownerId));
        if (account.isEmpty()) {
            return PageResult.of(List.of(), paging.page(), paging.size(), 0);
        }
        return read.entries(new WalletReadPort.EntryFilter(account.get().id(), blankToNull(app), dir, jType,
                window.from(), window.to()), paging.page(), paging.size());
    }

    private JournalDetail detail(Journal journal) {
        return JournalDetail.of(JournalView.of(journal, false), read.journalLines(journal.id()),
                read.lotsCreatedBy(journal.id()), read.allocationsOf(journal.id()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
