package com.railcab.franchise.application;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationConstants;
import com.railcab.franchise.domain.location.LocationCsvParser;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationRules;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.location.LocationStore.Key;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.location.PlaceCentroid;
import com.railcab.franchise.domain.location.PlaceGeometryStore;

/**
 * Validates and applies a locations import. Rules per row: the country, type, code and name are valid; a parent is given as type and
 * code together and must exist (in the reference or earlier or later in the same file), be a type this type accepts, be in the same
 * country and not be inactive under an active child; the same country, type and code is not repeated in the file; a place used by
 * franchise plans is not deactivated. A blank parent leaves an existing place's parent unchanged, a blank active leaves it unchanged
 * (and a new place active). A place is refused when another place of the same type and name is already under the same parent (in the
 * reference or in the file) with a different code, so one town is never listed twice under two code schemes; a row that keeps the
 * name and parent of a stored place is not checked, so a re-import of the same file stays safe. The write is one transaction,
 * parents before children. Optional {@code latitude}/{@code longitude} (both or neither) and {@code radius_m} set the place's approximate
 * centre (V25, used to find the place of a map point); blank leaves a stored centre as it is, and a row that only changes the centre
 * counts as updated.
 */
@Service
public class LocationImportService implements LocationImportUseCase {

    private static final Set<String> YES = Set.of("true", "1", "yes", "y", "t");
    private static final Set<String> NO = Set.of("false", "0", "no", "n", "f");

    private final LocationStore locations;
    private final AuditRecorder audit;
    /** The place centres; null (tests of the plain import) refuses rows that carry a centre. */
    private final PlaceGeometryStore geometry;

