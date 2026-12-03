package com.railcab.franchise.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.location.PlaceCentroid;
import com.railcab.franchise.domain.location.PlaceGeometry;
import com.railcab.franchise.domain.location.PlaceGeometryStore;

/**
 * Place centres in the {@code location} columns added by V25. Like the places, they carry no organization. The narrowing query is a
 * box per place (its own radius, or its type's default) around its centre; the exact distance is left to the domain resolver.
 */
@Repository
class JdbcPlaceGeometryStore implements PlaceGeometryStore {

    /** The default radius of each type, as a SQL CASE built from the domain's table (one source of truth). */
    private static final String RADIUS_SQL = PlaceGeometry.defaultRadii().entrySet().stream()
            .map(e -> "when '" + e.getKey().name() + "' then " + e.getValue())
            .collect(Collectors.joining(" ", "coalesce(l.radius_m, case l.type ", " else " + PlaceGeometry.MAX_RADIUS_M + " end)"));

    private static final String NEAR_SQL = """
            select l.id, l.type, l.centroid_lat, l.centroid_lng, l.radius_m
            from location l
            where l.centroid_lat is not null
              and abs(l.centroid_lat - :lat) * :perDegree <= %1$s
              and abs(l.centroid_lng - :lng) * :perDegree * :cosLat <= %1$s
            order by l.id""".formatted(RADIUS_SQL);

    private static final RowMapper<PlaceCandidate> CANDIDATE = (rs, row) -> new PlaceCandidate(rs.getString("id"),
            LocationType.valueOf(rs.getString("type")), centroid(rs.getBigDecimal("centroid_lat"), rs.getBigDecimal("centroid_lng"),
            (Integer) rs.getObject("radius_m")));

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcPlaceGeometryStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public List<PlaceCandidate> near(double lat, double lng) {
        // Longitude degrees shrink towards the poles; the floor keeps the box finite (and a little wider) near them.
        double cosLat = Math.max(0.01, Math.cos(Math.toRadians(lat)));
        return jdbc.query(NEAR_SQL, new MapSqlParameterSource("lat", lat).addValue("lng", lng)
                .addValue("perDegree", PlaceGeometry.METRES_PER_DEGREE).addValue("cosLat", cosLat), CANDIDATE);
    }

    @Override
    public Map<String, PlaceCentroid> centroids(Collection<String> ids) {
        Map<String, PlaceCentroid> found = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return found;
        }
        jdbc.query("select id, centroid_lat, centroid_lng, radius_m from location where id in (:ids) and centroid_lat is not null",
                new MapSqlParameterSource("ids", ids), rs -> {
                    found.put(rs.getString("id"), centroid(rs.getBigDecimal("centroid_lat"), rs.getBigDecimal("centroid_lng"),
                            (Integer) rs.getObject("radius_m")));
                });
        return found;
    }

    @Override
    public void saveCentroid(String id, PlaceCentroid centroid) {
        int updated = jdbc.update("""
                update location set centroid_lat = :lat, centroid_lng = :lng, radius_m = :radius, version = version + 1, updated_at = :now
                where id = :id""", new MapSqlParameterSource("id", id).addValue("lat", centroid.lat()).addValue("lng", centroid.lng())
                .addValue("radius", centroid.radiusM()).addValue("now", SqlParams.now(clock)));
        if (updated == 0) {
            throw FranchiseException.notFound("Location not found: " + id);
        }
    }

    private static PlaceCentroid centroid(BigDecimal lat, BigDecimal lng, Integer radius) {
        return new PlaceCentroid(lat.doubleValue(), lng.doubleValue(), radius);
    }
}
