package com.rider.pricingservice.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** NightWindow, ZoneType, DropOutsideAreaPolicy and the vehicle-type list converter. */
class CityDomainHelpersTest {

    private static LocalTime t(String hhmm) {
        return LocalTime.parse(hhmm);
    }

    @Test
    void nightWindowWrapsMidnight() {
        assertThat(NightWindow.contains(t("22:00"), t("22:00"), t("06:00"))).isTrue();
        assertThat(NightWindow.contains(t("23:59"), t("22:00"), t("06:00"))).isTrue();
        assertThat(NightWindow.contains(t("05:59"), t("22:00"), t("06:00"))).isTrue();
        assertThat(NightWindow.contains(t("06:00"), t("22:00"), t("06:00"))).isFalse();
        assertThat(NightWindow.contains(t("12:00"), t("22:00"), t("06:00"))).isFalse();
    }

    @Test
    void nightWindowWithinOneDayAndEdgeCases() {
        assertThat(NightWindow.contains(t("01:00"), t("00:30"), t("05:00"))).isTrue();
        assertThat(NightWindow.contains(t("05:00"), t("00:30"), t("05:00"))).isFalse();
        assertThat(NightWindow.contains(t("00:10"), t("00:30"), t("05:00"))).isFalse();
        assertThat(NightWindow.contains(t("01:00"), t("01:00"), t("01:00"))).isFalse();
        assertThat(NightWindow.contains(null, t("22:00"), t("06:00"))).isFalse();
        assertThat(NightWindow.contains(t("23:00"), null, t("06:00"))).isFalse();
        assertThat(NightWindow.contains(t("23:00"), t("22:00"), null)).isFalse();
    }

    @Test
    void zoneTypeParsesCaseInsensitivelyAndDefaultsToOther() {
        assertThat(ZoneType.fromValue(" airport ")).isEqualTo(ZoneType.AIRPORT);
        assertThat(ZoneType.fromValue(null)).isEqualTo(ZoneType.OTHER);
        assertThat(ZoneType.fromValue(" ")).isEqualTo(ZoneType.OTHER);
        assertThatThrownBy(() -> ZoneType.fromValue("CASINO")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void dropPolicyParsesOrFallsBack() {
        assertThat(DropOutsideAreaPolicy.parse("allow_with_fee", DropOutsideAreaPolicy.ALLOW))
                .isEqualTo(DropOutsideAreaPolicy.ALLOW_WITH_FEE);
        assertThat(DropOutsideAreaPolicy.parse("BLOCK", DropOutsideAreaPolicy.ALLOW)).isEqualTo(DropOutsideAreaPolicy.BLOCK);
        assertThat(DropOutsideAreaPolicy.parse("nope", DropOutsideAreaPolicy.ALLOW)).isEqualTo(DropOutsideAreaPolicy.ALLOW);
        assertThat(DropOutsideAreaPolicy.parse(null, DropOutsideAreaPolicy.BLOCK)).isEqualTo(DropOutsideAreaPolicy.BLOCK);
        assertThat(DropOutsideAreaPolicy.parse(" ", DropOutsideAreaPolicy.BLOCK)).isEqualTo(DropOutsideAreaPolicy.BLOCK);
    }

    @Test
    void vehicleTypeListIsStoredAsACommaList() {
        VehicleTypeListConverter converter = new VehicleTypeListConverter();

        assertThat(converter.convertToDatabaseColumn(List.of("BIKE", "AUTO"))).isEqualTo("BIKE,AUTO");
        assertThat(converter.convertToDatabaseColumn(new ArrayList<>())).isNull();
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(" BIKE , ,AUTO ")).containsExactly("BIKE", "AUTO");
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        assertThat(converter.convertToEntityAttribute(" ")).isEmpty();
    }
}
