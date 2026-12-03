package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.WalletDomainConstants;
import com.railcab.wallet.domain.port.AccountRepository;
import org.springframework.stereotype.Service;

/**
 * A driver's earnings and dues (docs/OPERATING_MODEL_DESIGN.md, section 6): what each finished cash or gateway ride adds, what a
 * payout takes, and what may be paid out. Called with the service token only (Rider_RideService books rides, Rider_DriverEarningsService
 * books payouts and asks what is payable). Every posting is idempotent on the caller's key and, as a last line of defence, booked
 * at most once per ride or payout.
 */
@Service
public class DriverEarningsUseCase {

    private final PostingService posting;
    private final AccountRepository accounts;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;

    public DriverEarningsUseCase(PostingService posting, AccountRepository accounts, AppPolicy appPolicy,
                                 IdempotencyService idempotency) {
        this.posting = posting;
        this.accounts = accounts;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
    }

    /** RIDE_CASH_SALE or RIDE_GATEWAY_SALE, by the ride's payment. */
    public JournalView rideSale(CallerIdentity service, String idempotencyKey, String correlationId, WalletCommands.RideSale command) {
        String key = idempotency.requireKey(idempotencyKey);
        String driver = Inputs.required(command.driverUserId(), "driverUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String rideId = Inputs.required(command.rideId(), "rideId");
        Money fare = Inputs.positiveAmount(command.fare());
        Money fee = Inputs.amount(command.platformFee(), "platformFee");
        if (fee.lessThan(Money.ZERO) || fee.greaterThan(fare)) {
            throw Inputs.invalid("platformFee must be between 0 and fare");
        }
        WalletCommands.RidePayment payment = command.payment();
        if (payment == null) {
            throw Inputs.invalid("payment must be CASH or GATEWAY");
        }
        if (payment == WalletCommands.RidePayment.CASH && !fee.isPositive()) {
            throw Inputs.invalid("A cash ride with no platform fee has nothing to book");
        }
        JournalType type = payment == WalletCommands.RidePayment.CASH ? JournalType.RIDE_CASH_SALE : JournalType.RIDE_GATEWAY_SALE;
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(type, driver, appCode, fare, fee, rideId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return payment == WalletCommands.RidePayment.CASH
                ? posting.rideCashSale(ctx, driver, appCode, fee, rideId)
                : posting.rideGatewaySale(ctx, driver, appCode, fare, fee, rideId);
    }

    /** DRIVER_PAYOUT (or, when {@code returned}, DRIVER_PAYOUT_RETURN). */
    public JournalView payout(CallerIdentity service, String idempotencyKey, String correlationId, WalletCommands.DriverPayout command,
                              boolean returned) {
        String key = idempotency.requireKey(idempotencyKey);
        String driver = Inputs.required(command.driverUserId(), "driverUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String payoutId = Inputs.required(command.payoutId(), "payoutId");
        Money amount = Inputs.positiveAmount(command.amount());
        JournalType type = returned ? JournalType.DRIVER_PAYOUT_RETURN : JournalType.DRIVER_PAYOUT;
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(type, driver, appCode, amount, payoutId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return returned
                ? posting.driverPayoutReturn(ctx, driver, appCode, amount, payoutId)
                : posting.driverPayout(ctx, driver, appCode, amount, payoutId);
    }

    /**
     * PROMOTION_CREDIT: a platform-funded credit to a driver's earnings for a known promotion (the subscription cashback). Idempotent
     * on the caller's key (use {@code promotion-credit:<eventId>}) and, as a last line of defence, once per event id.
     */
    public JournalView promotionCredit(CallerIdentity service, String idempotencyKey, String correlationId,
                                       WalletCommands.PromotionCredit command) {
        String key = idempotency.requireKey(idempotencyKey);
        String driver = Inputs.required(command.driverUserId(), "driverUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String reference = Inputs.required(command.reference(), "reference");
        String eventId = Inputs.required(command.eventId(), "eventId");
        Money amount = Inputs.positiveAmount(command.amount());
        if (!WalletDomainConstants.PROMOTION_REFERENCES.contains(reference)) {
            throw Inputs.invalid("reference must be one of " + WalletDomainConstants.PROMOTION_REFERENCES);
        }
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.PROMOTION_CREDIT, driver, appCode, amount,
                reference, eventId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.promotionCredit(ctx, driver, appCode, amount, reference, eventId);
    }

    /** What a driver has earned and owes in the caller's organization; {@code payable} is what a payout may take. */
    public DriverBalanceView balance(String tenantId, String driverUserId) {
        String driver = Inputs.required(driverUserId, "driverUserId");
        Money earnings = accounts.find(AccountKey.party(tenantId, AccountType.DRIVER_EARNINGS, driver))
                .map(a -> a.balance()).orElse(Money.ZERO);
        Money dues = accounts.find(AccountKey.party(tenantId, AccountType.DRIVER_DUES, driver))
                .map(a -> a.balance()).orElse(Money.ZERO);
        return new DriverBalanceView(driver, ViewFormat.amount(earnings), ViewFormat.amount(dues), ViewFormat.amount(earnings));
    }

    /**
     * @param payable equal to {@code earnings}: dues are always recovered from earnings first, so a driver with dues has none
     */
    public record DriverBalanceView(String driverUserId, MoneyAmount earnings, MoneyAmount dues, MoneyAmount payable) {
    }
}
