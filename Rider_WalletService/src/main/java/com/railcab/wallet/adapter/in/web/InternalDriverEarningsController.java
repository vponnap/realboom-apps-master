package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.DriverEarningsUseCase;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * A driver's earnings and dues (docs/OPERATING_MODEL_DESIGN.md, section 6), service token only: Rider_RideService books each
 * finished cash or gateway ride, Rider_DriverEarningsService books payouts and asks what is payable. Every posting requires an
 * Idempotency-Key (use {@code ride-sale:<rideId>} and {@code driver-payout:<payoutId>}).
 */
@RestController
@RequestMapping(INTERNAL_BASE + "/drivers")
@Tag(name = "Driver earnings (internal)", description = "Ride sales, payouts and the payable balance of drivers (service token only)")
public class InternalDriverEarningsController {

    private final DriverEarningsUseCase earnings;
    private final com.railcab.wallet.application.EarningsTransferUseCase transfers;

    public InternalDriverEarningsController(DriverEarningsUseCase earnings, com.railcab.wallet.application.EarningsTransferUseCase transfers) {
        this.transfers = transfers;
        this.earnings = earnings;
    }

    @Operation(summary = "What a driver has earned, owes and may be paid out")
    @GetMapping("/{driverUserId}/earnings")
    public CommonResponseObject balance(@PathVariable String driverUserId) {
        CallerIdentity service = CurrentUser.require();
        return CommonResponseObject.success(earnings.balance(service.tenantId(), driverUserId));
    }

    @Operation(summary = "Book a finished cash or gateway ride (RIDE_CASH_SALE / RIDE_GATEWAY_SALE)",
            description = "CASH: the fee is taken from the driver's earnings, what they do not cover becomes dues. GATEWAY: the fare is "
                    + "split between the platform's revenue and the driver's earnings, dues recovered first. Once per ride (409 under "
                    + "another key).")
    @RequiresIdempotencyKey
    @PostMapping("/ride-sales")
    public CommonResponseObject rideSale(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                         @Valid @RequestBody WalletRequests.RideSaleRequest body) {
        return CommonResponseObject.success(earnings.rideSale(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.RideSale(body.driverUserId(), body.appCode(), body.rideId(), WireAmount.parse(body.fare()),
                        WireAmount.parse(body.platformFee()),
                        body.payment())));
    }

    @Operation(summary = "Book a driver payout sent to the bank (DRIVER_PAYOUT)",
            description = "409 INSUFFICIENT_BALANCE when it is more than the driver's earnings. Once per payout id.")
    @RequiresIdempotencyKey
    @PostMapping("/payouts")
    public CommonResponseObject payout(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @Valid @RequestBody WalletRequests.DriverPayoutRequest body) {
        return CommonResponseObject.success(earnings.payout(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.DriverPayout(body.driverUserId(), body.appCode(), WireAmount.parse(body.amount()), body.payoutId()), false));
    }

    @Operation(summary = "Credit a platform-funded promotion to a driver's earnings (PROMOTION_CREDIT)",
            description = "The driver subscription's next-day cashback (reference DRIVER_SUBSCRIPTION_CASHBACK), paid by the platform: "
                    + "Dr SYS_PROMOTION_EXPENSE / Cr the driver's dues (recovered first) and earnings. Once per eventId (409 under another "
                    + "key); use Idempotency-Key promotion-credit:<eventId>.")
    @RequiresIdempotencyKey
    @PostMapping("/promotion-credits")
    public CommonResponseObject promotionCredit(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                                @Valid @RequestBody WalletRequests.PromotionCreditRequest body) {
        return CommonResponseObject.success(earnings.promotionCredit(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.PromotionCredit(body.driverUserId(), body.appCode(), WireAmount.parse(body.amount()), body.reference(),
                        body.eventId())));
    }

    @Operation(summary = "Give back a payout the bank returned (DRIVER_PAYOUT_RETURN)")
    @RequiresIdempotencyKey
    @PostMapping("/payout-returns")
    public CommonResponseObject payoutReturn(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                             @Valid @RequestBody WalletRequests.DriverPayoutRequest body) {
        return CommonResponseObject.success(earnings.payout(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.DriverPayout(body.driverUserId(), body.appCode(), WireAmount.parse(body.amount()), body.payoutId()), true));
    }

    @Operation(summary = "Move drivers' unspent ride earnings into their payout balance (one batch)",
            description = "The one-time move before driver payouts come from Wallet: only RIDE_EARNING credits move (dues recovered "
                    + "first); grants and cashback stay spendable. Repeat with the same runId until more is false; a repeated or "
                    + "interrupted run moves nothing twice.")
    @PostMapping("/earnings-transfers")
    public CommonResponseObject earningsTransfers(@Valid @RequestBody WalletRequests.EarningsTransferRequest body) {
        return CommonResponseObject.success(transfers.run(CurrentUser.require(), CurrentUser.correlationId(), body.runId(),
                body.limit() == null ? com.railcab.wallet.application.WalletApplicationConstants.MAX_EARNINGS_TRANSFER_BATCH : body.limit()));
    }
}
