package com.railcab.wallet.application.statement;

import com.railcab.wallet.common.money.LedgerCurrency;
import com.railcab.wallet.application.AdminAuditRecorder;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.Inputs;
import com.railcab.wallet.application.PersonNameService;
import com.railcab.wallet.application.port.StatementReadPort;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.config.StatementProperties;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.port.AccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Bank-statement style history of one ledger account per calendar month: opening balance, lines with a running balance,
 * totals, a category summary, and a reconciliation check against the ledger's recorded balance.
 *
 * <p><b>Consistency.</b> Every read runs in ONE read-only REPEATABLE READ transaction, i.e. one database snapshot: the
 * opening balance, the totals, the page of lines and the recorded closing balance all describe the same instant, even while
 * postings commit around it. A posting that commits after the snapshot appears in the next request, never half in this one.
 *
 * <p><b>One source of truth.</b> The opening balance is what the account's earlier entries add up to; the closing balance
 * is the balance the ledger recorded (the last entry's {@code balance_after}, or the account's cached balance for the month
 * still in progress). {@code reconciled} says that {@code opening + credits - debits} equals that recorded closing. When
 * it does not, the statement is still returned (200, {@code reconciled=false}) and the mismatch is logged at ERROR.
 *
 * <p>Who may read which account is decided by the caller of this class through {@link Locator}: a person's own accounts are
 * found by the token's subject and tenant, an admin's by account id within the admin's own organization.
 */
@Service
public class StatementService {

    private static final Logger log = LoggerFactory.getLogger(StatementService.class);

    private final StatementReadPort read;
    private final AccountRepository accounts;
    private final PersonNameService names;
    private final AdminAuditRecorder audit;
    private final StatementProperties properties;
    private final Clock clock;
    private final TransactionTemplate snapshot;
    private final TransactionTemplate write;

    public StatementService(StatementReadPort read, AccountRepository accounts, PersonNameService names,
                            AdminAuditRecorder audit, StatementProperties properties, Clock clock,
                            PlatformTransactionManager transactionManager) {
        this.read = read;
        this.accounts = accounts;
        this.names = names;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
        this.snapshot = new TransactionTemplate(transactionManager);
        this.snapshot.setReadOnly(true);
        this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.write = new TransactionTemplate(transactionManager);
    }

    /**
     * Which account to read. Exactly one of the two forms: a person's account by owner and type (the account may not exist
     * yet), or an account by id (it must exist in the tenant).
     *
     * @param tenantId  tenant of the session
     * @param accountId account id, or null
     * @param ownerId   owner of a party account, or null
     * @param type      type of a party account, or null
     */
    public record Locator(String tenantId, UUID accountId, String ownerId, AccountType type) {
        /** @return the locator of a person's account of a type */
        public static Locator owned(String tenantId, String ownerId, AccountType type) {
            return new Locator(tenantId, null, ownerId, type);
        }

        /** @return the locator of one account by id */
        public static Locator byId(String tenantId, UUID accountId) {
            return new Locator(tenantId, accountId, null, null);
        }
    }

    /**
     * A whole month for export, with everything the renderers need.
     *
     * @param statement  the statement with ALL of the month's lines
     * @param holderName the account holder's name when the identity directory knows it, else null
     * @param title      heading (organization or product name)
     * @param generatedAt when the export was produced
     */
    public record ExportData(StatementView statement, String holderName, String title, Instant generatedAt) {
    }

    // ---------------------------------------------------------------- account selector

    /**
     * @param selector WALLET (default), HELD, FLOAT or EARNINGS
     * @return the account type
     */
    public static AccountType accountType(String selector) {
        if (selector == null || selector.isBlank()) {
            return AccountType.CUSTOMER_WALLET;
        }
        return switch (selector.trim().toUpperCase(Locale.ROOT)) {
            case StatementConstants.ACCOUNT_WALLET -> AccountType.CUSTOMER_WALLET;
            case StatementConstants.ACCOUNT_HELD -> AccountType.CUSTOMER_HELD;
            case StatementConstants.ACCOUNT_FLOAT -> AccountType.AGENT_FLOAT;
            case StatementConstants.ACCOUNT_EARNINGS -> AccountType.AGENT_EARNINGS;
            default -> throw Inputs.invalid("account must be WALLET, HELD, FLOAT or EARNINGS");
        };
    }

    // ---------------------------------------------------------------- use cases

    /**
     * One month of an account.
     *
     * @param page zero-based page of lines (null = 0)
     * @param size lines per page (null = 50, capped by {@code railcab.wallet.statement.max-page-size})
     */
    public StatementView statement(Locator locator, String month, String app, Integer page, Integer size,
                                   String correlationId) {
        StatementPeriod period = StatementPeriod.of(month, properties.zoneId(), clock);
        int pageNo = page == null || page < 0 ? 0 : page;
        int pageSize = size == null || size <= 0 ? StatementConstants.DEFAULT_PAGE_SIZE
                : Math.min(size, properties.maxPageSize());
        String appFilter = blankToNull(app);
        return snapshot.execute(status -> build(resolve(locator), locator, period, appFilter, pageNo, pageSize, false,
                correlationId));
    }

