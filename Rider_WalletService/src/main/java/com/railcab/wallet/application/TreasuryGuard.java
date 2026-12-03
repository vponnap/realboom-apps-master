package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.TreasuryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.function.Supplier;

/**
 * Keeps issuing within the organization's budget. When an app has a budget, the grant and the spend happen in one transaction: a
 * grant that fails leaves the budget untouched, and a grant that would overdraw it is refused.
 */
@Component
public class TreasuryGuard {

    private final TreasuryRepository treasury;
    private final Clock clock;
    private final TransactionTemplate tx;

    @Autowired
    public TreasuryGuard(TreasuryRepository treasury, Clock clock, PlatformTransactionManager transactionManager) {
        this.treasury = treasury;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    private TreasuryGuard() {
        this.treasury = null;
        this.clock = null;
        this.tx = null;
    }

    /** A guard that never limits (for callers without a treasury). */
    public static TreasuryGuard none() {
        return new TreasuryGuard();
    }

    /** Runs {@code issuing} after taking {@code amount} from the app's budget, if it has one. */
    public <T> T issuing(String tenantId, String appCode, Money amount, String actor, String reference, Supplier<T> issuing) {
        if (treasury == null) {
            return issuing.get();
        }
        return tx.execute(status -> {
            if (treasury.spend(tenantId, appCode, amount, actor, reference, clock.instant()) == TreasuryRepository.Spend.INSUFFICIENT) {
                throw new WalletDomainException(WalletErrorCode.TREASURY_EXHAUSTED,
                        "The organization's budget for " + appCode + " is too small for this grant. Ask for the budget to be increased.");
            }
            return issuing.get();
        });
    }
}
