package com.railcab.wallet.application.readiness;

import com.railcab.wallet.application.port.WalletReadinessPort.SystemAccounts;
import com.railcab.wallet.domain.model.WalletApp;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.railcab.wallet.application.readiness.ReadinessConstants.*;
import static org.assertj.core.api.Assertions.assertThat;

/** Every wallet check's PASS / FAIL / UNKNOWN rule, decided from facts only (no I/O). */
class WalletReadinessRulesTest {

    private static final String CODE = "PASUPU_KUMKUMA_MATRIMONY_APP";
    private static final int ALL = WalletReadinessRules.EXPECTED_SYSTEM_ACCOUNTS;

    private static WalletApp app(boolean enabled, boolean canIssue, boolean canConsume) {
        return new WalletApp(CODE, "Matrimony", enabled, canIssue, canConsume, 0L);
    }

    private static WalletReadinessFacts facts(ReadinessFact<Optional<WalletApp>> app,
                                              ReadinessFact<Boolean> treasury, ReadinessFact<SystemAccounts> accounts) {
        return new WalletReadinessFacts(app, treasury, accounts);
    }

    private static WalletReadinessFacts ready() {
        return facts(ReadinessFact.of(Optional.of(app(true, true, true))), ReadinessFact.of(true), ReadinessFact.of(new SystemAccounts(ALL, 0)));
    }

