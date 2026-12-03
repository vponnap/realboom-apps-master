package com.rider.rideservice.operator;

import com.railcab.configclient.city.CityLookup;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.OperatorClientConstants;
import com.rider.rideservice.client.OperatorLookupClient;
import com.rider.rideservice.client.dto.OperatorLookups.OperatorAnswer;
import com.rider.rideservice.serviceability.RideNotServiceableException;
import com.rider.rideservice.serviceability.ServiceabilityConstants;
import java.time.Clock;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Chooses a ride's operator at booking (docs/OPERATING_MODEL_DESIGN.md, section 4):
 * <ul>
 *   <li>a DIRECT organization (the default) operates the ride itself;</li>
 *   <li>a FRANCHISE organization's ride goes to the ACTIVE franchise covering the pickup city's place; when no franchise
 *       covers it, or the city is not linked to a place, the booking is refused with
 *       {@link ServiceabilityConstants#RIDE_AREA_NOT_SERVED};</li>
 *   <li>a HYBRID organization's ride goes to the ACTIVE franchise covering the pickup city's place, and to the organization
 *       itself when none covers it (or the city is not linked to a place, or is outside the service areas): never refused
 *       with {@code RIDE_AREA_NOT_SERVED};</li>
 *   <li>any other model value (including one this version does not know) is treated as DIRECT;</li>
 *   <li>when the pickup city cannot be resolved (Config unreachable) a FRANCHISE or HYBRID booking is refused as unavailable
 *       rather than booked without an operator.</li>
 * </ul>
 * An outage of UAM (beyond the cached model) or of Rider_FranchiseService surfaces as {@link DownstreamUnavailableException}
 * (503): a ride is never booked under a guessed operator. For HYBRID this matters most: an outage cannot tell a covered place
 * from an uncovered one, and booking it as ORGANIZATION would permanently take a franchised sale from its franchise.
 */
@Service
@Slf4j
public class RideOperatorResolver {

    private final OperatorLookupClient lookups;
    private final RideOperatorProperties properties;
    private final OperatingModelCache models;

    public RideOperatorResolver(OperatorLookupClient lookups, RideOperatorProperties properties, Clock clock) {
        this.lookups = lookups;
        this.properties = properties;
        this.models = new OperatingModelCache(properties, clock);
    }

    /**
     * @param tenantId the ride's organization; null (no organization) books with no operator, as before
     * @param lookup   the pickup city lookup
     * @return the operator, or null when switched off or the ride has no organization
     * @throws RideNotServiceableException {@code RIDE_AREA_NOT_SERVED} when no franchise covers the pickup city of a FRANCHISE
     *                                     organization
     * @throws DownstreamUnavailableException when UAM, Config or Rider_FranchiseService cannot answer for a FRANCHISE or HYBRID
     *                                        booking
     */
    public SaleOperator resolve(String tenantId, CityLookup lookup) {
        return resolve(tenantId, lookup, null, null);
    }

    /**
     * The same, with the pickup point: Rider_FranchiseService then finds the most specific place containing it (a ward or town
     * inside the city) before falling back to the city's place, so a franchise holding a place inside the city is found. A city
     * found but not linked to a place (Config {@code locationId} empty) is matched from the point alone instead of being refused.
     *
     * @param pickupLat the pickup latitude, or null (city only, as before)
     * @param pickupLng the pickup longitude, or null
     */
    public SaleOperator resolve(String tenantId, CityLookup lookup, Double pickupLat, Double pickupLng) {
        if (!properties.isEnabled() || tenantId == null || tenantId.isBlank()) {
            return null;
        }
        String model = models.modelOf(tenantId, () -> lookups.operatingModel(tenantId).orElse(null));
        boolean franchise = OperatorClientConstants.MODEL_FRANCHISE.equalsIgnoreCase(model);
        boolean hybrid = OperatorClientConstants.MODEL_HYBRID.equalsIgnoreCase(model);
        if (!franchise && !hybrid) {
            return SaleOperator.organization(tenantId);
        }
        if (lookup == null || lookup.status() == CityLookup.Status.UNKNOWN) {
            log.warn("{} booking refused: pickup city unknown (Config unreachable), organization {}", model, tenantId);
            throw new DownstreamUnavailableException(OperatorClientConstants.CONFIG_DOWNSTREAM,
                    DownstreamUnavailableException.Reason.FAILED, null);
        }
        String locationId = lookup.isFound() ? blankToNull(lookup.area().locationId()) : null;
        boolean point = lookup.isFound() && pickupLat != null && pickupLng != null;
        if (locationId == null && !point) {
            if (hybrid) {
                return SaleOperator.organization(tenantId);
            }
            throw notServed(tenantId, null, lookup.cityCode());
        }
        if (locationId == null) {
            log.warn("City {} of organization {} is not linked to a place; matching the franchise from the pickup point only",
                    lookup.cityCode(), tenantId);
        }
        // An outage of the franchise service throws here for both models: never booked as ORGANIZATION on a guess.
        Optional<OperatorAnswer> covering = point
                ? lookups.coveringFranchise(tenantId, properties.getApplicationCode(), locationId, pickupLat, pickupLng)
                : lookups.coveringFranchise(tenantId, properties.getApplicationCode(), locationId);
        if (covering.isPresent()) {
            return SaleOperator.franchise(covering.get().franchiseId());
        }
        if (hybrid) {
            return SaleOperator.organization(tenantId);
        }
        throw notServed(tenantId, locationId, lookup.cityCode());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private RideNotServiceableException notServed(String tenantId, String locationId, String cityCode) {
        log.info("Booking refused: no franchise covers city {} of organization {}", cityCode, tenantId);
        return new RideNotServiceableException(ServiceabilityConstants.RIDE_AREA_NOT_SERVED,
                ServiceabilityConstants.MESSAGE_AREA_NOT_SERVED,
                new AreaNotServed(locationId, properties.getApplicationCode(), cityCode));
    }
}
