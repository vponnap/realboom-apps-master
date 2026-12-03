package com.railcab.reports.readiness.application;

import java.time.Duration;

/**
 * Limits of the readiness evaluation, built from {@code railcab.reports.readiness.*} by the configuration layer.
 *
 * @param timeBudget     overall time the evaluation may take; a fact not read in time is UNKNOWN
 * @param maxConcurrency most fact queries run at the same time across all requests
 * @param queueCapacity  most fact queries waiting for a worker; beyond that a fact is UNKNOWN ({@code busy})
 */
public record ReadinessSettings(Duration timeBudget, int maxConcurrency, int queueCapacity) {
}
