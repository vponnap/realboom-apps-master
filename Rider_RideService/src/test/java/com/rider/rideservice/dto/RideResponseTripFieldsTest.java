package com.rider.rideservice.dto;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.model.PaymentMethods;
import com.rider.rideservice.model.RideStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** RideResponse: upper-case payment method whatever was stored, and the section 7.3 trip fields. */
class RideResponseTripFieldsTest {

    @Test
    void paymentMethod_isAlwaysPresentAndUpperCase_whileTheStoredValueIsLeftAlone() {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").status(RideStatus.CLOSED).paymentMethod("Cash").build();

        assertThat(RideResponse.from(ride).paymentMethod()).isEqualTo("CASH");
        assertThat(ride.getPaymentMethod()).isEqualTo("Cash");
        ride.setPaymentMethod(" upi ");
        assertThat(RideResponse.from(ride).paymentMethod()).isEqualTo("UPI");
        ride.setPaymentMethod(null);
        assertThat(RideResponse.from(ride).paymentMethod()).isEqualTo("CASH");
        assertThat(PaymentMethods.display("")).isEqualTo(PaymentMethods.DEFAULT_DISPLAY);
    }

    @Test
    void theEarlyDropAndLocationFieldsAreMapped() {
        Instant at = Instant.parse("2026-11-04T10:00:00Z");
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").status(RideStatus.EARLY_DROP_REQUESTED)
                .earlyDropRequestedAt(at).earlyDropExpiresAt(at.plusSeconds(60)).actualDropLat(1.5).actualDropLng(2.5)
                .arrivalDistanceMeters(40).completionDistanceMeters(900).locationOverrideReason("GPS_UNAVAILABLE").build();

        RideResponse r = RideResponse.from(ride);

        assertThat(r.status()).isEqualTo("EARLY_DROP_REQUESTED");
        assertThat(r.earlyDropRequestedAt()).isEqualTo(at);
        assertThat(r.earlyDropExpiresAt()).isEqualTo(at.plusSeconds(60));
        assertThat(r.actualDropLat()).isEqualTo(1.5);
        assertThat(r.actualDropLng()).isEqualTo(2.5);
        assertThat(r.arrivalDistanceMeters()).isEqualTo(40);
        assertThat(r.completionDistanceMeters()).isEqualTo(900);
        assertThat(r.locationOverrideReason()).isEqualTo("GPS_UNAVAILABLE");
    }

    @Test
    void timeoutAction_parsesLeniently_withEscalateAsDefault() {
        assertThat(EarlyDropTimeoutAction.parse("reject")).isEqualTo(EarlyDropTimeoutAction.REJECT);
        assertThat(EarlyDropTimeoutAction.parse(" ACCEPT ")).isEqualTo(EarlyDropTimeoutAction.ACCEPT);
        assertThat(EarlyDropTimeoutAction.parse(null)).isEqualTo(EarlyDropTimeoutAction.ESCALATE);
        assertThat(EarlyDropTimeoutAction.parse("later")).isEqualTo(EarlyDropTimeoutAction.ESCALATE);
    }
}