    private static ReadinessCheck check(List<ReadinessCheck> checks, String id) {
        return checks.stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void sixChecksInAFixedOrder() {
        assertThat(ALL).isEqualTo(18);
        assertThat(WalletReadinessRules.evaluate(CODE, ready())).extracting(ReadinessCheck::id).containsExactly(
                APP_REGISTERED, APP_ENABLED, APP_CAN_ISSUE, APP_CAN_CONSUME,
                TREASURY_CONFIGURED, SYSTEM_ACCOUNTS_READY);
    }

    @Test
    void fullyConfiguredAppPassesEveryCheckWithoutFixPaths() {
        List<ReadinessCheck> checks = WalletReadinessRules.evaluate(CODE, ready());
        assertThat(checks).allSatisfy(c -> {
            assertThat(c.status()).isEqualTo(ReadinessStatus.PASS);
            assertThat(c.fixPath()).isNull();
            assertThat(c.messageKey()).startsWith("readiness.wallet.").endsWith(".pass");
        });
        assertThat(check(checks, APP_REGISTERED).params()).containsEntry(PARAM_DISPLAY_NAME, "Matrimony");
        assertThat(check(checks, APP_REGISTERED).messageKey()).isEqualTo("readiness.wallet.appRegistered.pass");
        assertThat(check(checks, SYSTEM_ACCOUNTS_READY).params())
                .containsEntry(PARAM_PRESENT, "18").containsEntry(PARAM_EXPECTED, "18")
                .doesNotContainKey(PARAM_CREATED_ON_DEMAND);
    }

    @Test
    void unregisteredAppFailsEveryCheckBecauseNoneCanPass() {
        // even facts that look fine elsewhere can not make a dependent check pass without the app
        List<ReadinessCheck> checks = WalletReadinessRules.evaluate(CODE, facts(ReadinessFact.of(Optional.empty()), ReadinessFact.of(true), ReadinessFact.of(new SystemAccounts(ALL, 0))));
        assertThat(checks).allSatisfy(c -> assertThat(c.status()).isEqualTo(ReadinessStatus.FAIL));
        assertThat(check(checks, APP_REGISTERED).fixPath()).isNull();
        assertThat(check(checks, APP_REGISTERED).messageKey()).isEqualTo("readiness.wallet.appRegistered.fail");
        assertThat(check(checks, TREASURY_CONFIGURED).fixPath()).isEqualTo("/wallet/admin/treasury?application=" + CODE);
        assertThat(check(checks, SYSTEM_ACCOUNTS_READY).fixPath())
                .isEqualTo("/wallet/admin/system-accounts?application=" + CODE);
    }

    @Test
    void eachAppFlagFailsOnItsOwn() {
        List<ReadinessCheck> disabled = WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(false, true, true))), ReadinessFact.of(true),
                ReadinessFact.of(new SystemAccounts(ALL, 0))));
        assertThat(check(disabled, APP_ENABLED).status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(check(disabled, APP_ENABLED).messageKey()).isEqualTo("readiness.wallet.appEnabled.fail");
        assertThat(check(disabled, APP_CAN_ISSUE).status()).isEqualTo(ReadinessStatus.PASS);
        // all system accounts exist: still ready even while the app is switched off
        assertThat(check(disabled, SYSTEM_ACCOUNTS_READY).status()).isEqualTo(ReadinessStatus.PASS);

        List<ReadinessCheck> noIssue = WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(true, false, true))), ReadinessFact.of(true),
                ReadinessFact.of(new SystemAccounts(ALL, 0))));
        assertThat(check(noIssue, APP_CAN_ISSUE).status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(check(noIssue, APP_CAN_ISSUE).messageKey()).isEqualTo("readiness.wallet.appCanIssue.fail");
        assertThat(check(noIssue, APP_CAN_CONSUME).status()).isEqualTo(ReadinessStatus.PASS);

        List<ReadinessCheck> noConsume = WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(true, true, false))), ReadinessFact.of(true),
                ReadinessFact.of(new SystemAccounts(ALL, 0))));
        assertThat(check(noConsume, APP_CAN_CONSUME).status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(check(noConsume, APP_CAN_CONSUME).fixPath()).isNull();
    }

    @Test
    void noTreasuryRowFails() {
        ReadinessCheck treasury = check(WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(true, true, true))), ReadinessFact.of(false),
                ReadinessFact.of(new SystemAccounts(ALL, 0)))), TREASURY_CONFIGURED);
        assertThat(treasury.status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(treasury.messageKey()).isEqualTo("readiness.wallet.treasuryConfigured.fail");
    }

    @Test
    void missingSystemAccountsPassWhenTheEnabledAppWillCreateThemOnDemand() {
        ReadinessCheck accounts = check(WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(true, true, true))), ReadinessFact.of(true),
                ReadinessFact.of(new SystemAccounts(0, 0)))), SYSTEM_ACCOUNTS_READY);
        assertThat(accounts.status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(accounts.params()).containsEntry(PARAM_CREATED_ON_DEMAND, "true").containsEntry(PARAM_PRESENT, "0");
        assertThat(accounts.fixPath()).isNull();
    }

    @Test
    void missingSystemAccountsFailWhenTheAppIsDisabled() {
        ReadinessCheck accounts = check(WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(false, true, true))), ReadinessFact.of(true),
                ReadinessFact.of(new SystemAccounts(3, 0)))), SYSTEM_ACCOUNTS_READY);
        assertThat(accounts.status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(accounts.params()).containsEntry(PARAM_PRESENT, "3");
        assertThat(accounts.messageKey()).isEqualTo("readiness.wallet.systemAccountsReady.fail");
    }

    @Test
    void aFrozenOrClosedSystemAccountFails() {
        ReadinessCheck accounts = check(WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(true, true, true))), ReadinessFact.of(true),
                ReadinessFact.of(new SystemAccounts(ALL, 1)))), SYSTEM_ACCOUNTS_READY);
        assertThat(accounts.status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(accounts.params()).containsEntry(PARAM_INACTIVE, "1");
    }

    @Test
    void unreadableAppMakesOnlyTheAppChecksUnknown() {
        List<ReadinessCheck> checks = WalletReadinessRules.evaluate(CODE, facts(ReadinessFact.unknown(REASON_TIMEOUT), ReadinessFact.of(true), ReadinessFact.of(new SystemAccounts(ALL, 0))));
        for (String id : List.of(APP_REGISTERED, APP_ENABLED, APP_CAN_ISSUE, APP_CAN_CONSUME)) {
            ReadinessCheck c = check(checks, id);
            assertThat(c.status()).as(id).isEqualTo(ReadinessStatus.UNKNOWN);
            assertThat(c.params()).isEqualTo(Map.of(PARAM_REASON, REASON_TIMEOUT));
            assertThat(c.fixPath()).isNull();
        }
        assertThat(check(checks, APP_REGISTERED).messageKey()).isEqualTo("readiness.wallet.appRegistered.unknown");
        // facts that were read still decide their own checks
        assertThat(check(checks, TREASURY_CONFIGURED).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(checks, SYSTEM_ACCOUNTS_READY).status()).isEqualTo(ReadinessStatus.PASS);
    }

    @Test
    void unreadableAppWithMissingAccountsLeavesTheAccountCheckUnknown() {
        ReadinessCheck accounts = check(WalletReadinessRules.evaluate(CODE, facts(ReadinessFact.unknown(REASON_ERROR), ReadinessFact.of(true), ReadinessFact.of(new SystemAccounts(2, 0)))),
                SYSTEM_ACCOUNTS_READY);
        assertThat(accounts.status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(accounts.params()).containsEntry(PARAM_REASON, REASON_ERROR);
    }

    @Test
    void eachUnreadableFactMakesOnlyItsOwnCheckUnknown() {
        List<ReadinessCheck> checks = WalletReadinessRules.evaluate(CODE, facts(
                ReadinessFact.of(Optional.of(app(true, true, true))), ReadinessFact.unknown(REASON_BUSY),
                ReadinessFact.unknown(REASON_TIMEOUT)));
        assertThat(check(checks, TREASURY_CONFIGURED).status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(check(checks, TREASURY_CONFIGURED).params()).containsEntry(PARAM_REASON, REASON_BUSY);
        assertThat(check(checks, SYSTEM_ACCOUNTS_READY).status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(check(checks, SYSTEM_ACCOUNTS_READY).fixPath())
                .isEqualTo("/wallet/admin/system-accounts?application=" + CODE);
        assertThat(check(checks, APP_REGISTERED).status()).isEqualTo(ReadinessStatus.PASS);
    }

    @Test
    void notApplicableCoversEveryCheckWithoutFixPath() {
        assertThat(WalletReadinessRules.notApplicable()).hasSize(6).allSatisfy(c -> {
            assertThat(c.status()).isEqualTo(ReadinessStatus.NOT_APPLICABLE);
            assertThat(c.fixPath()).isNull();
            assertThat(c.params()).isEmpty();
            assertThat(c.messageKey()).endsWith(".not_applicable");
        });
    }

    @Test
    void messageKeysFollowTheContractLayout() {
        assertThat(ReadinessChecks.messageKey(SYSTEM_ACCOUNTS_READY, ReadinessStatus.WARN))
                .isEqualTo("readiness.wallet.systemAccountsReady.warn");
        assertThat(ReadinessChecks.messageKey(TREASURY_CONFIGURED, ReadinessStatus.NOT_APPLICABLE))
                .isEqualTo("readiness.wallet.treasuryConfigured.not_applicable");
        // an id without the service prefix is used as is
        assertThat(ReadinessChecks.messageKey("OTHER_CHECK", ReadinessStatus.PASS)).isEqualTo("readiness.wallet.otherCheck.pass");
        assertThat(ReadinessChecks.fixPath(FIX_TREASURY, "ECOMMERCE_APP")).isEqualTo("/wallet/admin/treasury?application=ECOMMERCE_APP");
    }

    @Test
    void checksAndReportsAreImmutable() {
        ReadinessCheck nullParams = new ReadinessCheck("X", ReadinessStatus.PASS, "k", null, null);
        assertThat(nullParams.params()).isEmpty();
        ReadinessReport report = new ReadinessReport(SERVICE, CODE, "org", java.time.Instant.EPOCH, null);
        assertThat(report.checks()).isEmpty();
        assertThat(ReadinessFact.of(1).known()).isTrue();
        assertThat(ReadinessFact.unknown(REASON_ERROR).known()).isFalse();
    }
}
