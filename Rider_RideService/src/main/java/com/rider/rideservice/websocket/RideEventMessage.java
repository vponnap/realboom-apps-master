package com.rider.rideservice.websocket;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload broadcast on /topic/rides/{rideId}. See README "WebSocket contract" and docs/RIDE_FLOW_FIXES_2026-11.md
 * section 3: frames use the same {@code event} names as the NMS pushes and carry the same fields plus {@code status}.
 * Optional fields are omitted when null.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideEventMessage {
    @JsonPropertyDescription("e.g. DRIVER_ASSIGNED, DRIVER_NEARBY, DRIVER_ARRIVED, WAITING_CHARGE_STARTED, RIDE_STARTED, RIDE_COMPLETED, PAYMENT_PENDING, PAYMENT_COMPLETED, PAYMENT_FAILED, RIDE_CLOSED, RIDE_CANCELLED, NO_DRIVER, EARLY_DROP_REQUESTED, EARLY_DROP_ACCEPTED, EARLY_DROP_DECLINED, EARLY_DROP_AUTO_ACCEPTED, EARLY_DROP_AUTO_DECLINED, RIDE_DISPUTE_OPENED, RIDE_DISPUTE_RESOLVED.")
    private String event;
    @JsonPropertyDescription("Ride this event belongs to.")
    private String rideId;
    @JsonPropertyDescription("The ride's RideStatus name after this event.")
    private String status;
    @JsonPropertyDescription("Free-text detail, currently only populated for RIDE_CANCELLED (the cancellation reason).")
    private String message;
    @JsonPropertyDescription("Fare charged: RIDE_COMPLETED, PAYMENT_PENDING, PAYMENT_COMPLETED, RIDE_CLOSED and the dispute frames; on EARLY_DROP_REQUESTED the estimate the customer would pay.")
    private Money finalFare;
    @JsonPropertyDescription("Payment status (PENDING, COMPLETED, FAILED) on PAYMENT_COMPLETED, PAYMENT_FAILED and RIDE_CLOSED; omitted on other events.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String paymentStatus;
    @JsonPropertyDescription("Upper-case payment method (CASH, WALLET, UPI ...) on PAYMENT_PENDING, PAYMENT_COMPLETED, PAYMENT_FAILED and RIDE_CLOSED.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String paymentMethod;
    @JsonPropertyDescription("PAYMENT_COMPLETED of a cash ride only: how the driver collected the fare (CASH, or UPI to the driver's own UPI id).")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String collectedVia;
    @JsonPropertyDescription("EARLY_DROP_REQUESTED only: when the request is decided automatically if the customer does not answer.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Instant earlyDropExpiresAt;
    @JsonPropertyDescription("EARLY_DROP_REQUESTED only: latitude of the point where the driver wants to end the trip (null when no position was usable).")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Double dropLat;
    @JsonPropertyDescription("EARLY_DROP_REQUESTED only: longitude of that point.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Double dropLng;
    @JsonPropertyDescription("DRIVER_NEARBY only: the driver's distance to the pickup point, in meters.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer distanceMeters;
    @JsonPropertyDescription("DRIVER_NEARBY only: the driver's display name, when known.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String driverName;
    @JsonPropertyDescription("DRIVER_NEARBY only: the vehicle's registration number, when known.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String vehicleNumber;
    @JsonPropertyDescription("DRIVER_ARRIVED (status DRIVER_AT_PICKUP): when the driver arrived; the waiting timer starts here.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Instant arrivedAtPickupAt;
    @JsonPropertyDescription("DRIVER_ARRIVED: free waiting minutes before the waiting charge starts.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer freeWaitingMinutes;
    @JsonPropertyDescription("DRIVER_ARRIVED and WAITING_CHARGE_STARTED: charge per started minute after the free minutes.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal waitingChargePerMin;
    @JsonPropertyDescription("RIDE_STARTED: charged waiting minutes.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer waitingMinutes;
    @JsonPropertyDescription("RIDE_STARTED and PAYMENT_PENDING: waiting charge, already included in the fare.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Money waitingCharge;
    @JsonPropertyDescription("RIDE_DISPUTE_OPENED and RIDE_DISPUTE_RESOLVED: the ride's dispute status.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String disputeStatus;
    @JsonPropertyDescription("RIDE_DISPUTE_OPENED: why the dispute was opened (EARLY_DROP_TIMEOUT, EARLY_DROP_DISPUTED_BY_CALL, COMPLETED_WITH_OVERRIDE).")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String reason;
    @JsonPropertyDescription("RIDE_DISPUTE_RESOLVED: ACCEPT, ADJUST or REFUND.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String resolution;
}
