package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.RouteProperties;
import com.rider.locationservice.maps.dto.RouteResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Route summary cache: rounded keys per provider, configurable lifetime, estimates never cached, fails open. */
@SuppressWarnings("unchecked")
class RouteSummaryCacheTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private RouteProperties routeProperties;
    private MapsProperties mapsProperties;
    private RouteSummaryCache cache;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        routeProperties = new RouteProperties();
        mapsProperties = new MapsProperties();
        cache = new RouteSummaryCache(redis, routeProperties, mapsProperties);
    }

    private static RouteResponse route(double km, double min) {
        return RouteResponse.builder().distanceKm(km).durationMinutes(min).geometry(List.of()).build();
    }

    @Test
    void keyRoundsCoordinatesAndNamesTheProvider() {
        assertThat(cache.key(17.123449, 78.98765, -1.00004, 0.5))
                .isEqualTo("route:summary:osrm:17.1234,78.9877;-1.0000,0.5000");
        mapsProperties.setRouteProvider(" Google ");
        routeProperties.getCache().setCoordinateDecimals(2);
        assertThat(cache.key(17.126, 78.0, 1.0, 2.0)).isEqualTo("route:summary:google:17.13,78.00;1.00,2.00");
    }

    @Test
    void nearbyPointsShareAnEntry() {
        assertThat(cache.key(17.12341, 78.0, 1.0, 2.0)).isEqualTo(cache.key(17.12344, 78.0, 1.0, 2.0));
    }

    @Test
    void putStoresDistanceAndDurationWithTheConfiguredLifetime() {
        routeProperties.getCache().setTtl(Duration.ofMinutes(3));

        cache.put(1.0, 2.0, 3.0, 4.0, route(5.25, 9.5));

        verify(values).set("route:summary:osrm:1.0000,2.0000;3.0000,4.0000", "5.25,9.5", Duration.ofMinutes(3));
    }

    @Test
    void defaultLifetimeIsTenMinutes() {
        assertThat(routeProperties.getCache().getTtl()).isEqualTo(Duration.ofMinutes(10));
        assertThat(routeProperties.getCallTimeoutMs()).isLessThan(3000);
    }

    @Test
    void findReturnsTheCachedDistanceAndDuration() {
        when(values.get("route:summary:osrm:1.0000,2.0000;3.0000,4.0000")).thenReturn("5.25,9.5");

        RouteResponse found = cache.find(1.0, 2.0, 3.0, 4.0).orElseThrow();

        assertThat(found.getDistanceKm()).isEqualTo(5.25);
        assertThat(found.getDurationMinutes()).isEqualTo(9.5);
        assertThat(found.getGeometry()).isEmpty();
        assertThat(found.isEstimated()).isFalse();
    }

    @Test
    void missingOrCorruptEntryIsAMiss() {
        when(values.get(anyString())).thenReturn(null);
        assertThat(cache.find(1.0, 2.0, 3.0, 4.0)).isEmpty();

        when(values.get(anyString())).thenReturn("garbage");
        assertThat(cache.find(1.0, 2.0, 3.0, 4.0)).isEmpty();

        when(values.get(anyString())).thenReturn("x,y");
        assertThat(cache.find(1.0, 2.0, 3.0, 4.0)).isEmpty();
    }

    @Test
    void estimatesAndIncompleteRoutesAreNotCached() {
        cache.put(1.0, 2.0, 3.0, 4.0, RouteMath.haversineFallback(1.0, 2.0, 3.0, 4.0));
        cache.put(1.0, 2.0, 3.0, 4.0, RouteResponse.builder().distanceKm(1.0).build());
        cache.put(1.0, 2.0, 3.0, 4.0, null);

        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void disabledCacheNeverTouchesRedis() {
        routeProperties.getCache().setEnabled(false);

        assertThat(cache.find(1.0, 2.0, 3.0, 4.0)).isEmpty();
        cache.put(1.0, 2.0, 3.0, 4.0, route(1.0, 1.0));

        verifyNoInteractions(redis);
    }

    @Test
    void redisFailuresAreSwallowed() {
        when(values.get(anyString())).thenThrow(new IllegalStateException("redis down"));
        doThrow(new IllegalStateException("redis down")).when(values).set(anyString(), anyString(), any(Duration.class));

        assertThat(cache.find(1.0, 2.0, 3.0, 4.0)).isEmpty();
        cache.put(1.0, 2.0, 3.0, 4.0, route(1.0, 1.0));
    }
}
