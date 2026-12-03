package com.railcab.wallet.adapter.in.web.dto;

import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.common.money.MoneyAmount;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Request bodies of the wallet API (docs/WALLET_API_CONTRACT.md). Amounts are {@code {"code", "value"}} objects in the
 * ledger currency (a bare number or decimal string from an older caller is still read, in the ledger currency). Identity
 * never comes from a body (only the subject of a user/agent/customer action, e.g. the customer an agent loads, which the use
 * case checks).
 */
public final class WalletRequests {

    private WalletRequests() {
    }

    @Schema(description = "Agent loads credits into a customer's wallet, from float or from cash taken from the customer.")
    public record AgentLoadRequest(
            @NotBlank @Size(max = MAX_ID) String customerUserId,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @Size(max = MAX_TEXT) String note,
            @Schema(description = "AGENT_FLOAT (default) or CASH_FROM_CUSTOMER: the agent took the money from the "
                    + "customer, so no float is needed and the cash is tracked as the agent's cash-in-hand.",
                    example = "CASH_FROM_CUSTOMER") String fundingSource) {
    }

    @Schema(description = "Admin grants credits to a customer.")
    public record GrantRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin confirms cash a staff member collected has reached the organization.")
    public record CashSettlementRequest(
            @NotBlank @Size(max = MAX_ID) String collectorUserId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @Size(max = MAX_TEXT) String note) {
    }

