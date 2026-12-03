package com.rider.customerservice.customer.dto;

import java.util.List;

/**
 * Body for PUT /customers/{customerId}/saved-places. The monolith exposed this as
 * POST-one/DELETE-one-by-label; this service's required API surface instead replaces the
 * whole list in one call (matching the task's endpoint list), but the per-place
 * validation (label+address required, de-dupe by label) is ported as-is from
 * CustomerController#savePlace — see CustomerService#putSavedPlaces.
 */
public record SavedPlacesRequest(List<SavedPlace> places) {
}
