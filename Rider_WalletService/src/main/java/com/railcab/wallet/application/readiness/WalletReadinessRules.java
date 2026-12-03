package com.railcab.wallet.application.readiness;

import com.railcab.wallet.application.port.WalletReadinessPort;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.WalletApp;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static com.railcab.wallet.application.readiness.ReadinessConstants.*;

/**
 * Turns {@link WalletReadinessFacts} into the wallet's readiness checks. Pure: no I/O, no clock, no Spring.
 *
 * <p>Rules (checks are listed in this order):
 * <ul>
 * <li>{@code WALLET_APP_REGISTERED}: PASS when a {@code wallet_app} row with the code exists, else FAIL.</li>
 * <li>{@code WALLET_APP_ENABLED}, {@code WALLET_APP_CAN_ISSUE}, {@code WALLET_APP_CAN_CONSUME}: PASS when the
 * registered app's {@code enabled} / {@code can_issue} / {@code can_consume} flag is true, else FAIL (also FAIL when
 * the app is not registered: they can not pass).</li>
 * <li>{@code WALLET_TREASURY_CONFIGURED}: PASS when the organization has a treasury row for the app, else FAIL.</li>
 * <li>{@code WALLET_SYSTEM_ACCOUNTS_READY}: the per-app system accounts are created lazily by the first posting
 * ({@code AccountRepository.ensure}), and creating one only needs the {@code wallet_app} row (foreign key). So: FAIL
 * when the app is not registered; FAIL when any existing system account of the app in the organization is not ACTIVE
 * (frozen or closed accounts refuse postings); PASS when all of them exist; otherwise (some or all still to be created)
 * PASS with {@code createdOnDemand=true} when the app is enabled (postings will create them), FAIL when it is disabled
 * (nothing will create them).</li>
 * </ul>
 * A dependent check whose own fact could not be read is UNKNOWN; when the app is known to be unregistered the dependent
 * checks FAIL regardless, since they can not pass.
 */
public final class WalletReadinessRules {

    /** Number of system account types kept per app. */
    public static final int EXPECTED_SYSTEM_ACCOUNTS = (int) Arrays.stream(AccountType.values())
            .filter(t -> t.ownerType() == OwnerType.SYSTEM && t.perApp()).count();

    private WalletReadinessRules() {
    }

    /** @return NOT_APPLICABLE for every wallet check */
    public static List<ReadinessCheck> notApplicable() {
        return List.of(APP_REGISTERED, APP_ENABLED, APP_CAN_ISSUE, APP_CAN_CONSUME,
                TREASURY_CONFIGURED, SYSTEM_ACCOUNTS_READY).stream().map(ReadinessChecks::notApplicable).toList();
    }

    /** @return the six wallet checks for a catalogue application, in the fixed order */
    public static List<ReadinessCheck> evaluate(String code, WalletReadinessFacts facts) {
        ReadinessFact<Optional<WalletApp>> app = facts.app();
        return List.of(
                registered(code, app),
                appFlag(APP_ENABLED, code, app, WalletApp::enabled),
                appFlag(APP_CAN_ISSUE, code, app, WalletApp::canIssue),
                appFlag(APP_CAN_CONSUME, code, app, WalletApp::canConsume),
                treasury(code, app, facts.treasury()),
                systemAccounts(code, app, facts.systemAccounts()));
    }

    private static ReadinessCheck registered(String code, ReadinessFact<Optional<WalletApp>> app) {
        if (!app.known()) {
            return ReadinessChecks.unknown(APP_REGISTERED, FIX_APPS, code, app.unknownReason());
        }
        return app.value().map(a -> ReadinessChecks.pass(APP_REGISTERED, Map.of(PARAM_DISPLAY_NAME, a.displayName())))
                .orElseGet(() -> ReadinessChecks.fail(APP_REGISTERED, FIX_APPS, code, Map.of()));
    }

    private static ReadinessCheck appFlag(String id, String code, ReadinessFact<Optional<WalletApp>> app,
                                          Predicate<WalletApp> flag) {
        if (!app.known()) {
            return ReadinessChecks.unknown(id, FIX_APPS, code, app.unknownReason());
        }
        return app.value().filter(flag).isPresent()
                ? ReadinessChecks.pass(id, Map.of())
                : ReadinessChecks.fail(id, FIX_APPS, code, Map.of());
    }

    private static ReadinessCheck treasury(String code, ReadinessFact<Optional<WalletApp>> app,
                                           ReadinessFact<Boolean> treasury) {
        if (notRegistered(app)) {
            return ReadinessChecks.fail(TREASURY_CONFIGURED, FIX_TREASURY, code, Map.of());
        }
        if (!treasury.known()) {
            return ReadinessChecks.unknown(TREASURY_CONFIGURED, FIX_TREASURY, code, treasury.unknownReason());
        }
        return Boolean.TRUE.equals(treasury.value())
                ? ReadinessChecks.pass(TREASURY_CONFIGURED, Map.of())
                : ReadinessChecks.fail(TREASURY_CONFIGURED, FIX_TREASURY, code, Map.of());
    }

    private static ReadinessCheck systemAccounts(String code, ReadinessFact<Optional<WalletApp>> app,
                                                 ReadinessFact<WalletReadinessPort.SystemAccounts> accounts) {
        if (notRegistered(app)) {
            return ReadinessChecks.fail(SYSTEM_ACCOUNTS_READY, FIX_SYSTEM_ACCOUNTS, code, Map.of());
        }
        if (!accounts.known()) {
            return ReadinessChecks.unknown(SYSTEM_ACCOUNTS_READY, FIX_SYSTEM_ACCOUNTS, code, accounts.unknownReason());
        }
        WalletReadinessPort.SystemAccounts found = accounts.value();
        String present = String.valueOf(found.present());
        String expected = String.valueOf(EXPECTED_SYSTEM_ACCOUNTS);
        if (found.inactive() > 0) {
            return ReadinessChecks.fail(SYSTEM_ACCOUNTS_READY, FIX_SYSTEM_ACCOUNTS, code, Map.of(PARAM_PRESENT, present,
                    PARAM_EXPECTED, expected, PARAM_INACTIVE, String.valueOf(found.inactive())));
        }
        if (found.present() >= EXPECTED_SYSTEM_ACCOUNTS) {
            return ReadinessChecks.pass(SYSTEM_ACCOUNTS_READY, Map.of(PARAM_PRESENT, present, PARAM_EXPECTED, expected));
        }
        if (!app.known()) {
            return ReadinessChecks.unknown(SYSTEM_ACCOUNTS_READY, FIX_SYSTEM_ACCOUNTS, code, app.unknownReason());
        }
        Map<String, String> params = Map.of(PARAM_PRESENT, present, PARAM_EXPECTED, expected,
                PARAM_CREATED_ON_DEMAND, String.valueOf(true));
        return app.value().filter(WalletApp::enabled).isPresent()
                ? ReadinessChecks.pass(SYSTEM_ACCOUNTS_READY, params)
                : ReadinessChecks.fail(SYSTEM_ACCOUNTS_READY, FIX_SYSTEM_ACCOUNTS, code, params);
    }

    /** @return true only when the app is known NOT to be registered (an unreadable app is not "not registered") */
    private static boolean notRegistered(ReadinessFact<Optional<WalletApp>> app) {
        return app.known() && app.value().isEmpty();
    }
}