    @Schema(description = "Close the books up to and including a day (UTC, yyyy-MM-dd).")
    public record PeriodCloseRequest(
            @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "Use the format yyyy-MM-dd") String periodEnd,
            @Size(max = 500) String note) {
    }

    @Schema(description = "Raise a dispute about a posting, a person, or both.")
    public record DisputeRequest(
            @Size(max = 64) String journalId,
            @Size(max = 80) String subjectUserId,
            MoneyAmount amount,
            @NotBlank @Size(max = 500) String reason) {
    }

    @Schema(description = "Resolve a dispute: REJECTED, REVERSED or WRITTEN_OFF (the last needs an app and an amount).")
    public record DisputeResolutionRequest(
            @NotBlank @Size(max = 16) String outcome,
            @NotBlank @Size(max = 500) String note,
            @Size(max = 32) String appCode,
            MoneyAmount amount) {
    }

    @Schema(description = "Add to or remove from the organization's issuing budget of an app.")
    public record TreasuryAllocationRequest(
            @NotBlank @Size(max = 32) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Pattern(regexp = "^(ADD|REMOVE)$", message = "direction must be ADD or REMOVE") String direction,
            @Size(max = 500) String note) {
    }

    @Schema(description = "Who is told about alerts and the amounts that raise one. A blank amount switches that rule off.")
    public record AlertSettingsRequest(
            boolean enabled,
            @Size(max = 10) java.util.List<@Size(max = 254) String> recipients,
            MoneyAmount lowFloatThreshold,
            MoneyAmount largeTransferThreshold) {
    }

    @Schema(description = "A staff member asks to hand cash they collected over to the organization.")
    public record CashHandoverRequest(
            @NotNull MoneyAmount amount,
            @Size(max = MAX_TEXT) String note) {
    }

    @Schema(description = "An administrator confirms a handover request, in the app the cash belongs to.")
    public record CashHandoverConfirmRequest(
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @Size(max = MAX_TEXT) String note) {
    }

    @Schema(description = "An administrator rejects a handover request.")
    public record CashHandoverRejectRequest(@NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin gives an agent float.")
    public record FloatTopUpRequest(
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin sets an agent's credit limit.")
    public record CreditLimitRequest(
            @NotNull MoneyAmount creditLimit,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin adjustment; CREDIT increases the holder's balance, DEBIT decreases it.")
    public record AdjustmentRequest(
            @NotBlank @Size(max = MAX_ID) String accountId,
            @NotBlank @Pattern(regexp = "^(CREDIT|DEBIT)$", message = "must be CREDIT or DEBIT") String direction,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin reverses a journal.")
    public record ReverseRequest(@NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin freezes or unfreezes an account.")
    public record AccountStatusRequest(
            @NotBlank @Pattern(regexp = "^(ACTIVE|FROZEN)$", message = "must be ACTIVE or FROZEN") String status,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "Admin gives a UAM application a wallet configuration.")
    public record AppCreateRequest(
            @NotBlank @Size(max = 32) String appCode,
            @NotBlank @Size(max = 100) String displayName,
            @NotNull Boolean enabled,
            @NotNull Boolean canIssue,
            @NotNull Boolean canConsume) {
    }

    @Schema(description = "Admin changes an app's wallet flags.")
    public record AppUpdateRequest(
            @NotBlank @Size(max = 100) String displayName,
            @NotNull Boolean enabled,
            @NotNull Boolean canIssue,
            @NotNull Boolean canConsume,
            @NotNull Long version) {
    }

    @Schema(description = "Admin reassigns (to newAgentUserId) or ends an agent link.")
    public record LinkUpdateRequest(
            @NotBlank @Pattern(regexp = "^(REASSIGN|END)$", message = "must be REASSIGN or END") String action,
            @Size(max = MAX_ID) String newAgentUserId,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "App backend spends credits.")
    public record ConsumeRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId,
            @Size(max = MAX_TEXT) String description) {
    }

    @Schema(description = "App backend reserves credits.")
    public record HoldRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId,
            @Positive Integer ttlSeconds) {
    }

    @Schema(description = "Capture of a hold (at most the held amount; the rest goes back to the wallet).")
    public record CaptureRequest(@NotNull MoneyAmount amount) {
    }

    @Schema(description = "Refund of (part of) a CONSUME or HOLD_CAPTURE journal.")
    public record RefundRequest(
            @NotBlank @Size(max = MAX_ID) String originalJournalId,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "PaymentService records a verified credit purchase.")
    public record PurchaseRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String paymentId) {
    }

    @Schema(description = "App backend links a customer to an agent (idempotent).")
    public record AgentLinkRequest(
            @NotBlank @Size(max = MAX_ID) String customerUserId,
            @NotBlank @Size(max = MAX_ID) String agentUserId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotBlank String source) {
    }

    @Schema(description = "App backend reports a customer activation (no wallet commission; kept for old callers).")
    public record ActivationRequest(
            @NotBlank @Size(max = MAX_ID) String customerUserId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId) {
    }

    @Schema(description = "A manager shares credits from their own wallet with people on their team, equally or in "
            + "different amounts. Every recipient must report to the caller; one journal, all or nothing.")
    public record TeamDistributionRequest(
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @Size(max = MAX_TEXT) String note,
            @jakarta.validation.constraints.NotEmpty @Size(max = 100) @jakarta.validation.Valid
            java.util.List<TeamDistributionItem> items) {
    }

    @Schema(description = "One person on the team and the amount they receive.")
    public record TeamDistributionItem(
            @NotBlank @Size(max = MAX_ID) String recipientUserId,
            @NotNull MoneyAmount amount) {
    }

    @Schema(description = "App backend records money a staff member collected offline (OFFLINE_COLLECTION), or that the "
            + "organization confirmed receiving it (OFFLINE_SETTLEMENT). Tracks money, not wallet credits.")
    public record OfflineCashRequest(
            @NotBlank @Size(max = MAX_ID) String collectorUserId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @NotNull MoneyAmount amount,
            @Size(max = MAX_TEXT) String note,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) @Schema(example = "MATRIMONY_ONBOARDING_FEE") String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId) {
    }

    @Schema(description = "A finished ride paid from the rider's wallet (RIDE_SETTLEMENT). payeeToEarnings pays the driver into their payout earnings instead of their wallet.")
    public record RideSettlementRequest(
            @NotBlank @Size(max = MAX_ID) String payerUserId,
            @NotBlank @Size(max = MAX_ID) String payeeUserId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotNull MoneyAmount amount,
            @NotNull MoneyAmount platformFee,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) @Schema(example = "RIDE") String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId,
            @Size(max = MAX_TEXT) String description,
            Boolean payeeToEarnings) {
    }

    public record ServiceGrantRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_TEXT) String reason,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) @Schema(example = "MATRIMONY_REFERRAL") String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId) {
    }

    @Schema(description = "A system carries a user's old balance over (OPENING_BALANCE journal initiated by SERVICE).")
    public record OpeningBalanceRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) @Schema(example = "PAYMENT_SERVICE") String sourceSystem,
            @NotBlank @Size(max = MAX_REFERENCE_ID) @Schema(description = "The source system's own id of the balance "
                    + "(for example the payment wallet account id)") String sourceRef) {
    }

    @Schema(description = "One recipient's share of a franchise event.")
    public record FranchiseShareRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = 30) @Schema(example = "OWNER") String party,
            @NotNull MoneyAmount amount,
            @Size(max = MAX_ID) @Schema(description = "Optional: the franchise plan that produced the share") String planId,
            @jakarta.validation.constraints.PositiveOrZero @Schema(description = "Optional: the version of that plan") Integer planVersion) {
    }

    @Schema(description = "The shares of one franchise business event credited to the people they belong to (FRANCHISE_COMMISSION).")
    public record FranchiseCommissionRequest(
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "PASUPU_KUMKUMA_MATRIMONY_APP") String appCode,
            @NotBlank @Size(max = MAX_ID) String franchiseId,
            @NotBlank @Size(max = MAX_REFERENCE_ID) @Schema(description = "The franchise ledger's event id; one credit per event") String eventId,
            @NotEmpty @Size(max = 20) java.util.List<@jakarta.validation.Valid FranchiseShareRequest> shares) {
    }

    @Schema(description = "A refund of a payment taken outside the wallet is credited to the wallet (REFUND_CREDIT).")
    public record RefundCreditRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String paymentId,
            @NotBlank @Size(max = MAX_REFERENCE_ID) @Schema(description = "The refund id of the payment system; one "
                    + "credit per refund id") String refundId) {
    }

    @Schema(description = "An agent's share of their franchise's wallet allocation, credited when they join (FRANCHISE_AGENT_ALLOCATION).")
    public record FranchiseAgentAllocationRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String franchiseId,
            @NotBlank @Size(max = MAX_REFERENCE_ID) @Schema(description = "The agent's franchise membership id; one allocation per membership") String memberId,
            @NotNull MoneyAmount amount) {
    }

    @Schema(description = "A service debits, credits or tops up a partner or franchise agent float.")
    public record PartnerFloatMoveRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) @Schema(description = "What it is for, e.g. FRANCHISE_SALE") String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) @Schema(description = "Id of the sale, fee or event it is for") String referenceId,
            @Size(max = MAX_TEXT) String description) {
    }

    @Schema(description = "A service settles a partner float; direction is the float's side: DEBIT draws it down, CREDIT builds it up.")
    public record PartnerFloatSettlementRequest(
            @NotBlank @Size(max = MAX_ID) String userId,
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Pattern(regexp = "^(CREDIT|DEBIT)$", message = "must be CREDIT or DEBIT") String direction,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) String referenceType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String referenceId,
            @Size(max = MAX_TEXT) String description) {
    }

    @Schema(description = "An admin settles a partner float, with a reason.")
    public record AdminPartnerSettlementRequest(
            @NotBlank @Size(max = MAX_APP_CODE) String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Pattern(regexp = "^(CREDIT|DEBIT)$", message = "must be CREDIT or DEBIT") String direction,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "An admin sets the minimum-balance alert threshold of a partner float; a null threshold clears it.")
    public record AlertThresholdRequest(
            MoneyAmount threshold,
            @NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "A finished cash or gateway ride booked to the driver's earnings and dues, once per ride.")
    public record RideSaleRequest(
            @NotBlank @Size(max = MAX_ID) String driverUserId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String rideId,
            @NotNull MoneyAmount fare,
            @NotNull MoneyAmount platformFee,
            @NotNull @Schema(example = "CASH") WalletCommands.RidePayment payment) {
    }

    @Schema(description = "A platform-funded credit to a driver's earnings for a promotion (reference DRIVER_SUBSCRIPTION_CASHBACK), "
            + "once per eventId.")
    public record PromotionCreditRequest(
            @NotBlank @Size(max = MAX_ID) String driverUserId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_ID) @Schema(example = "DRIVER_SUBSCRIPTION_CASHBACK") String reference,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String eventId) {
    }

    @Schema(description = "A driver payout sent to the bank, or returned by it, once per payout id.")
    public record DriverPayoutRequest(
            @NotBlank @Size(max = MAX_ID) String driverUserId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE_RIDER_APP") String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String payoutId) {
    }

    @Schema(description = "One share of a sale. v1: party (the role) and userId (the person, empty when only the role is known). "
            + "v2: partyType (USER, AGENT, FRANCHISE, PROVIDER, PLATFORM, TAX, CUSTOMER_POOL) and partyId, party optional. "
            + "A USER share is spendable credits, an AGENT or FRANCHISE share payable earnings.")
    public record SaleShareRequest(
            @Schema(example = "OWNER") WalletCommands.SaleParty party,
            @Size(max = MAX_ID) String userId,
            @NotNull MoneyAmount amount,
            @Schema(example = "FRANCHISE") WalletCommands.SharePartyType partyType,
            @Size(max = MAX_ID) String partyId) {

        /** @return the command: v2 when a partyType is given (partyId, else userId, is its id), else v1 */
        public WalletCommands.SaleShare toCommand(java.math.BigDecimal value) {
            if (partyType == null) {
                return new WalletCommands.SaleShare(party, userId, value);
            }
            return new WalletCommands.SaleShare(party, partyType, partyId != null ? partyId : userId, value);
        }
    }

    @Schema(description = "One sale of any request type with every party's share (SALE journal), once per event id.")
    public record SaleRequest(
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @NotBlank @Size(max = MAX_REFERENCE_TYPE) @Schema(example = "MARRIAGE_CONFIRMED") String requestType,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String eventId,
            @NotNull MoneyAmount gross,
            @NotNull @Schema(example = "GATEWAY") WalletCommands.SaleSource source,
            @Size(max = MAX_ID) String payerUserId,
            @NotEmpty @Size(max = 16) java.util.List<@Valid SaleShareRequest> shares,
            @Size(max = MAX_REFERENCE_TYPE) @Schema(example = "RIDE_COMPLETED") String eventType,
            @Pattern(regexp = SALE_CHANNEL_PATTERN, message = SALE_CHANNEL_MESSAGE)
            @Schema(description = "How a CASH sale reached the provider: CASH, or UPI paid to the provider's own UPI id. Kept in the "
                    + "journal metadata only.", example = "UPI") String channel) {

        /** A sale without a collection channel. */
        public SaleRequest(String appCode, String requestType, String eventId, MoneyAmount gross, WalletCommands.SaleSource source,
                           String payerUserId, java.util.List<SaleShareRequest> shares, String eventType) {
            this(appCode, requestType, eventId, gross, source, payerUserId, shares, eventType, null);
        }
    }

    @Schema(description = "Why a pending sale is cancelled (its money will never arrive).")
    public record SaleCancelRequest(@NotBlank @Size(max = MAX_TEXT) String reason) {
    }

    @Schema(description = "All or part of a booked sale given back after a refund (SALE_REFUND), once per refund event id.")
    public record SaleRefundRequest(
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String saleEventId,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String refundEventId,
            @NotNull MoneyAmount amount,
            @NotEmpty @Size(max = 16) java.util.List<@Valid SaleShareRequest> shares) {
    }

    @Schema(description = "Cash an agent collected for sales handed over to the organization (OFFLINE_SALE_HANDOVER).")
    public record OfflineHandoverRequest(
            @NotBlank @Size(max = MAX_ID) String collectorUserId,
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "MATRIMONY") String appCode,
            @NotNull MoneyAmount amount,
            @NotBlank @Size(max = MAX_REFERENCE_ID) String reference,
            @Size(max = MAX_TEXT) String note) {
    }

    @Schema(description = "The event ids whose SALE journals to read back (at most 100).")
    public record SaleLookupRequest(@NotEmpty @Size(max = 100) java.util.List<@NotBlank @Size(max = MAX_REFERENCE_ID) String> eventIds) {
    }

    @Schema(description = "One batch of the one-time move of drivers' unspent ride earnings into their payout balance.")
    public record EarningsTransferRequest(
            @NotBlank @Size(max = 64) @Schema(example = "2026-11-10-go-live") String runId,
            @Positive Integer limit) {
    }

    @Schema(description = "A payout of settled earnings to the bank. The app names whose payout clearing account it goes through.")
    public record PayoutRequest(
            @NotBlank @Size(max = MAX_APP_CODE) @Schema(example = "BESTRIDE") String appCode,
            @NotNull MoneyAmount amount,
            @Size(max = MAX_TEXT) String note) {
    }

    @Schema(description = "The bank confirmed the payout.")
    public record PayoutPaidRequest(@NotBlank @Size(max = MAX_REFERENCE_ID) String bankReference) {
    }

    @Schema(description = "Why a payout was returned by the bank, or rejected before it was approved.")
    public record PayoutReasonRequest(@NotBlank @Size(max = MAX_TEXT) String reason) {
    }
}