    /** @return the months of the account that have activity, newest first */
    public StatementView.Months months(Locator locator) {
        return snapshot.execute(status -> {
            Optional<Account> account = resolve(locator);
            List<StatementView.MonthActivity> months = account.map(a -> read.activeMonths(a.id(), properties.zone()).stream()
                    .map(m -> new StatementView.MonthActivity(m.month(), m.count())).toList()).orElse(List.of());
            return new StatementView.Months(accountView(account, locator, null), properties.zone(), months);
        });
    }

    /** @return the twelve months of a year with opening, credits, debits and closing balance */
    public StatementView.YearSummary summary(Locator locator, Integer year, String app, String correlationId) {
        int y = year == null ? YearMonth.now(clock.withZone(properties.zoneId())).getYear() : year;
        StatementPeriod.requireYear(y);
        String appFilter = blankToNull(app);
        return snapshot.execute(status -> buildYear(resolve(locator), locator, y, appFilter, correlationId));
    }

    /**
     * A whole month for CSV or PDF, refused with STATEMENT_TOO_LARGE above the configured line cap. The export is recorded in
     * the audit trail (who, which account, which month, format, number of lines).
     */
    public ExportData export(CallerIdentity caller, Locator locator, String month, String app, String format,
                             String correlationId) {
        StatementPeriod period = StatementPeriod.of(month, properties.zoneId(), clock);
        String appFilter = blankToNull(app);
        StatementView statement = snapshot.execute(status ->
                build(resolve(locator), locator, period, appFilter, 0, properties.maxExportLines(), true, correlationId));
        recordExport(caller, locator, statement, format, correlationId);
        String ownerId = statement.account().ownerId();
        String holder = ownerId == null ? null : names.names(locator.tenantId(), ownerId).get(ownerId);
        return new ExportData(statement, holder, properties.title(), clock.instant());
    }

    // ---------------------------------------------------------------- building

