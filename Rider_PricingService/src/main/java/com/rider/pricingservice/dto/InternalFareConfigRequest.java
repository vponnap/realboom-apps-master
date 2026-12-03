package com.rider.pricingservice.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Body for POST /api/v1/internal/admin/fare-configs (called by Rider_AdminAPI). Same shape as
 * {@link FareConfigRequest} (including the optional {@code cityCode}) plus the admin user that made the change.
 * The card replaces only the active card of the same organization and city. The inherited
 * {@code active} flag is ignored — a config created through this endpoint is always activated.
 */
@Getter
@Setter
public class InternalFareConfigRequest extends FareConfigRequest {

    /** Optional admin identifier (id/email) stored on fare_configs.created_by. */
    private String createdBy;
}
