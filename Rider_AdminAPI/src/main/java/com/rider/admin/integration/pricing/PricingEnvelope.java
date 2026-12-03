package com.rider.admin.integration.pricing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Rider_PricingService's response envelope ({@code {status, object, errorMsg}}) used by its internal pricing endpoints.
 *
 * @param status   true on success
 * @param object   the payload
 * @param errorMsg reason on failure
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PricingEnvelope<T>(boolean status, T object, String errorMsg) {
}
