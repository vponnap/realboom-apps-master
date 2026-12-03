package com.rider.dispatchservice.driver;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Driver onboarding rules ({@code dispatch.driver.*}). There is no driver-onboarding setting in Rider_ConfigService,
 * so the minimum age is a deployment property.
 *
 * @param minAgeYears youngest age, in whole years on the current date, at which a driver may register (at least
 *                    {@value DriverValidationConstants#MIN_AGE_YEARS_FLOOR})
 */
@ConfigurationProperties(prefix = "dispatch.driver")
public record DriverProperties(@DefaultValue("18") int minAgeYears) {

    public DriverProperties {
        if (minAgeYears < DriverValidationConstants.MIN_AGE_YEARS_FLOOR) {
            throw new IllegalArgumentException("dispatch.driver.min-age-years must be at least "
                    + DriverValidationConstants.MIN_AGE_YEARS_FLOOR);
        }
    }
}
