package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.DriverProperties;
import com.rider.dispatchservice.driver.DriverValidationConstants;
import com.rider.dispatchservice.shared.exception.BookingException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/** Checks a driver's date of birth against the configured minimum age, using the injected clock's date as today. */
@Component
@RequiredArgsConstructor
public class DriverAgePolicy {

    private final Clock clock;
    private final DriverProperties properties;

    /**
     * Accepts null (date of birth not given) and any date at least {@code dispatch.driver.min-age-years} years before
     * today (the birthday itself counts); a later date, including a future one, is refused with a 400.
     */
    public void check(LocalDate dateOfBirth) {
        if (dateOfBirth == null) {
            return;
        }
        LocalDate latestAllowed = LocalDate.now(clock).minusYears(properties.minAgeYears());
        if (dateOfBirth.isAfter(latestAllowed)) {
            throw new BookingException(String.format(
                    DriverValidationConstants.MIN_AGE_MESSAGE_TEMPLATE, properties.minAgeYears()));
        }
    }
}
