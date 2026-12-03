package com.railcab.franchise.application;

import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationRules;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationType;

/**
 * Keeps the shared places. Every change is audited with its before and after. A place used by any franchise plan cannot be
 * deactivated (409, without saying whose plan), and the children of an inactive place are hidden from pickers.
 */
@Service
public class LocationService implements LocationUseCase {

    private final LocationStore locations;
    private final AuditRecorder audit;

    public LocationService(LocationStore locations, AuditRecorder audit) {
        this.locations = locations;
        this.audit = audit;
    }

    @Override
    public Paging.Result<Location> search(LocationFilter filter, Paging.Query page) {
        return locations.search(filter, page);
    }

    @Override
    public Location get(String id) {
        return locations.find(id).orElseThrow(() -> FranchiseException.notFound("Location not found: " + id));
    }

    @Override
    public Paging.Result<Location> children(String parentId, boolean includeInactive, String text, Paging.Query page) {
        get(parentId);
        if (!includeInactive && !locations.usable(parentId)) {
            return new Paging.Result<>(List.of(), page.page(), page.size(), 0);
        }
        return locations.search(new LocationFilter(null, null, null, parentId, includeInactive ? null : Boolean.TRUE, !includeInactive, text), page);
    }

    @Override
    public Location create(String tenantId, String actorUserId, Command command) {
        String country = LocationRules.country(command.countryCode());
        LocationType type = LocationRules.type(command.type());
        Location parent = parent(command.parentId());
        LocationRules.checkParent(type, country, parent == null ? null : parent.type(), parent == null ? null : parent.countryCode());
        boolean active = command.active() == null || command.active();
        if (active && parent != null && !parent.active()) {
            throw FranchiseException.invalid("The parent place is not active");
        }
        requireNoSameName(country, type, parent, LocationRules.name(command.name()), null);
        Location saved = locations.insert(new Location(null, country, type, LocationRules.codeFor(type, country, command.code()), LocationRules.name(command.name()),
                parent == null ? null : com.railcab.franchise.domain.location.LocationRef.of(parent), active,
                LocationRules.sortOrder(command.sortOrder()), 0, null, null));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "LOCATION_CREATED", LocationConstants.AUDIT_LOCATION, saved.id(), null, saved));
        return saved;
    }

    @Override
    public Location update(String tenantId, String actorUserId, String id, Command command) {
        long expected = requireVersion(command.version());
        Location existing = get(id);
        Location parent = command.parentId() == null ? parentOf(existing) : parent(command.parentId());
        LocationRules.checkParent(existing.type(), existing.countryCode(), parent == null ? null : parent.type(),
                parent == null ? null : parent.countryCode());
        if (parent != null && !parent.id().equals(existing.parentId())) {
            LocationRules.checkNoCycle(id, locations.chains(List.of(parent.id())).getOrDefault(parent.id(), List.of()));
        }
        String newName = command.name() == null ? existing.name() : LocationRules.name(command.name());
        boolean renamed = !LocationRules.nameKey(newName).equals(LocationRules.nameKey(existing.name()));
        boolean moved = parent != null && !parent.id().equals(existing.parentId());
        if (renamed || moved) {
            requireNoSameName(existing.countryCode(), existing.type(), parent, newName, id);
        }
        boolean active = command.active() == null ? existing.active() : command.active();
        requireDeactivatable(existing, active);
        if (active && parent != null && !parent.active() && !parent.id().equals(existing.parentId())) {
            throw FranchiseException.invalid("The parent place is not active");
        }
        Location saved = locations.update(new Location(id, existing.countryCode(), existing.type(),
                command.code() == null ? existing.code() : LocationRules.codeFor(existing.type(), existing.countryCode(), command.code()),
                command.name() == null ? existing.name() : LocationRules.name(command.name()),
                parent == null ? null : com.railcab.franchise.domain.location.LocationRef.of(parent), active,
                command.sortOrder() == null ? existing.sortOrder() : LocationRules.sortOrder(command.sortOrder()), expected, null, null), expected);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "LOCATION_UPDATED", LocationConstants.AUDIT_LOCATION, id, existing, saved));
        return saved;
    }

    @Override
    public Location setActive(String tenantId, String actorUserId, String id, boolean active, Long version) {
        Location existing = get(id);
        if (existing.active() == active) {
            return existing;
        }
        requireDeactivatable(existing, active);
        if (active && existing.parent() != null && !get(existing.parent().id()).active()) {
            throw FranchiseException.invalid("The parent place is not active");
        }
        Location saved = locations.update(new Location(id, existing.countryCode(), existing.type(), existing.code(), existing.name(),
                existing.parent(), active, existing.sortOrder(), 0, null, null), version == null ? existing.version() : version);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, active ? "LOCATION_ACTIVATED" : "LOCATION_DEACTIVATED",
                LocationConstants.AUDIT_LOCATION, id, existing, saved));
        return saved;
    }

    /**
     * A place cannot repeat the type and name of another place under the same parent (or at the top of the country), whatever its
     * code: the same town imported under two code schemes would otherwise be listed and priced twice. Places that are already
     * duplicates are left as they are until one of them is renamed or moved.
     */
    private void requireNoSameName(String country, LocationType type, Location parent, String name, String excludeId) {
        locations.findSameName(country, type, parent == null ? null : parent.id(), name, excludeId).ifPresent(same -> {
            throw LocationRules.duplicateName(type, name, parent == null ? null : parent.name(), same.code());
        });
    }

    private void requireDeactivatable(Location existing, boolean willBeActive) {
        if (existing.active() && !willBeActive && locations.usedByPlans(existing.id())) {
            throw FranchiseException.conflict(LocationConstants.IN_USE_MESSAGE);
        }
    }

    private Location parent(String parentId) {
        if (parentId == null || parentId.isBlank()) {
            return null;
        }
        return locations.find(parentId.trim()).orElseThrow(() -> FranchiseException.invalid("The parent place does not exist"));
    }

    private Location parentOf(Location location) {
        return location.parent() == null ? null : locations.find(location.parent().id()).orElse(null);
    }

    private static long requireVersion(Long version) {
        if (version == null) {
            throw FranchiseException.invalid("The version is required: send the version you read");
        }
        return version;
    }
}
