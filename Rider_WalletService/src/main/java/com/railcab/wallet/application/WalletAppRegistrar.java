package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.DirectoryApplication;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.SchedulerLock;
import com.railcab.wallet.domain.port.UserDirectory;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gives every active UAM application a {@code wallet_app} row under the same code, so no manual step is needed.
 *
 * <p>UAM stays the owner of applications: the wallet copies only the code and the display name. The directory is always asked
 * BEFORE any database write and no transaction is open around it. A row that exists is never modified (an admin may have
 * switched it off); creation is insert-if-absent, so two instances racing are safe. A UAM outage is logged and skipped:
 * it never breaks existing apps or a posting.
 */
@Service
public class WalletAppRegistrar {

    private static final Logger log = LoggerFactory.getLogger(WalletAppRegistrar.class);

    private final WalletAppRepository apps;
    private final UserDirectory directory;
    private final SchedulerLock lock;
    private final WalletSettings settings;
    private final AppRegistrationPolicy policy;
    private final Clock clock;
    private final AccountRepository accounts;
    private final TransactionTemplate tx;
    /** Codes UAM did not list, with the time they were checked; bounded, so a flood of bad codes can not grow it. */
    private final Map<String, Instant> misses = new ConcurrentHashMap<>();

    public WalletAppRegistrar(WalletAppRepository apps, UserDirectory directory, SchedulerLock lock,
                              WalletSettings settings, AppRegistrationPolicy policy, Clock clock,
                              AccountRepository accounts, PlatformTransactionManager transactionManager) {
        this.apps = apps;
        this.directory = directory;
        this.lock = lock;
        this.settings = settings;
        this.policy = policy;
        this.clock = clock;
        this.accounts = accounts;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * Scheduled entry: takes the lease so only one instance runs it.
     *
     * @return apps created (0 when disabled or another instance runs it)
     */
    public int runScheduled() {
        if (!policy.enabled()) {
            return 0;
        }
        if (!lock.tryAcquire(WalletApplicationConstants.LOCK_APP_REGISTRATION, settings.schedulerLease().toMillis())) {
            return 0;
        }
        try {
            return registerMissing();
        } finally {
            lock.release(WalletApplicationConstants.LOCK_APP_REGISTRATION);
        }
    }

    /**
     * Registers the active UAM applications that have no wallet row, at most {@code maxPerRun}.
     *
     * @return number of apps created; 0 when disabled or UAM could not answer
     */
    public int registerMissing() {
        if (!policy.enabled()) {
            return 0;
        }
        List<DirectoryApplication> listed = listFromUam();
        if (listed.isEmpty()) {
            return 0;
        }
        Set<String> known = new HashSet<>();
        apps.findAll().forEach(a -> known.add(a.appCode()));
        known.forEach(this::provisionSystemAccounts);
        int created = 0;
        for (DirectoryApplication app : listed) {
            if (created >= policy.maxPerRun()) {
                log.info("wallet.app-registration.capped max={}", policy.maxPerRun());
                break;
            }
            String code = normalise(app.code());
            if (code == null || known.contains(code)) {
                continue;
            }
            if (insert(code, app.name())) {
                provisionSystemAccounts(code);
                created++;
            }
        }
        return created;
    }

    /**
     * Registers one code when UAM lists it as an active application. Used when a request names a code with no row.
     * Never call it inside a database transaction (it makes an HTTP call).
     *
     * @return true when a row for the code exists afterwards
     */
    public boolean registerOne(String appCode) {
        String code = normalise(appCode);
        if (!policy.enabled() || code == null || !code.equals(appCode)) {
            return false;
        }
        Instant now = clock.instant();
        Instant missed = misses.get(code);
        if (missed != null && missed.plus(policy.missCacheTtl()).isAfter(now)) {
            return false;
        }
        if (apps.findByCode(code).isPresent()) {
            return true;
        }
        DirectoryApplication match = listFromUam().stream().filter(a -> code.equals(normalise(a.code()))).findFirst()
                .orElse(null);
        if (match == null) {
            if (misses.size() >= WalletApplicationConstants.APP_MISS_CACHE_MAX) {
                misses.clear();
            }
            misses.put(code, now);
            return false;
        }
        insert(code, match.name());
        provisionSystemAccounts(code);
        return apps.findByCode(code).isPresent();
    }

    private List<DirectoryApplication> listFromUam() {
        try {
            List<DirectoryApplication> listed = directory.applications(settings.defaultTenant());
            return listed == null ? List.of() : listed;
        } catch (RuntimeException e) {
            log.warn("wallet.app-registration.uam-unavailable reason={}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private boolean insert(String code, String name) {
        String display = name == null || name.isBlank() ? code : name.trim();
        if (display.length() > WalletApplicationConstants.APP_DISPLAY_NAME_MAX) {
            display = display.substring(0, WalletApplicationConstants.APP_DISPLAY_NAME_MAX);
        }
        try {
            boolean created = apps.createIfAbsent(new WalletApp(code, display, policy.defaultEnabled(),
                    policy.defaultCanIssue(), policy.defaultCanConsume(), 0), clock.instant());
            if (created) {
                log.info("wallet.app-registration.created app={} enabled={} canIssue={} canConsume={}", code,
                        policy.defaultEnabled(), policy.defaultCanIssue(), policy.defaultCanConsume());
            }
            return created;
        } catch (RuntimeException e) {
            log.warn("wallet.app-registration.failed app={} reason={}", code, e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Makes sure the app's per-app system accounts exist in the platform organization (covers apps created before accounts
     * were provisioned up front). A failure is logged and skipped: the accounts are also created by the first posting.
     */
    private void provisionSystemAccounts(String code) {
        try {
            tx.executeWithoutResult(status ->
                    SystemAccountProvisioning.ensureForApp(accounts, settings.defaultTenant(), code, clock.instant()));
        } catch (RuntimeException e) {
            log.warn("wallet.app-registration.system-accounts-failed app={} reason={}", code, e.getClass().getSimpleName());
        }
    }

    /** @return the upper-cased code, or null when blank or longer than the column allows */
    private static String normalise(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String upper = code.trim().toUpperCase(Locale.ROOT);
        return upper.length() > WalletApplicationConstants.APP_CODE_MAX ? null : upper;
    }
}
