package com.rider.rideservice.serviceability;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.operator.RideOperatorResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Decides at booking (instant and scheduled) which operating city the pickup point is in and whether the booking may
 * go ahead there. The city comes from {@link CityLocator} for the ride's organization, so one organization's city is
 * never used for another's ride.
 * <p>
 * Refusals apply only when {@code ride.serviceability.enforce} is on (read for the pickup city, or the organization/
 * global value when the point is in no city):
 * <ul>
 *   <li>pickup in no city, or its city is not LIVE: {@link ServiceabilityConstants#RIDE_NOT_SERVICEABLE};</li>
 *   <li>drop outside the pickup city with {@code ride.dropOutsideArea=BLOCK}:
 *       {@link ServiceabilityConstants#RIDE_DROP_OUTSIDE_AREA};</li>
 *   <li>Pricing's estimate says {@code pickupAllowed=false}: {@link ServiceabilityConstants#RIDE_PICKUP_RESTRICTED}.</li>
 * </ul>
 * A lookup that answers UNKNOWN (Config unreachable and nothing cached, or live config off) never refuses: the ride is
 * booked with no city.
 */
@Service
@Slf4j
public class RideServiceabilityService {

    private final CityLocator cityLocator;
    private final RideSettings settings;
    private final RideOperatorResolver operators;

    @Autowired
    public RideServiceabilityService(ObjectProvider<CityLocator> cityLocator, RideSettings settings,
                                     ObjectProvider<RideOperatorResolver> operators) {
        this(cityLocator.getIfAvailable(), settings, operators.getIfAvailable());
    }

    /** As the injected constructor, deciding no operator. */
    public RideServiceabilityService(ObjectProvider<CityLocator> cityLocator, RideSettings settings) {
        this(cityLocator.getIfAvailable(), settings, null);
    }

    /**
     * @param cityLocator the city lookup, or null when live config is off (every booking is then UNKNOWN)
     * @param settings    the ride settings (enforce switch and drop policy)
     */
    public RideServiceabilityService(CityLocator cityLocator, RideSettings settings) {
        this(cityLocator, settings, null);
    }

    /**
     * @param operators chooses the ride's operator once the location checks passed; null decides none
     */
    public RideServiceabilityService(CityLocator cityLocator, RideSettings settings, RideOperatorResolver operators) {
        this.cityLocator = cityLocator;
        this.settings = settings;
        this.operators = operators;
    }

    /**
     * Resolves the pickup city and applies the location refusals.
     *
     * @param tenantId the ride's organization (null = the current request's)
     * @return the pickup city, its lookup status, whether refusals are on for it, and the ride's operator
     * @throws RideNotServiceableException with {@code RIDE_NOT_SERVICEABLE} or {@code RIDE_DROP_OUTSIDE_AREA}, or
     *         {@code RIDE_AREA_NOT_SERVED} when no franchise of a FRANCHISE organization covers the city (always applied)
     * @throws com.railcab.resilient.DownstreamUnavailableException when the operator of a FRANCHISE booking cannot be decided
     */
    public PickupCity checkBooking(double pickupLat, double pickupLng, double dropLat, double dropLng,
                                   String tenantId) {
        if (cityLocator == null) {
            return withOperator(PickupCity.unknown(), null, tenantId, pickupLat, pickupLng);
        }
        CityLookup lookup = cityLocator.locate(pickupLat, pickupLng, tenantId);
        if (lookup.status() == CityLookup.Status.UNKNOWN) {
            log.warn("Pickup city unknown (Config unreachable); booking proceeds without a city");
            return withOperator(PickupCity.unknown(), lookup, tenantId, pickupLat, pickupLng);
        }
        String cityCode = lookup.cityCode();
        boolean enforced = settings.serviceabilityEnforced(cityCode, tenantId);
        PickupCity pickupCity = new PickupCity(cityCode, lookup.status(), enforced);
        if (!enforced) {
            return withOperator(pickupCity, lookup, tenantId, pickupLat, pickupLng);
        }
        if (!lookup.isFound() || !lookup.area().isLive()) {
            log.info("Booking refused: pickup not serviceable (city {})", cityCode);
            throw new RideNotServiceableException(ServiceabilityConstants.RIDE_NOT_SERVICEABLE,
                    ServiceabilityConstants.MESSAGE_NOT_SERVICEABLE);
        }
        if (settings.dropOutsideArea(cityCode, tenantId) == DropOutsideAreaPolicy.BLOCK
                && !lookup.area().contains(dropLat, dropLng)) {
            log.info("Booking refused: drop outside city {}", cityCode);
            throw new RideNotServiceableException(ServiceabilityConstants.RIDE_DROP_OUTSIDE_AREA,
                    ServiceabilityConstants.MESSAGE_DROP_OUTSIDE_AREA);
        }
        return withOperator(pickupCity, lookup, tenantId, pickupLat, pickupLng);
    }

    /**
     * The city with the ride's operator. Unlike the location refusals this does not depend on {@code ride.serviceability.enforce}:
     * a FRANCHISE organization never books a ride that no franchise operates.
     */
    private PickupCity withOperator(PickupCity pickupCity, CityLookup lookup, String tenantId, double pickupLat, double pickupLng) {
        if (operators == null) {
            return pickupCity;
        }
        return pickupCity.withOperator(operators.resolve(tenantId, lookup, pickupLat, pickupLng));
    }

    /**
     * Refuses the booking when refusals are on for its city and Pricing says pickups are not allowed at the point.
     * A missing estimate (Pricing down) or a null {@code pickupAllowed} never refuses.
     *
     * @throws RideNotServiceableException with {@code RIDE_PICKUP_RESTRICTED}
     */
    public void checkEstimate(PickupCity pickupCity, PricingEstimateResponse estimate) {
        if (pickupCity.enforced() && estimate != null && estimate.pickupRefused()) {
            log.info("Booking refused: pickup restricted by Pricing (city {}, zone {})",
                    pickupCity.cityCode(), estimate.pickupZoneId());
            throw new RideNotServiceableException(ServiceabilityConstants.RIDE_PICKUP_RESTRICTED,
                    ServiceabilityConstants.MESSAGE_PICKUP_RESTRICTED);
        }
    }
}
