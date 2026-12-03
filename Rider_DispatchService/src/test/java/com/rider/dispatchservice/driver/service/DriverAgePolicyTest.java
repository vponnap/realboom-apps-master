package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.DriverProperties;
import com.rider.dispatchservice.shared.exception.BookingException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Minimum driver age, measured on the injected clock's date. */
class DriverAgePolicyTest {

    private static final Clock TODAY_2026_11_08 = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC);

    private static DriverAgePolicy policy(int minAge) {
        return new DriverAgePolicy(TODAY_2026_11_08, new DriverProperties(minAge));
    }

    @Test
    void exactlyEighteenTodayIsAccepted() {
        assertThatCode(() -> policy(18).check(LocalDate.of(2008, 11, 8))).doesNotThrowAnyException();
        assertThatCode(() -> policy(18).check(LocalDate.of(1970, 1, 1))).doesNotThrowAnyException();
    }

    @Test
    void oneDayShortIsRejected() {
        assertThatThrownBy(() -> policy(18).check(LocalDate.of(2008, 11, 9)))
                .isInstanceOf(BookingException.class)
                .hasMessage("Driver must be at least 18 years old.");
    }

    @Test
    void futureDateIsRejected() {
        assertThatThrownBy(() -> policy(18).check(LocalDate.of(2027, 1, 1)))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void missingDateIsAccepted() {
        assertThatCode(() -> policy(18).check(null)).doesNotThrowAnyException();
    }

    @Test
    void minimumIsConfigurableAndUsedInTheMessage() {
        assertThatCode(() -> policy(21).check(LocalDate.of(2005, 11, 8))).doesNotThrowAnyException();
        assertThatThrownBy(() -> policy(21).check(LocalDate.of(2005, 11, 9)))
                .hasMessage("Driver must be at least 21 years old.");
        assertThatCode(() -> policy(16).check(LocalDate.of(2010, 11, 8))).doesNotThrowAnyException();
    }

    @Test
    void minimumBelowSixteenIsRefusedAtStartUp() {
        assertThatThrownBy(() -> new DriverProperties(15)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dispatch.driver.min-age-years");
    }
}