    private Optional<Account> resolve(Locator locator) {
        if (locator.accountId() != null) {
            return Optional.of(accounts.findById(locator.accountId()).filter(a -> a.tenantId().equals(locator.tenantId()))
                    .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Account not found")));
        }
        return accounts.find(AccountKey.party(locator.tenantId(), locator.type(), locator.ownerId()));
    }

    private StatementView build(Optional<Account> found, Locator locator, StatementPeriod period, String app, int page,
                                int size, boolean all, String correlationId) {
        String generatedAt = ViewFormat.time(clock.instant());
        StatementView.Period periodView = new StatementView.Period(period.month().toString(),
                ViewFormat.time(period.from()), ViewFormat.time(period.to()), properties.zone());
        if (found.isEmpty()) {
            return new StatementView(accountView(found, locator, app), periodView, ViewFormat.amount(BigDecimal.ZERO),
                    ViewFormat.amount(BigDecimal.ZERO), new StatementView.Totals(ViewFormat.amount(BigDecimal.ZERO),
                    ViewFormat.amount(BigDecimal.ZERO), 0), List.of(), true, List.of(), page, size, 0, 0, generatedAt);
        }
        Account account = found.get();
        Direction normal = account.normalSide();
        BigDecimal opening = read.netBefore(account.id(), normal, app, period.from());
        List<StatementReadPort.Flow> flows = read.flows(account.id(), app, period.from(), period.to());
        StatementAssembler.Sums sums = StatementAssembler.sums(flows, normal);
        if (all && sums.count() > properties.maxExportLines()) {
            throw new WalletDomainException(WalletErrorCode.STATEMENT_TOO_LARGE, "This month has " + sums.count()
                    + " lines; an export holds at most " + properties.maxExportLines()
                    + ". Use the paged statement, or export from a shorter period.");
        }
        BigDecimal recordedClosing = recordedClosing(account, app, period.to());
        BigDecimal rolled = opening.add(sums.credits()).subtract(sums.debits());
        boolean reconciled = rolled.compareTo(recordedClosing) == 0;
        if (!reconciled) {
            log.error("wallet.statement.unreconciled correlationId={} accountId={} month={} opening={} credits={} debits={} "
                            + "expectedClosing={} recordedClosing={}", correlationId, account.id(), period.month(), opening,
                    sums.credits(), sums.debits(), rolled, recordedClosing);
        }
        int offset = all ? 0 : page * size;
        int limit = all ? (int) Math.max(sums.count(), 1) : size;
        List<StatementView.Line> lines = sums.count() == 0 ? List.of()
                : read.lines(account.id(), normal, app, period.from(), period.to(), opening, offset, limit).stream()
                .map(r -> StatementAssembler.line(r, normal, account.ownerId())).toList();
        int pageSize = all ? limit : size;
        int pages = all ? (sums.count() == 0 ? 0 : 1) : (int) ((sums.count() + size - 1) / size);
        return new StatementView(accountView(found, locator, app), periodView, ViewFormat.amount(opening),
                ViewFormat.amount(recordedClosing), new StatementView.Totals(ViewFormat.amount(sums.credits()),
                ViewFormat.amount(sums.debits()), sums.count()), StatementAssembler.categories(flows, normal), reconciled,
                lines, all ? 0 : page, pageSize, sums.count(), pages, generatedAt);
    }

    /**
     * The balance the ledger recorded at the end of the period. For all apps together: the last entry's balance_after, or the
     * account's cached balance while the period has not ended (it was written in the posting transaction, so inside this
     * snapshot it is always in step with the entries). For one app there is no recorded figure, so it is what that app's
     * entries add up to.
     */
    private BigDecimal recordedClosing(Account account, String app, Instant end) {
        if (app != null) {
            return read.netBefore(account.id(), account.normalSide(), app, end);
        }
        if (end.isAfter(clock.instant())) {
            return account.balance().value();
        }
        return read.recordedBalanceBefore(account.id(), end).orElse(BigDecimal.ZERO);
    }

    private StatementView.YearSummary buildYear(Optional<Account> found, Locator locator, int year, String app,
                                                String correlationId) {
        Instant from = StatementPeriod.of(YearMonth.of(year, 1), properties.zoneId()).from();
        Instant to = StatementPeriod.of(YearMonth.of(year, 12), properties.zoneId()).to();
        List<StatementView.MonthRow> rows = new ArrayList<>();
        if (found.isEmpty()) {
            for (int m = 1; m <= 12; m++) {
                rows.add(new StatementView.MonthRow(YearMonth.of(year, m).toString(), ViewFormat.amount(BigDecimal.ZERO),
                        ViewFormat.amount(BigDecimal.ZERO), ViewFormat.amount(BigDecimal.ZERO),
                        ViewFormat.amount(BigDecimal.ZERO), 0));
            }
            return new StatementView.YearSummary(accountView(found, locator, app), year, properties.zone(),
                    ViewFormat.amount(BigDecimal.ZERO), ViewFormat.amount(BigDecimal.ZERO), rows, true);
        }
        Account account = found.get();
        Direction normal = account.normalSide();
        Map<String, BigDecimal[]> credits = new LinkedHashMap<>();
        Map<String, long[]> counts = new LinkedHashMap<>();
        for (StatementReadPort.MonthFlow flow : read.monthFlows(account.id(), app, properties.zone(), from, to)) {
            BigDecimal[] sums = credits.computeIfAbsent(flow.month(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            sums[flow.direction() == normal ? 0 : 1] = sums[flow.direction() == normal ? 0 : 1].add(flow.amount());
            counts.computeIfAbsent(flow.month(), k -> new long[1])[0] += flow.count();
        }
        BigDecimal yearOpening = read.netBefore(account.id(), normal, app, from);
        BigDecimal running = yearOpening;
        for (int m = 1; m <= 12; m++) {
            String key = YearMonth.of(year, m).toString();
            BigDecimal[] sums = credits.getOrDefault(key, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            BigDecimal closing = running.add(sums[0]).subtract(sums[1]);
            rows.add(new StatementView.MonthRow(key, ViewFormat.amount(running), ViewFormat.amount(sums[0]),
                    ViewFormat.amount(sums[1]), ViewFormat.amount(closing), counts.getOrDefault(key, new long[1])[0]));
            running = closing;
        }
        BigDecimal recorded = recordedClosing(account, app, to);
        boolean reconciled = running.compareTo(recorded) == 0;
        if (!reconciled) {
            log.error("wallet.statement.summary.unreconciled correlationId={} accountId={} year={} expectedClosing={} "
                    + "recordedClosing={}", correlationId, account.id(), year, running, recorded);
        }
        return new StatementView.YearSummary(accountView(found, locator, app), year, properties.zone(),
                ViewFormat.amount(yearOpening), ViewFormat.amount(recorded), rows, reconciled);
    }

    private static StatementView.Account accountView(Optional<Account> found, Locator locator, String app) {
        return found.map(a -> new StatementView.Account(a.id().toString(), a.accountNo(), a.accountType().name(), a.ownerId(),
                        app, LedgerCurrency.code(), a.normalSide().name()))
                .orElseGet(() -> new StatementView.Account(null, null, locator.type() == null ? null : locator.type().name(),
                        locator.ownerId(), app, LedgerCurrency.code(), Direction.CREDIT.name()));
    }

    private void recordExport(CallerIdentity caller, Locator locator, StatementView statement, String format,
                              String correlationId) {
        String target = statement.account().accountId() != null ? statement.account().accountId() : locator.ownerId();
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("month", statement.period().month());
        after.put("format", format);
        after.put("lines", statement.totalLines());
        after.put("ownerId", statement.account().ownerId());
        if (statement.account().appCode() != null) {
            after.put("app", statement.account().appCode());
        }
        write.executeWithoutResult(status -> audit.record(caller, StatementConstants.ADMIN_ACTION_EXPORT,
                StatementConstants.TARGET_TYPE_ACCOUNT, target, null, after, null, correlationId));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