    public LocationImportService(LocationStore locations, AuditRecorder audit) {
        this(locations, audit, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LocationImportService(LocationStore locations, AuditRecorder audit, PlaceGeometryStore geometry) {
        this.locations = locations;
        this.audit = audit;
        this.geometry = geometry;
    }

    @Override
    public Result importCsv(String tenantId, String actorUserId, String csv, boolean dryRun) {
        return importRows(tenantId, actorUserId, LocationCsvParser.parse(csv), dryRun);
    }

    @Override
    public Result importRows(String tenantId, String actorUserId, List<LocationCsvParser.Row> rows, boolean dryRun) {
        if (rows == null || rows.isEmpty()) {
            throw FranchiseException.invalid("There are no rows to import");
        }
        if (rows.size() > LocationConstants.IMPORT_MAX_ROWS) {
            throw FranchiseException.invalid("Too many rows: at most " + LocationConstants.IMPORT_MAX_ROWS + " per import; split the file");
        }
        Supplier<Result> work = () -> run(rows, dryRun);
        Result result = dryRun ? work.get() : locations.inTransaction(work);
        if (result.applied()) {
            audit.record(new AuditRecorder.Change(tenantId, actorUserId, "LOCATION_IMPORTED", LocationConstants.AUDIT_LOCATION_IMPORT,
                    "import", null, Map.of("rows", result.totalRows(), "created", result.created(), "updated", result.updated(),
                            "skipped", result.skipped())));
        }
        return result;
    }

    // ---- one run ---------------------------------------------------------------------------------------------------------------

    private enum Action { CREATE, UPDATE, SKIP }

    private static final class Item {
        final LocationCsvParser.Row row;
        final Key key;
        final String name;
        final Key parentKey;
        final Boolean active;
        final PlaceCentroid centroid;
        Location existing;
        PlaceCentroid existingCentroid;
        Action action;

        Item(LocationCsvParser.Row row, Key key, String name, Key parentKey, Boolean active, PlaceCentroid centroid) {
            this.row = row;
            this.key = key;
            this.name = name;
            this.parentKey = parentKey;
            this.active = active;
            this.centroid = centroid;
        }

        boolean centroidChanges() {
            return centroid != null && !centroid.equals(existingCentroid);
        }

        boolean finalActive() {
            return active != null ? active : existing == null || existing.active();
        }
    }

    private Result run(List<LocationCsvParser.Row> rows, boolean dryRun) {
        List<RowError> errors = new ArrayList<>();
        Map<Key, Item> items = new LinkedHashMap<>();
        Map<Key, Integer> seenAt = new HashMap<>();
        Set<Key> rejected = new HashSet<>();
        for (LocationCsvParser.Row row : rows) {
            Item item = parseRow(row, errors);
            if (item == null) {
                continue;
            }
            Integer first = seenAt.putIfAbsent(item.key, row.number());
            if (first != null) {
                errors.add(new RowError(row.number(), row.line(), "code", "The same country, type and code is already in row " + first));
                continue;
            }
            items.put(item.key, item);
        }
        Set<Key> wanted = new HashSet<>(items.keySet());
        items.values().forEach(i -> {
            if (i.parentKey != null) {
                wanted.add(i.parentKey);
            }
        });
        Map<Key, Location> existing = locations.findByKeys(wanted);
        items.values().forEach(i -> i.existing = existing.get(i.key));
        loadExistingCentroids(items);
        rejectRepeatedNamesInFile(items, existing, errors, rejected);

        for (Item item : items.values()) {
            if (rejected.contains(item.key)) {
                continue;
            }
            if (!check(item, items, existing, errors)) {
                rejected.add(item.key);
            }
        }
        int created = 0;
        int updated = 0;
        int skipped = 0;
        for (Item item : items.values()) {
            if (rejected.contains(item.key)) {
                continue;
            }
            switch (item.action) {
                case CREATE -> created++;
                case UPDATE -> updated++;
                case SKIP -> skipped++;
            }
        }
        boolean apply = !dryRun && errors.isEmpty();
        if (apply) {
            write(items);
        }
        errors.sort(Comparator.comparingInt(RowError::row));
        List<RowError> listed = errors.size() > LocationConstants.IMPORT_MAX_ERRORS_LISTED
                ? errors.subList(0, LocationConstants.IMPORT_MAX_ERRORS_LISTED) : errors;
        return new Result(dryRun, apply, rows.size(), created, updated, skipped, errors.size(), listed.size() < errors.size(), List.copyOf(listed));
    }

    /** The stored centre of each place the file names with a centre, so a row that only repeats it is not counted as a change. */
    private void loadExistingCentroids(Map<Key, Item> items) {
        List<String> ids = items.values().stream().filter(i -> i.centroid != null && i.existing != null).map(i -> i.existing.id()).toList();
        if (geometry == null || ids.isEmpty()) {
            return;
        }
        Map<String, PlaceCentroid> stored = geometry.centroids(ids);
        items.values().forEach(i -> {
            if (i.existing != null) {
                i.existingCentroid = stored.get(i.existing.id());
            }
        });
    }

    /** Two rows of the file with the same country, type, parent and name (and so different codes): the later one is an error. */
    private void rejectRepeatedNamesInFile(Map<Key, Item> items, Map<Key, Location> existing, List<RowError> errors, Set<Key> rejected) {
        Map<String, Item> firstByName = new HashMap<>();
        for (Item item : items.values()) {
            String parentRef = "none";
            if (item.parentKey != null) {
                Location stored = existing.get(item.parentKey);
                parentRef = stored != null ? "id:" + stored.id() : "key:" + item.parentKey;
            } else if (item.existing != null && item.existing.parent() != null) {
                parentRef = "id:" + item.existing.parent().id();
            }
            String identity = item.key.countryCode() + "|" + item.key.type() + "|" + parentRef + "|" + LocationRules.nameKey(item.name);
            Item first = firstByName.putIfAbsent(identity, item);
            if (first != null) {
                errors.add(new RowError(item.row.number(), item.row.line(), "name", "The same " + item.key.type().name().toLowerCase(Locale.ROOT)
                        + " name is already in row " + first.row.number() + " under the same parent"));
                rejected.add(item.key);
            }
        }
    }

    /** False (with the error recorded) when a stored place of the same type and name is under the item's parent, other than the item itself. */
    private boolean noStoredPlaceWithSameName(Item item, Location storedParent, List<RowError> errors) {
        if (item.parentKey != null && storedParent == null) {
            return true;  // the parent is new in this file, so nothing stored can be under it yet
        }
        Location parent = item.parentKey != null ? storedParent : item.existing == null ? null : parentOf(item.existing);
        Optional<Location> same = locations.findSameName(item.key.countryCode(), item.key.type(), parent == null ? null : parent.id(), item.name,
                item.existing == null ? null : item.existing.id());
        if (same.isEmpty()) {
            return true;
        }
        errors.add(new RowError(item.row.number(), item.row.line(), "name", LocationRules.duplicateName(item.key.type(), item.name,
                parent == null || parent.name() == null || parent.name().isBlank() ? null : parent.name(), same.get().code()).getMessage()));
        return false;
    }

    private Location parentOf(Location place) {
        return place.parent() == null ? null : locations.find(place.parent().id()).orElse(null);
    }

    /** Reads one row into an item, recording what is wrong with it; null when it cannot be used. */
    private Item parseRow(LocationCsvParser.Row row, List<RowError> errors) {
        int before = errors.size();
        String country = field(row, "country_code", errors, () -> LocationRules.country(row.countryCode()));
        LocationType type = field(row, "type", errors, () -> LocationRules.type(row.type()));
        String code = field(row, "code", errors, () -> LocationRules.codeFor(type, country, row.code()));
        String name = field(row, "name", errors, () -> LocationRules.name(row.name()));
        Boolean active = field(row, "active", errors, () -> parseActive(row.active()));
        PlaceCentroid centroid = parseCentroid(row, errors);
        Key parentKey = null;
        boolean hasParentType = !row.parentType().isBlank();
        boolean hasParentCode = !row.parentCode().isBlank();
        if (hasParentType != hasParentCode) {
            errors.add(new RowError(row.number(), row.line(), hasParentType ? "parent_code" : "parent_type",
                    "Give both the parent type and the parent code, or neither"));
        } else if (hasParentType) {
            LocationType parentType = field(row, "parent_type", errors, () -> LocationRules.type(row.parentType()));
            String parentCode = field(row, "parent_code", errors, () -> LocationRules.code(row.parentCode()));
            if (country != null && parentType != null && parentCode != null) {
                parentKey = new Key(country, parentType, parentCode);
            }
        }
        if (errors.size() > before || country == null || type == null || code == null || name == null) {
            return null;
        }
        return new Item(row, new Key(country, type, code), name, parentKey, active, centroid);
    }

    /** Checks an item against its parent and the stored place; false (with the error recorded) when it cannot be applied. */
    private boolean check(Item item, Map<Key, Item> items, Map<Key, Location> existing, List<RowError> errors) {
        LocationCsvParser.Row row = item.row;
        Location storedParent = null;
        Item fileParent = null;
        if (item.parentKey != null) {
            fileParent = items.get(item.parentKey);
            storedParent = existing.get(item.parentKey);
            if (fileParent == null && storedParent == null) {
                errors.add(new RowError(row.number(), row.line(), "parent_code", "The parent " + item.parentKey.type() + " "
                        + item.parentKey.code() + " is not in the file and not in the reference"));
                return false;
            }
            try {
                LocationRules.checkParent(item.key.type(), item.key.countryCode(), item.parentKey.type(), item.parentKey.countryCode());
            } catch (FranchiseException e) {
                errors.add(new RowError(row.number(), row.line(), "parent_type", e.getMessage()));
                return false;
            }
            boolean parentActive = fileParent != null ? fileParent.finalActive() : storedParent.active();
            if (item.finalActive() && !parentActive) {
                errors.add(new RowError(row.number(), row.line(), "parent_code", "The parent is not active, so an active place cannot go under it"));
                return false;
            }
        }
        if (item.existing == null) {
            if (!noStoredPlaceWithSameName(item, storedParent, errors)) {
                return false;
            }
            item.action = Action.CREATE;
            return true;
        }
        if (item.existing.active() && !item.finalActive() && locations.usedByPlans(item.existing.id())) {
            errors.add(new RowError(row.number(), row.line(), "active", LocationConstants.IN_USE_MESSAGE));
            return false;
        }
        boolean sameParent = item.parentKey == null
                || (storedParent != null && item.existing.parent() != null && storedParent.id().equals(item.existing.parent().id()));
        boolean unchanged = item.name.equals(item.existing.name()) && sameParent && item.finalActive() == item.existing.active();
        boolean renamedOrMoved = !LocationRules.nameKey(item.name).equals(LocationRules.nameKey(item.existing.name())) || !sameParent;
        if (!unchanged && renamedOrMoved && !noStoredPlaceWithSameName(item, storedParent, errors)) {
            return false;
        }
        item.action = unchanged && !item.centroidChanges() ? Action.SKIP : Action.UPDATE;
        return true;
    }

    private void write(Map<Key, Item> items) {
        Map<Key, String> ids = new HashMap<>();
        items.values().forEach(i -> {
            if (i.existing != null) {
                ids.put(i.key, i.existing.id());
            }
        });
        List<Item> ordered = items.values().stream().filter(i -> i.action != Action.SKIP)
                .sorted(Comparator.comparingInt((Item i) -> i.key.type().rank()).thenComparingInt(i -> i.row.number())).toList();
        // A parent that was only looked up (not in the file) is already in the reference; its id comes from the stored place.
        for (Item item : ordered) {
            LocationRef parent = null;
            if (item.parentKey != null) {
                String parentId = ids.get(item.parentKey);
                if (parentId == null) {
                    parentId = locations.findByKey(item.parentKey).orElseThrow().id();
                    ids.put(item.parentKey, parentId);
                }
                parent = new LocationRef(parentId, item.parentKey.type(), item.parentKey.code(), "");
            } else if (item.existing != null) {
                parent = item.existing.parent();
            }
            String id;
            if (item.action == Action.CREATE) {
                Location saved = locations.insert(new Location(null, item.key.countryCode(), item.key.type(), item.key.code(), item.name, parent,
                        item.finalActive(), 0, 0, null, null));
                id = saved.id();
                ids.put(item.key, id);
            } else {
                id = item.existing.id();
                locations.update(new Location(id, item.key.countryCode(), item.key.type(), item.key.code(), item.name, parent,
                        item.finalActive(), item.existing.sortOrder(), item.existing.version(), null, null), item.existing.version());
            }
            if (item.centroidChanges()) {
                geometry.saveCentroid(id, item.centroid);
            }
        }
    }

    private static <T> T field(LocationCsvParser.Row row, String column, List<RowError> errors, Supplier<T> read) {
        try {
            return read.get();
        } catch (FranchiseException e) {
            errors.add(new RowError(row.number(), row.line(), column, e.getMessage()));
            return null;
        }
    }

    /** The row's centre: latitude and longitude together (or neither), radius_m only with them. Null when the row has none. */
    private PlaceCentroid parseCentroid(LocationCsvParser.Row row, List<RowError> errors) {
        String lat = row.latitude() == null ? "" : row.latitude().trim();
        String lng = row.longitude() == null ? "" : row.longitude().trim();
        String radius = row.radiusM() == null ? "" : row.radiusM().trim();
        if (lat.isEmpty() && lng.isEmpty()) {
            if (!radius.isEmpty()) {
                errors.add(new RowError(row.number(), row.line(), "radius_m", "Give the latitude and longitude with the radius"));
            }
            return null;
        }
        if (lat.isEmpty() || lng.isEmpty()) {
            errors.add(new RowError(row.number(), row.line(), lat.isEmpty() ? "latitude" : "longitude",
                    "Give both the latitude and the longitude, or neither"));
            return null;
        }
        if (geometry == null) {
            errors.add(new RowError(row.number(), row.line(), "latitude", "Place centres are not available in this setup"));
            return null;
        }
        int before = errors.size();
        Double latitude = field(row, "latitude", errors, () -> number(lat, "latitude"));
        Double longitude = field(row, "longitude", errors, () -> number(lng, "longitude"));
        Integer radiusM = radius.isEmpty() ? null : field(row, "radius_m", errors, () -> wholeNumber(radius));
        if (errors.size() > before) {
            return null;
        }
        try {
            return new PlaceCentroid(latitude, longitude, radiusM);
        } catch (FranchiseException e) {
            // The message starts with the column at fault (latitude, longitude or radius_m).
            String column = e.getMessage().substring(0, Math.max(0, e.getMessage().indexOf(' ')));
            errors.add(new RowError(row.number(), row.line(), column.isEmpty() ? "latitude" : column, e.getMessage()));
            return null;
        }
    }

    private static Double number(String text, String what) {
        try {
            return Double.valueOf(text);
        } catch (NumberFormatException e) {
            throw FranchiseException.invalid(what + " must be a number in degrees, for example 17.385");
        }
    }

    private static Integer wholeNumber(String text) {
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            throw FranchiseException.invalid("radius_m must be a whole number of metres");
        }
    }

    private static Boolean parseActive(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (YES.contains(v)) {
            return Boolean.TRUE;
        }
        if (NO.contains(v)) {
            return Boolean.FALSE;
        }
        throw FranchiseException.invalid("active must be true or false");
    }
}
