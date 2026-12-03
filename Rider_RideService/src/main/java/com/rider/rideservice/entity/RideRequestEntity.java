package com.rider.rideservice.entity;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.Money;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * JPA entity backing the `ride_requests` table — the source-of-truth record this
 * microservice owns. Field layout ported faithfully from the monolith's
 * booking.model.RideRequest / booking.persistence.jpa.RideRequestEntity, trimmed to
 * what the Ride microservice itself needs (fare formula, driver profile, and GPS
 * live-tracking data are NOT stored here — those live in Pricing/Driver/Location).
 * <p>
 * {@link DynamicUpdate}: a save writes only the columns it changed, so a ride loaded before a conditional marker update
 * (driver nearby, waiting charge started, confirmation call; see {@code RideRequestRepository}) never writes the marker
 * back to null, and the marker updates need no version bump that would fail a concurrent lifecycle save.
 */
@Entity
@EntityListeners(AmountCurrencyEntityListener.class)
@DynamicUpdate
@Table(name = "ride_requests")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideRequestEntity {

    @JsonPropertyDescription("UUID string, assigned client-side by RideService at creation — never DB-generated.")
    @Id
    private String id;

    @JsonPropertyDescription("JPA optimistic-locking version — see RideLockService javadoc for why a Redis lock guards the write path too.")
    @Version
    private Long version;

    @JsonPropertyDescription("Id of the customer who requested this ride.")
    @Column(name = "customer_id")
    private String customerId;

    @JsonPropertyDescription("Id of the assigned driver; null until assign-driver fires.")
    @Column(name = "driver_id")
    private String driverId;

    @JsonPropertyDescription("Human-readable pickup location, shown to both rider and driver.")
    @Column(name = "pickup_address")
    private String pickupAddress;

    @JsonPropertyDescription("Human-readable drop location.")
    @Column(name = "drop_address")
    private String dropAddress;

    @JsonPropertyDescription("Pickup point latitude.")
    @Column(name = "pickup_lat")
    private Double pickupLat;

    @JsonPropertyDescription("Pickup point longitude.")
    @Column(name = "pickup_lng")
    private Double pickupLng;

    @JsonPropertyDescription("Drop point latitude.")
    @Column(name = "drop_lat")
    private Double dropLat;

    @JsonPropertyDescription("Drop point longitude.")
    @Column(name = "drop_lng")
    private Double dropLng;

    @JsonPropertyDescription("Route distance resolved via Location service at creation time; null if that lookup degraded.")
    @Column(name = "distance_km")
    private Double distanceKm;

    @Column(name = "vehicle_type")
    private String vehicleType;

    @JsonPropertyDescription("Fare estimate returned by PricingService at request time.")
    @Column(name = "estimated_fare", precision = 14, scale = 2)
    private BigDecimal estimatedFare;

    @JsonPropertyDescription("Final fare after ride completion (set by Payment/Pricing reconciliation).")
    @Column(name = "final_fare", precision = 14, scale = 2)
    private BigDecimal finalFare;

    @JsonPropertyDescription("Promo code applied at booking time, if any.")
    @Column(name = "promo_code")
    private String promoCode;

    @JsonPropertyDescription("Discount amount resulting from promoCode, if any.")
    @Column(name = "discount_amount", precision = 14, scale = 2)
    private BigDecimal discountAmount;

    @JsonPropertyDescription("Rider-facing pickup code, (re)generated on every driver assignment — see RideService.assignDriver.")
    @Column(name = "otp")
    private String otp;

    @JsonPropertyDescription("Whether the driver app has successfully verified otp for the current assignment.")
    @Default
    @Column(name = "otp_verified", nullable = false)
    private Boolean otpVerified = false;

    @JsonPropertyDescription("Consecutive wrong start-ride OTP attempts for the current assignment; reset on success or after the lockout expires.")
    @Default
    @Column(name = "otp_failed_attempts", nullable = false)
    private Integer otpFailedAttempts = 0;

    @JsonPropertyDescription("While in the future, start-ride is refused because too many wrong OTPs were entered.")
    @Column(name = "otp_locked_until")
    private LocalDateTime otpLockedUntil;

    @JsonPropertyDescription("When the pre-pickup reminder for a scheduled ride was queued; null until sent, cleared on reschedule.")
    @Column(name = "scheduled_reminder_sent_at")
    private LocalDateTime scheduledReminderSentAt;

    @JsonPropertyDescription("Current lifecycle state — every transition is validated against RideStateMachine.")
    @Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private RideStatus status = RideStatus.CREATED;

    @JsonPropertyDescription("Payment method selected for this ride, e.g. Cash.")
    @Default
    @Column(name = "payment_method", nullable = false)
    private String paymentMethod = "Cash";

    @JsonPropertyDescription("Payment outcome for this ride's fare — PENDING | COMPLETED | FAILED.")
    @Default
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false)
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;

    @JsonPropertyDescription("Id assigned by the Payment service once a payment is initiated for this ride.")
    @Column(name = "payment_id")
    private String paymentId;

    @JsonPropertyDescription("Drivers who declined this ride — excluded from re-broadcasts.")
    @Default
    @ElementCollection
    @CollectionTable(name = "ride_declined_driver_ids", joinColumns = @JoinColumn(name = "ride_id"))
    @Column(name = "driver_id")
    private List<String> declinedByDriverIds = new ArrayList<>();

    @JsonPropertyDescription("Every driver in the current dispatch offer batch.")
    @Default
    @ElementCollection
    @CollectionTable(name = "ride_current_offered_driver_ids", joinColumns = @JoinColumn(name = "ride_id"))
    @Column(name = "driver_id")
    private List<String> currentOfferedDriverIds = new ArrayList<>();

    @JsonPropertyDescription("Expiry of the current dispatch offer batch — reserved for a future offer-timeout flow; not currently read.")
    @Column(name = "current_offer_expires_at")
    private LocalDateTime currentOfferExpiresAt;

    @JsonPropertyDescription("Wallet rides only: the settlement job leaves the ride alone until then, after a failed try. Null means due now.")
    @Column(name = "next_settlement_at")
    private LocalDateTime nextSettlementAt;

    @JsonPropertyDescription("Wallet rides only: failed settlement tries so far, which sets the next backoff. Null means none.")
    @Column(name = "settlement_attempts")
    private Integer settlementAttempts;

    @JsonPropertyDescription("When this ride record was created.")
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @JsonPropertyDescription("When the current driver search started (service clock); the no-driver timeout counts from it. Null for rides from before it was stored.")
    @Column(name = "search_started_at")
    private LocalDateTime searchStartedAt;

    @JsonPropertyDescription("Non-null only for scheduled rides; null means ride-now.")
    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @JsonPropertyDescription("Free-text notes supplied by the customer at booking time.")
    @Column(name = "notes")
    private String notes;

    @JsonPropertyDescription("Rail-integration field ported from the monolith; not populated by any current flow in this microservice.")
    private String pnrNumber;
    @JsonPropertyDescription("Rail-integration field ported from the monolith; not populated by any current flow in this microservice.")
    private String trainNumber;
    @JsonPropertyDescription("Rail-integration field ported from the monolith; not populated by any current flow in this microservice.")
    private String arrivalStation;

    @JsonPropertyDescription("Ride preferences selected at booking time, e.g. [\"AC\", \"Quiet ride\"].")
    @Default
    @ElementCollection
    @CollectionTable(name = "ride_preferences", joinColumns = @JoinColumn(name = "ride_id"))
    @Column(name = "preference")
    private List<String> ridePreferences = new ArrayList<>();

    @JsonPropertyDescription("Reason supplied for cancellation, if the ride was cancelled.")
    @Column(name = "cancellation_reason")
    private String cancellationReason;

    @JsonPropertyDescription("CUSTOMER | DRIVER | SYSTEM — who cancelled the ride.")
    @Column(name = "cancelled_by")
    private String cancelledBy;

    @JsonPropertyDescription("Fee charged when cancelling during DRIVER_ARRIVING per HLD §3.2 cancellation policy.")
    @Column(name = "cancellation_fee", precision = 14, scale = 2)
    private BigDecimal cancellationFee;

    @JsonPropertyDescription("Organization (tenant) this ride belongs to; null for records created before organizations existed.")
    @Column(name = "tenant_id")
    private String tenantId;

    @JsonPropertyDescription("Code of the operating city the pickup point is in, resolved at booking; null when the point is in no city or the city could not be resolved.")
    @Column(name = "city_code", length = 20)
    private String cityCode;

    @JsonPropertyDescription("Who operates the ride, fixed at booking: ORGANIZATION (the organization runs it) or FRANCHISE (the franchise covering the pickup city); null for older rides or when not decided.")
    @Column(name = "operator_type", length = 20)
    private String operatorType;

    @JsonPropertyDescription("Id of the operator: the organization id for ORGANIZATION, the franchise id for FRANCHISE; null with operatorType.")
    @Column(name = "operator_id", length = 64)
    private String operatorId;

    @JsonPropertyDescription("The platform's fee of the completed ride, fixed once (V16); null until fixed.")
    @Column(name = "platform_fee", precision = 14, scale = 2)
    private BigDecimal platformFee;

    @JsonPropertyDescription("The driver's share of the completed ride's fare, fixed once with platformFee; null until fixed.")
    @Column(name = "driver_share", precision = 14, scale = 2)
    private BigDecimal driverShare;

    @JsonPropertyDescription("The commission plan that decided the split; null for a free ride or a split fixed by the retired fixed fee.")
    @Column(name = "fee_plan_id", length = 64)
    private String feePlanId;

    @JsonPropertyDescription("Version of feePlanId.")
    @Column(name = "fee_plan_version")
    private Integer feePlanVersion;

    @JsonPropertyDescription("When the split was fixed.")
    @Column(name = "fee_fixed_at")
    private LocalDateTime feeFixedAt;

    @JsonPropertyDescription("When the sale was booked to the commission ledger (Rider_FranchiseService); null until then.")
    @Column(name = "sale_posted_at")
    private LocalDateTime salePostedAt;

    @JsonPropertyDescription("Failed tries to book the sale to the ledger, which sets the next backoff. Null means none.")
    @Column(name = "sale_post_attempts")
    private Integer salePostAttempts;

    @JsonPropertyDescription("The ledger posting job leaves the ride alone until then, after a failed try. Null means due now.")
    @Column(name = "next_sale_post_at")
    private LocalDateTime nextSalePostAt;

    @JsonPropertyDescription("How the driver collected a cash or UPI ride's fare directly: CASH, or UPI (paid to the driver's own UPI id); null for wallet and gateway rides.")
    @Column(name = "collection_channel", length = 8)
    private String collectionChannel;

    @JsonPropertyDescription("When the direct collection was recorded as a payment in Rider_PaymentService; null until then.")
    @Column(name = "collection_recorded_at")
    private LocalDateTime collectionRecordedAt;

    @JsonPropertyDescription("Failed tries to record the direct collection in Rider_PaymentService, which set the next backoff. Null means none.")
    @Column(name = "collection_record_attempts")
    private Integer collectionRecordAttempts;

    @JsonPropertyDescription("The collection recording job leaves the ride alone until then, after a failed try. Null means due now.")
    @Column(name = "next_collection_record_at")
    private LocalDateTime nextCollectionRecordAt;

    @JsonPropertyDescription("Long-pickup fee of the current driver assignment, already included in estimatedFare; null when none applies.")
    @Column(name = "long_pickup_fee", precision = 12, scale = 2)
    private BigDecimal longPickupFee;

    @JsonPropertyDescription("Driver's distance to the pickup point, in meters, when the arrival was recorded; null when no position was usable.")
    @Column(name = "arrival_distance_meters")
    private Integer arrivalDistanceMeters;

    @JsonPropertyDescription("Driver's distance to the drop point, in meters, when completion or an early drop was requested; null when no position was usable.")
    @Column(name = "completion_distance_meters")
    private Integer completionDistanceMeters;

    @JsonPropertyDescription("Where the trip actually ended (or the early drop was requested); null when no position was usable.")
    @Column(name = "actual_drop_lat")
    private Double actualDropLat;

    @JsonPropertyDescription("Where the trip actually ended (or the early drop was requested); null when no position was usable.")
    @Column(name = "actual_drop_lng")
    private Double actualDropLng;

    @JsonPropertyDescription("Reason the driver gave for proceeding without a usable position (GPS_UNAVAILABLE, PICKUP_PIN_WRONG, DROP_PIN_WRONG, OTHER); null when no override was used.")
    @Column(name = "location_override_reason", length = 32)
    private String locationOverrideReason;

    @JsonPropertyDescription("When the driver asked to end the trip early; null when no early drop is pending.")
    @Column(name = "early_drop_requested_at")
    private Instant earlyDropRequestedAt;

    @JsonPropertyDescription("When a pending early drop is decided automatically (ride.earlyDrop.timeoutAction); null when none is pending.")
    @Column(name = "early_drop_expires_at")
    private Instant earlyDropExpiresAt;

    // ---- waiting at pickup (V18) ----

    @JsonPropertyDescription("When the driver marked arrival at the pickup point; the waiting timer starts here. Null before arrival.")
    @Column(name = "arrived_at_pickup_at")
    private Instant arrivedAtPickupAt;

    @JsonPropertyDescription("Free waiting minutes of the ride's city (ride.waiting.freeMinutes) fixed at arrival.")
    @Column(name = "free_waiting_minutes")
    private Integer freeWaitingMinutes;

    @JsonPropertyDescription("Waiting charge per started minute after the free minutes, snapshotted from Pricing at arrival (0 when Pricing could not answer).")
    @Column(name = "waiting_charge_per_min", precision = 12, scale = 4)
    private BigDecimal waitingChargePerMin;

    @JsonPropertyDescription("Charged waiting minutes, fixed when the trip starts; null before the start.")
    @Column(name = "waiting_minutes")
    private Integer waitingMinutes;

    @JsonPropertyDescription("Waiting charge fixed when the trip starts and already included in estimatedFare (like longPickupFee); null before the start.")
    @Column(name = "waiting_charge", precision = 12, scale = 2)
    private BigDecimal waitingCharge;

    // ---- once-per-ride notification markers (V18), written only by conditional updates ----

    @JsonPropertyDescription("When the customer was told the driver is nearby (DRIVER_NEARBY, once per ride); null until then.")
    @Column(name = "driver_nearby_notified_at")
    private Instant driverNearbyNotifiedAt;

    @JsonPropertyDescription("When the customer was told the waiting charge started (WAITING_CHARGE_STARTED, once per ride); null until then.")
    @Column(name = "waiting_charge_started_notified_at")
    private Instant waitingChargeStartedNotifiedAt;

    @JsonPropertyDescription("When the automated early-drop confirmation call was requested (EARLY_DROP_CONFIRM_CALL, once per request); null when none.")
    @Column(name = "early_drop_voice_call_at")
    private Instant earlyDropVoiceCallAt;

    // ---- dispute (V18) ----

    @JsonPropertyDescription("OPEN, RESOLVED_ACCEPTED, RESOLVED_ADJUSTED or RESOLVED_REFUNDED; null when the ride has no dispute.")
    @Enumerated(EnumType.STRING)
    @Column(name = "dispute_status", length = 32)
    private DisputeStatus disputeStatus;

    @JsonPropertyDescription("EARLY_DROP_TIMEOUT, EARLY_DROP_DISPUTED_BY_CALL or COMPLETED_WITH_OVERRIDE; null when the ride has no dispute.")
    @Enumerated(EnumType.STRING)
    @Column(name = "dispute_reason", length = 64)
    private DisputeReason disputeReason;

    @JsonPropertyDescription("When the dispute was opened.")
    @Column(name = "dispute_opened_at")
    private Instant disputeOpenedAt;

    @JsonPropertyDescription("When operations resolved the dispute.")
    @Column(name = "dispute_resolved_at")
    private Instant disputeResolvedAt;

    @JsonPropertyDescription("User id of the staff member who resolved the dispute.")
    @Column(name = "dispute_resolved_by", length = 64)
    private String disputeResolvedBy;

    @JsonPropertyDescription("Note operations wrote when resolving the dispute.")
    @Column(name = "dispute_note", length = 500)
    private String disputeNote;

    // ---- currency of each amount (V20): set exactly when the amount is set, see recordAmountsIn ----

    @JsonPropertyDescription("Currency (ISO 4217) of estimatedFare; null when estimatedFare is null.")
    @Column(name = "estimated_fare_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String estimatedFareCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of finalFare; null when finalFare is null.")
    @Column(name = "final_fare_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String finalFareCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of discountAmount; null when discountAmount is null.")
    @Column(name = "discount_amount_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String discountAmountCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of cancellationFee; null when cancellationFee is null.")
    @Column(name = "cancellation_fee_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String cancellationFeeCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of longPickupFee; null when longPickupFee is null.")
    @Column(name = "long_pickup_fee_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String longPickupFeeCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of platformFee; null when platformFee is null.")
    @Column(name = "platform_fee_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String platformFeeCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of driverShare; null when driverShare is null.")
    @Column(name = "driver_share_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String driverShareCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of waitingChargePerMin; null when waitingChargePerMin is null.")
    @Column(name = "waiting_charge_per_min_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String waitingChargePerMinCurrency;

    @JsonPropertyDescription("Currency (ISO 4217) of waitingCharge; null when waitingCharge is null.")
    @Column(name = "waiting_charge_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String waitingChargeCurrency;

    /**
     * Records every amount of the ride in the ride's currency: the one the ride is already recorded in (its first stored
     * amount currency), else {@code defaultCurrency}. An amount that is not set gets no currency.
     */
    public void recordAmountsIn(String defaultCurrency) {
        String currency = currency(defaultCurrency);
        estimatedFareCurrency = Money.currencyOf(estimatedFare, currency);
        finalFareCurrency = Money.currencyOf(finalFare, currency);
        discountAmountCurrency = Money.currencyOf(discountAmount, currency);
        cancellationFeeCurrency = Money.currencyOf(cancellationFee, currency);
        longPickupFeeCurrency = Money.currencyOf(longPickupFee, currency);
        platformFeeCurrency = Money.currencyOf(platformFee, currency);
        driverShareCurrency = Money.currencyOf(driverShare, currency);
        waitingChargePerMinCurrency = Money.currencyOf(waitingChargePerMin, currency);
        waitingChargeCurrency = Money.currencyOf(waitingCharge, currency);
    }

    /**
     * {@code amount} as {@code {code, value}} in the ride's currency (the one it is recorded in; {@link Money#DEFAULT_CURRENCY}
     * for a ride not saved yet); null when there is no amount. Used where a ride's amounts leave the service (API, events).
     */
    public Money money(BigDecimal amount) {
        return Money.ofNullable(amount, currency(Money.DEFAULT_CURRENCY));
    }

    /** The currency the ride's amounts are recorded in, else {@code defaultCurrency}. */
    public String currency(String defaultCurrency) {
        return Stream.of(estimatedFareCurrency, finalFareCurrency, discountAmountCurrency,
                        cancellationFeeCurrency, longPickupFeeCurrency, platformFeeCurrency, driverShareCurrency,
                        waitingChargePerMinCurrency, waitingChargeCurrency)
                .filter(Objects::nonNull).findFirst().orElse(defaultCurrency);
    }
}
