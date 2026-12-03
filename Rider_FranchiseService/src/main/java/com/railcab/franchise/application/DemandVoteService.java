package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.demand.DemandConstants;
import com.railcab.franchise.domain.demand.DemandIntent;
import com.railcab.franchise.domain.demand.DemandPlace;
import com.railcab.franchise.domain.demand.PlaceLocator;
import com.railcab.franchise.domain.demand.DemandVoteStore;
import com.railcab.franchise.domain.demand.DemandVoteStore.PlaceDemand;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationType;

/**
 * Records demand votes and answers the planning view. A vote needs a signed-in person, a usable place and an application the
 * organization uses; one person counts once per place and application (application codes are kept upper case, so its spelling never
 * counts twice). Votes are accepted whatever the organization's operating
 * model, so a company-run organization can plan where to expand too.
 */
@Service
public class DemandVoteService implements DemandVoteUseCase {

    private final DemandVoteStore votes;
    private final LocationStore locations;
    private final UamAccess uam;
    private final Clock clock;
    private final PlaceLocator places;

    /** Without a city lookup: a point finds no place (tests that need only votes). */
    public DemandVoteService(DemandVoteStore votes, LocationStore locations, UamAccess uam, Clock clock) {
        this(votes, locations, uam, clock, (lat, lng, tenant) -> Optional.empty());
    }

    @Autowired
    public DemandVoteService(DemandVoteStore votes, LocationStore locations, UamAccess uam, Clock clock, PlaceLocator places) {
        this.votes = votes;
        this.locations = locations;
        this.uam = uam;
        this.clock = clock;
        this.places = places;
    }

    @Override
    public DemandPlace place(String tenantId, String applicationCode, Double lat, Double lng, String city, String state) {
        String tenant = requireText(tenantId, "Organization");
        String application = requireText(applicationCode, "Application").toUpperCase(Locale.ROOT);
        if ((lat == null) != (lng == null)) {
            throw FranchiseException.invalid(DemandConstants.POINT_INCOMPLETE);
        }
        boolean byPoint = lat != null;
        if (!byPoint && (city == null || city.isBlank())) {
            throw FranchiseException.invalid(DemandConstants.PLACE_QUERY_REQUIRED);
        }
        if (!uam.isSubscribed(tenant, application)) {
            throw FranchiseException.invalid(DemandConstants.APPLICATION_NOT_OFFERED);
        }
        Optional<Location> place = byPoint
                ? places.placeAt(lat, lng, tenant).filter(locations::usable).flatMap(locations::find)
                : placeNamed(city.trim(), state == null || state.isBlank() ? null : state.trim());
        return place.map(p -> new DemandPlace(true, p.id(), p.code(), p.name(), p.type().name(),
                votes.coveringFranchise(tenant, application, p.id()).orElse(null))).orElse(DemandPlace.notFound());
    }

    /** The one usable city, municipality or town of that name (under that state when given); empty when none or several match. */
    private Optional<Location> placeNamed(String city, String state) {
        List<Location> named = locations.search(new LocationFilter(null, null, null, null, true, true, city),
                        new Paging.Query(0, DemandConstants.CITY_NAME_CANDIDATES)).items().stream()
                .filter(p -> DemandConstants.CITY_PLACE_TYPES.contains(p.type()) && p.name().equalsIgnoreCase(city)).toList();
        if (state != null && !named.isEmpty()) {
            Map<String, List<Location>> chains = locations.chains(named.stream().map(Location::id).toList());
            named = named.stream().filter(p -> chains.getOrDefault(p.id(), List.of()).stream()
                    .anyMatch(up -> up.type() == LocationType.STATE && up.name().equalsIgnoreCase(state))).toList();
        }
        return named.size() == 1 ? Optional.of(named.get(0)) : Optional.empty();
    }

    @Override
    public VoteResult vote(String tenantId, String userId, String applicationCode, String locationId, DemandIntent intent) {
        if (userId == null || userId.isBlank()) {
            throw FranchiseException.forbidden(DemandConstants.SIGN_IN_REQUIRED);
        }
        String tenant = requireText(tenantId, "Organization");
        String application = requireText(applicationCode, "Application").toUpperCase(Locale.ROOT);
        String place = requireText(locationId, "Place");
        if (intent == null) {
            throw FranchiseException.invalid(DemandConstants.INTENT_REQUIRED);
        }
        if (!locations.usable(place)) {
            throw FranchiseException.notFound(DemandConstants.PLACE_NOT_FOUND);
        }
        if (!uam.isSubscribed(tenant, application)) {
            throw FranchiseException.invalid(DemandConstants.APPLICATION_NOT_OFFERED);
        }
        return new VoteResult(votes.record(new DemandVoteStore.Vote(tenant, place, application, userId.trim(), intent, clock.instant())));
    }

    @Override
    public int eraseVoter(String userId) {
        if (userId == null || userId.isBlank()) {
            throw FranchiseException.invalid(DemandConstants.VOTER_REQUIRED);
        }
        return votes.eraseVoter(userId.trim());
    }

    @Override
    public Paging.Result<PlaceDemand> summary(String tenantId, String applicationCode, String parentId, Instant from, Instant to,
                                              Paging.Query paging) {
        String tenant = requireText(tenantId, "Organization");
        String application = requireText(applicationCode, "Application").toUpperCase(Locale.ROOT);
        if (from != null && to != null && !from.isBefore(to)) {
            throw FranchiseException.invalid(DemandConstants.PERIOD_INVALID);
        }
        String parent = parentId == null || parentId.isBlank() ? null : parentId.trim();
        return votes.summary(tenant, new DemandVoteStore.Filter(application, parent, from, to), paging);
    }

    private static String requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }
}
