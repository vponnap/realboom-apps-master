package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.FranchisePlanStore;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationCodes;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.PlanResolver;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.domain.plan.ResolvedPlan;
import com.railcab.franchise.domain.wallet.AgentWalletPolicy;

/**
 * Keeps the franchise plans of an organization. A plan covers one application at one of four scopes: the whole world (the general
 * plan), a country, one place, or every place of one type under a place or in a country (a type default). Two plans never cover
 * exactly the same scope of the same application: one own plan per place, one type default per parent and type. Every change is
 * audited with its before and after. Plans belong to the organization; the places they point at are shared reference data.
 */
@Service
public class FranchisePlanService implements FranchisePlanUseCase {

    private static final Pattern COUNTRY = Pattern.compile("^[A-Za-z]{2}$");
    private static final String AREA_TAKEN = "A plan for this application and area already exists";
    private static final String SUBJECT = LocationConstants.AUDIT_PLAN;

    private final FranchisePlanStore plans;
    private final LocationStore locations;
    private final UamAccess uam;
    private final FranchiseSettings settings;
    private final AuditRecorder audit;
    /** How many times its fee a franchise is given for its agents' wallets; reported with the plans. */
    private final AgentWalletPolicy agentWallet;

    /** A service that reports the default agent wallet multiplier. */
    public FranchisePlanService(FranchisePlanStore plans, LocationStore locations, UamAccess uam, FranchiseSettings settings, AuditRecorder audit) {
        this(plans, locations, uam, settings, audit, AgentWalletPolicy.DEFAULT);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public FranchisePlanService(FranchisePlanStore plans, LocationStore locations, UamAccess uam, FranchiseSettings settings, AuditRecorder audit,
                                AgentWalletPolicy agentWallet) {
        this.agentWallet = agentWallet;
        this.plans = plans;
        this.locations = locations;
        this.uam = uam;
        this.settings = settings;
        this.audit = audit;
    }

    @Override
    public FranchisePlans plans(String tenantId) {
        List<FranchisePlan> all = enrich(plans.list(tenantId));
        return new FranchisePlans(settings.currency(), all, settings.countries(), 0, all.size(), all.size(), agentWallet.multiplier());
    }

    @Override
    public FranchisePlan get(String tenantId, String planId) {
        FranchisePlan plan = plans.find(tenantId, planId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise plan not found: " + planId));
        return enrich(List.of(plan)).getFirst();
    }

    @Override
    public FranchisePlans search(String tenantId, PlanFilter filter, Paging.Query page) {
        PlanFilter normalized = new PlanFilter(filter.applicationCode() == null ? null : filter.applicationCode().trim().toUpperCase(Locale.ROOT),
                filter.scope(), filter.locationType(), filter.level(), filter.stateId(), filter.districtId(), filter.text());
        Paging.Result<FranchisePlan> found = plans.search(tenantId, normalized, page);
        return new FranchisePlans(settings.currency(), enrich(found.items()), settings.countries(), found.page(), found.size(), found.totalElements(),
                agentWallet.multiplier());
    }

    @Override
    public FranchisePlan create(String tenantId, String actorUserId, PlanCommand command) {
        FranchisePlan saved = plans.insert(tenantId, normalize(tenantId, actorUserId, null, command));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FRANCHISE_PLAN_CREATED", SUBJECT, saved.id(), null, saved));
        return saved;
    }

    @Override
    public FranchisePlan update(String tenantId, String actorUserId, String planId, PlanCommand command) {
        FranchisePlan existing = plans.find(tenantId, planId).orElseThrow(() -> FranchiseException.notFound("Franchise plan not found: " + planId));
        FranchisePlan plan = normalize(tenantId, actorUserId, planId, command);
        plans.update(tenantId, plan);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FRANCHISE_PLAN_UPDATED", SUBJECT, planId, existing, plan));
        return plan;
    }

    @Override
    public void delete(String tenantId, String actorUserId, String planId) {
        FranchisePlan existing = plans.find(tenantId, planId).orElseThrow(() -> FranchiseException.notFound("Franchise plan not found: " + planId));
        if (!plans.delete(tenantId, planId)) {
            throw FranchiseException.notFound("Franchise plan not found: " + planId);
        }
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FRANCHISE_PLAN_DELETED", SUBJECT, planId, existing, null));
    }

    @Override
    public ResolvedPlan resolve(String tenantId, String applicationCode, String locationId) {
        String application = required(applicationCode, "Application").toUpperCase(Locale.ROOT);
        List<Location> chain = List.of();
        if (locationId != null && !locationId.isBlank()) {
            chain = locations.chains(List.of(locationId.trim())).get(locationId.trim());
            if (chain == null || chain.isEmpty()) {
                throw FranchiseException.notFound("Location not found: " + locationId.trim());
            }
            if (chain.stream().anyMatch(l -> !l.active())) {
                throw FranchiseException.invalid("The place is not active, so no plan is suggested for it");
            }
        }
        String country = chain.isEmpty() ? "" : chain.get(0).countryCode();
        List<FranchisePlan> candidates = plans.candidates(tenantId, application, country, chain.stream().map(Location::id).toList(),
                chain.isEmpty() ? null : chain.get(0).type());
        ResolvedPlan resolved = PlanResolver.resolve(chain, candidates)
                .orElseThrow(() -> FranchiseException.notFound("No franchise plan applies to this place for " + application));
        return new ResolvedPlan(enrich(List.of(resolved.plan())).get(0), resolved.rule(), resolved.source(), resolved.place());
    }

    // ---- building a plan -------------------------------------------------------------------------------------------------------

    /** Where a command points: its scope, its country and the places involved. */
    private record Target(PlanScope scope, String country, Location place, Location scopeParent, LocationType scopeType, List<Location> chain) {
    }

    /** The plan the command describes, checked and tidied: codes upper-cased, the fee to two decimals, the currency a real one. */
    private FranchisePlan normalize(String tenantId, String actorUserId, String planId, PlanCommand command) {
        String application = required(command.applicationCode(), "Application").toUpperCase(Locale.ROOT);
        if (!uam.applicationExists(application)) {
            throw FranchiseException.invalid("Unknown application: " + application);
        }
        Integer limit = command.agentLimit();
        if (limit == null || limit < 1 || limit > FranchiseConstants.MAX_AGENT_LIMIT) {
            throw FranchiseException.invalid("The agent limit must be between 1 and " + FranchiseConstants.MAX_AGENT_LIMIT);
        }
        BigDecimal fee = command.fee();
        if (fee == null || fee.signum() < 0) {
            throw FranchiseException.invalid("The franchise fee must be zero or more");
        }
        Target target = target(tenantId, actorUserId, command);
        if (!target.country().isEmpty() && !settings.countries().isEmpty() && !settings.countries().contains(target.country())) {
            throw FranchiseException.invalid("Franchise plans can be set for these countries only: " + String.join(", ", settings.countries()));
        }
        List<LocationRef> path = PlanResolver.path(target.chain());
        Location place = target.place();
        FranchisePlan plan = new FranchisePlan(planId, application, target.country(), limited(command.countryName()), "", "", "", "", limit,
                fee.setScale(2, RoundingMode.HALF_UP), currency(command.currency()), target.scope(), place == null ? null : place.id(),
                place == null ? null : place.type(), place == null ? null : place.level(), target.scopeType(),
                target.scopeParent() == null ? null : target.scopeParent().id(), "", path).describedBy(path);
        if (plans.existsSameScope(tenantId, plan)) {
            throw FranchiseException.conflict(AREA_TAKEN);
        }
        return plan;
    }

    private Target target(String tenantId, String actorUserId, PlanCommand command) {
        String requestedCountry = text(command.countryCode()).toUpperCase(Locale.ROOT);
        if (!requestedCountry.isEmpty() && !COUNTRY.matcher(requestedCountry).matches()) {
            throw FranchiseException.invalid("The country must be a two-letter ISO code");
        }
        if (!text(command.scopeType()).isEmpty()) {
            return typeDefault(command, requestedCountry);
        }
        if (!text(command.locationId()).isEmpty()) {
            Location place = usablePlace(command.locationId().trim());
            requireSameCountry(requestedCountry, place.countryCode());
            return new Target(PlanScope.PLACE, place.countryCode(), place, null, null, chain(place));
        }
        return legacy(tenantId, actorUserId, command, requestedCountry);
    }

    private Target typeDefault(PlanCommand command, String requestedCountry) {
        LocationType type = LocationType.parse(command.scopeType()).orElseThrow(() -> FranchiseException.invalid("Unknown place type: " + command.scopeType()));
        if (!text(command.locationId()).isEmpty()) {
            throw FranchiseException.invalid("A type default has no place of its own: give the place it is under as scopeLocationId");
        }
        if (text(command.scopeLocationId()).isEmpty()) {
            if (requestedCountry.isEmpty()) {
                throw FranchiseException.invalid("A type default for a whole country needs the country");
            }
            return new Target(PlanScope.TYPE_DEFAULT, requestedCountry, null, null, type, List.of());
        }
        Location parent = usablePlace(command.scopeLocationId().trim());
        if (!type.hasAncestorType(parent.type())) {
            throw FranchiseException.invalid("A " + type + " type default cannot be under a " + parent.type());
        }
        requireSameCountry(requestedCountry, parent.countryCode());
        return new Target(PlanScope.TYPE_DEFAULT, parent.countryCode(), null, parent, type, chain(parent));
    }

    /** The first release's way: a country, a state, a district code and a typed city; the places are found or made from them. */
    private Target legacy(String tenantId, String actorUserId, PlanCommand command, String country) {
        String state = text(command.stateCode()).toUpperCase(Locale.ROOT);
        String city = text(command.city());
        String district = text(command.districtCode());
        if (country.isEmpty() && (!state.isEmpty() || !city.isEmpty())) {
            throw FranchiseException.invalid("A state or city needs a country");
        }
        if (state.length() > FranchiseConstants.MAX_STATE_CODE_LENGTH || city.length() > FranchiseConstants.MAX_PLAN_TEXT_LENGTH
                || district.length() > FranchiseConstants.MAX_DISTRICT_CODE_LENGTH) {
            throw FranchiseException.invalid("The state code, city or district code is too long");
        }
        if (!district.isEmpty() && city.isEmpty()) {
            throw FranchiseException.invalid("A district code needs the district's name");
        }
        if (country.isEmpty()) {
            return new Target(PlanScope.GENERAL, "", null, null, null, List.of());
        }
        if (state.isEmpty() && city.isEmpty()) {
            return new Target(PlanScope.COUNTRY, country, null, null, null, List.of());
        }
        Location stateLocation = state.isEmpty() ? null
                : ensure(tenantId, actorUserId, LocationType.STATE, country, LocationCodes.state(state), blankTo(limited(command.stateName()), state), null);
        Location place;
        if (city.isEmpty()) {
            place = stateLocation;
        } else if (!district.isEmpty()) {
            place = ensure(tenantId, actorUserId, LocationType.DISTRICT, country, LocationCodes.district(state, district), city, stateLocation);
        } else {
            place = ensure(tenantId, actorUserId, LocationType.CITY, country, LocationCodes.city(city, state), city, stateLocation);
        }
        return new Target(PlanScope.PLACE, country, place, null, null, chain(place));
    }

    /** The place with this key, or a new one made from the first release's free text. */
    private Location ensure(String tenantId, String actorUserId, LocationType type, String country, String code, String name, Location parent) {
        LocationStore.Key key = new LocationStore.Key(country, type, code);
        Location found = locations.findByKey(key).orElse(null);
        if (found != null) {
            if (!locations.usable(found.id())) {
                throw FranchiseException.invalid("The place " + found.name() + " is not active");
            }
            return found;
        }
        Location created = locations.insert(new Location(null, country, type, code, name, parent == null ? null : LocationRef.of(parent), true, 0, 0,
                null, null));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "LOCATION_CREATED", LocationConstants.AUDIT_LOCATION, created.id(), null, created));
        return created;
    }

