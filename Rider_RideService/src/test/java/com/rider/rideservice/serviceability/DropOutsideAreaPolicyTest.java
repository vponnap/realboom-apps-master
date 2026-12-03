package com.rider.rideservice.serviceability;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DropOutsideAreaPolicyTest {

    @Test
    void parsesKnownValuesCaseInsensitively() {
        assertThat(DropOutsideAreaPolicy.parse("BLOCK")).isEqualTo(DropOutsideAreaPolicy.BLOCK);
        assertThat(DropOutsideAreaPolicy.parse(" allow_with_fee ")).isEqualTo(DropOutsideAreaPolicy.ALLOW_WITH_FEE);
        assertThat(DropOutsideAreaPolicy.parse("allow")).isEqualTo(DropOutsideAreaPolicy.ALLOW);
    }

    @Test
    void blankOrUnknownValues_fallBackToTheCatalogueDefault() {
        assertThat(DropOutsideAreaPolicy.parse(null)).isEqualTo(DropOutsideAreaPolicy.ALLOW);
        assertThat(DropOutsideAreaPolicy.parse("  ")).isEqualTo(DropOutsideAreaPolicy.ALLOW);
        assertThat(DropOutsideAreaPolicy.parse("DENY")).isEqualTo(DropOutsideAreaPolicy.ALLOW);
    }
}
