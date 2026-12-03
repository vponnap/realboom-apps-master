package com.railcab.franchise.domain.location;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import com.railcab.franchise.domain.Paging;

/** Port to the shared locations reference. Not tied to an organization: locations are platform-wide reference data. */
public interface LocationStore {

    /** The unique key of a place: country, type and code. */
    record Key(String countryCode, LocationType type, String code) {
    }

    Optional<Location> find(String id);

    Optional<Location> findByKey(Key key);

    /** The places with these keys; a key with no place is simply absent from the answer. */
    Map<Key, Location> findByKeys(Collection<Key> keys);

    /**
     * The place of this country and type, with this name (compared without case or extra spaces), directly under this parent
     * ({@code null}: at the top of the country), other than {@code excludeId}; at most one is returned.
     */
    Optional<Location> findSameName(String countryCode, LocationType type, String parentId, String name, String excludeId);

    /** One page of places, by sort order then name then id (a stable order). */
    Paging.Result<Location> search(LocationFilter filter, Paging.Query page);

    /**
     * Saves a new place (its id is generated, version 0) and returns it.
     *
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT) when the key is taken
     */
    Location insert(Location location);

    /**
     * Replaces name, parent, active and sort order of a place when its version is still {@code expectedVersion}, and returns it.
     *
     * @throws com.railcab.franchise.domain.FranchiseException NOT_FOUND when absent, CONFLICT when the version moved on
     */
    Location update(Location location, long expectedVersion);

    /** Each place with its parents up to the top, as {@code [place, parent, grandparent...]}; an unknown id is absent. */
    Map<String, List<Location>> chains(Collection<String> ids);

    /** True when any plan of any organization points at the place; the answer carries no organization detail. */
    boolean usedByPlans(String id);

    /** Whether the place is active and so is each of its ancestors (false for an unknown id). */
    boolean usable(String id);

    /** Runs the work in one transaction: a failure rolls every write back. */
    <T> T inTransaction(Supplier<T> work);
}
