package com.rider.rideservice.trip;

import com.rider.rideservice.config.TripLocationSettings;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

/** Every arrival/completion rule of contract section 7.2. */
class TripLocationRulesTest {

    private static final double PICK_LAT = 12.9716;
    private static final double PICK_LNG = 77.5946;
    /** About 1.1 km north of the pickup point. */
    private static final double FAR_LAT = 12.9816;

    private static TripLocationSettings settings(boolean enforce, boolean overrideAllowed) {
        return new TripLocationSettings(500, 300, enforce, 60, overrideAllowed);
    }

    private static ResolvedPosition at(double lat, double lng) {
        return new ResolvedPosition(lat, lng, PositionSource.LOCATION, 5L);
    }

    @Test
    void arrival_tooFarWhileEnforced_isRefusedWith422AndTheDistance() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.PICKUP, at(FAR_LAT, PICK_LNG),
                PICK_LAT, PICK_LNG, settings(true, true), LocationOverrideReason.PICKUP_PIN_WRONG);

        assertThat(r.refused()).isTrue();
        assertThat(r.refusal().getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(r.refusal().getErrorCode()).isEqualTo(RideErrorCodes.RIDE_NOT_AT_PICKUP);
        assertThat(r.refusal().getDistanceMeters()).isBetween(1100, 1120);
        assertThat(r.refusal().getRadiusMeters()).isEqualTo(500);
        assertThat(r.overridden()).as("a known position always wins over a reason").isFalse();
    }

    @Test
    void arrival_tooFarWithEnforcementOff_proceedsAndKeepsTheDistance() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.PICKUP, at(FAR_LAT, PICK_LNG),
                PICK_LAT, PICK_LNG, settings(false, true), null);

        assertThat(r.refused()).isFalse();
        assertThat(r.distanceMeters()).isBetween(1100, 1120);
        assertThat(r.radiusMeters()).isEqualTo(500);
    }

    @Test
    void arrival_insideTheRadius_proceeds() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.PICKUP,
                at(PICK_LAT + 0.001, PICK_LNG), PICK_LAT, PICK_LNG, settings(true, false), null);

        assertThat(r.refused()).isFalse();
        assertThat(r.distanceMeters()).isBetween(100, 120);
    }

    @Test
    void completion_tooFarWhileEnforced_asksForAnEarlyDropWith409() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.DROP, at(FAR_LAT, PICK_LNG),
                PICK_LAT, PICK_LNG, settings(true, true), null);

        assertThat(r.refusal().getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(r.refusal().getErrorCode()).isEqualTo(RideErrorCodes.EARLY_DROP_CONFIRMATION_REQUIRED);
        assertThat(r.refusal().getRadiusMeters()).isEqualTo(300);
    }

    @Test
    void noPosition_enforced_overrideAllowedWithReason_proceedsFlagged() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.PICKUP, ResolvedPosition.none(),
                PICK_LAT, PICK_LNG, settings(true, true), LocationOverrideReason.GPS_UNAVAILABLE);

        assertThat(r.refused()).isFalse();
        assertThat(r.overridden()).isTrue();
        assertThat(r.distanceMeters()).isNull();
    }

    @Test
    void noPosition_enforced_withoutReason_requiresTheLocation() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.DROP, ResolvedPosition.none(),
                PICK_LAT, PICK_LNG, settings(true, true), null);

        assertThat(r.refusal().getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(r.refusal().getErrorCode()).isEqualTo(RideErrorCodes.RIDE_LOCATION_REQUIRED);
    }

    @Test
    void noPosition_enforced_overrideNotAllowed_isRefusedEvenWithAReason() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.PICKUP, ResolvedPosition.none(),
                PICK_LAT, PICK_LNG, settings(true, false), LocationOverrideReason.OTHER);

        assertThat(r.refusal().getErrorCode()).isEqualTo(RideErrorCodes.RIDE_LOCATION_OVERRIDE_NOT_ALLOWED);
    }

    @Test
    void noPosition_notEnforced_alwaysProceeds_andRecordsAGivenReason() {
        TripLocationRules.Result withReason = TripLocationRules.check(TripLocationRules.Target.PICKUP,
                ResolvedPosition.none(), PICK_LAT, PICK_LNG, settings(false, false), LocationOverrideReason.OTHER);
        TripLocationRules.Result without = TripLocationRules.check(TripLocationRules.Target.PICKUP,
                ResolvedPosition.none(), PICK_LAT, PICK_LNG, settings(false, false), null);

        assertThat(withReason.refused()).isFalse();
        assertThat(withReason.overridden()).isTrue();
        assertThat(without.refused()).isFalse();
        assertThat(without.overridden()).isFalse();
    }

    @Test
    void knownPositionButUnknownTarget_cannotBeMeasured_andProceeds() {
        TripLocationRules.Result r = TripLocationRules.check(TripLocationRules.Target.DROP, at(FAR_LAT, PICK_LNG),
                null, null, settings(true, false), null);

        assertThat(r.refused()).isFalse();
        assertThat(r.distanceMeters()).isNull();
    }

    @Test
    void distanceMeters_isNullWhenAPointIsMissing() {
        assertThat(TripLocationRules.distanceMeters(null, 1.0, 2.0, 3.0)).isNull();
        assertThat(TripLocationRules.distanceMeters(1.0, 1.0, 1.0, 1.0)).isZero();
    }
}