    private Location usablePlace(String id) {
        Location place = locations.find(id).orElseThrow(() -> FranchiseException.invalid("Unknown place: " + id));
        if (!locations.usable(id)) {
            throw FranchiseException.invalid("The place " + place.name() + " is not active");
        }
        return place;
    }

    private List<Location> chain(Location place) {
        List<Location> chain = locations.chains(List.of(place.id())).get(place.id());
        return chain == null || chain.isEmpty() ? List.of(place) : chain;
    }

    private static void requireSameCountry(String requested, String actual) {
        if (!requested.isEmpty() && !requested.equals(actual)) {
            throw FranchiseException.invalid("The country " + requested + " does not match the place's country " + actual);
        }
    }

    /** The plans described by the places they point at, so a renamed place shows its new name; plans without a place are unchanged. */
    private List<FranchisePlan> enrich(List<FranchisePlan> found) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (FranchisePlan plan : found) {
            if (plan.locationId() != null) {
                ids.add(plan.locationId());
            }
            if (plan.scopeLocationId() != null) {
                ids.add(plan.scopeLocationId());
            }
        }
        Map<String, List<Location>> chains = locations.chains(ids);
        List<FranchisePlan> out = new ArrayList<>(found.size());
        for (FranchisePlan plan : found) {
            String anchor = plan.locationId() != null ? plan.locationId() : plan.scopeLocationId();
            List<Location> chain = anchor == null ? null : chains.get(anchor);
            out.add(chain == null ? plan : plan.describedBy(PlanResolver.path(chain)));
        }
        return out;
    }

    private String currency(String value) {
        if (value == null || value.isBlank()) {
            return settings.currency();
        }
        String code = value.trim().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            throw FranchiseException.invalid("Unknown currency: " + value);
        }
        return code;
    }

    private static String required(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static String blankTo(String value, String fallback) {
        return value.isEmpty() ? fallback : value;
    }

    /** A display name, trimmed and cut to the column's length rather than refused. */
    private static String limited(String value) {
        String trimmed = text(value);
        return trimmed.length() > FranchiseConstants.MAX_PLAN_TEXT_LENGTH ? trimmed.substring(0, FranchiseConstants.MAX_PLAN_TEXT_LENGTH) : trimmed;
    }
}
