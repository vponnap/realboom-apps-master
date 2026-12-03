/**
 * Report generation configuration loading and report spec lookup.
 *
 * <p>This package resolves report configuration records needed for generation,
 * including format settings, template configuration, and execution-time report
 * options.
 *
 * <p>Keep file rendering, delivery, and provider-specific upload code outside
 * this package. Configuration services should provide the rules needed by those
 * packages without performing the final action themselves.
 */
package com.railcab.reports.generation.config;
