package com.railcab.config.coverage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Settings of the code-coverage feature ({@code railcab.config.coverage.*}).
 *
 * @param retainedRuns how many of the newest runs are kept; older ones are deleted after each upload (1 to 1000)
 */
@Validated
@ConfigurationProperties(prefix = "railcab.config.coverage")
public record CoverageProperties(@DefaultValue("90") @Min(1) @Max(1000) int retainedRuns) {
}
