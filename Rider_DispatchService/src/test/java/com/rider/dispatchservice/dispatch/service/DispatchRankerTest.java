package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.dispatch.dto.NearbyDriverCandidate;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test for the acceptance-rate-weighted ranking logic ported from the monolith's
 * RideDispatchServiceTest (byDispatchScore()). Fully portable without live infra:
 * DriverAcceptanceRateService is mocked instead of backed by a real Redis instance,
 * and DispatchProperties is instantiated directly since it is a plain POJO.
 */
class DispatchRankerTest {

    private static final double INFLUENCE_KM = 2.0;

    private final DriverAcceptanceRateService acceptanceRateService = mock(DriverAcceptanceRateService.class);

    private DispatchRanker ranker() {
        DispatchProperties properties = new DispatchProperties();
        properties.setAcceptanceRateInfluenceKm(INFLUENCE_KM);
        return new DispatchRanker(acceptanceRateService, new DispatchSettings(properties));
    }

    private static NearbyDriverCandidate candidate(String id, double distanceKm) {
        return NearbyDriverCandidate.builder().driverId(id).distanceKm(distanceKm).build();
    }

    private static List<String> ids(List<NearbyDriverCandidate> candidates) {
        return candidates.stream().map(NearbyDriverCandidate::getDriverId).toList();
    }

    @Test
    void closerButLowerAcceptanceRateDriverCanBeOutrankedByFartherHighAcceptanceRateDriver() {
        when(acceptanceRateService.getRates(anyList()))
                .thenReturn(Map.of("low-acceptance-driver", 0.1, "high-acceptance-driver", 0.9));

        // low: 1.0 - (0.1-0.5)*2.0 = 1.0 + 0.8 = 1.8
        // high: 1.5 - (0.9-0.5)*2.0 = 1.5 - 0.8 = 0.7
        // -> the farther, more reliable driver should rank first.
        List<NearbyDriverCandidate> ranked = ranker().rank(
                List.of(candidate("low-acceptance-driver", 1.0), candidate("high-acceptance-driver", 1.5)), null, null);

        assertThat(ids(ranked)).containsExactly("high-acceptance-driver", "low-acceptance-driver");
    }

    @Test
    void influenceIsBoundedAndNeverFlipsAGenuinelyDistantCandidateAheadOfAVeryCloseOne() {
        when(acceptanceRateService.getRates(anyList()))
                .thenReturn(Map.of("very-close-driver", 0.0, "far-driver", 1.0)); // worst and best possible rates

        List<NearbyDriverCandidate> ranked = ranker().rank(
                List.of(candidate("far-driver", 10.0), candidate("very-close-driver", 0.5)), null, null);

        // Even at max +/-2km influence, a 10km candidate never beats a 0.5km one.
        assertThat(ids(ranked)).containsExactly("very-close-driver", "far-driver");
    }

    @Test
    void neutralAcceptanceRateFallsBackToPureDistanceOrdering() {
        when(acceptanceRateService.getRates(anyList())).thenReturn(Map.of("driver-a", 0.5, "driver-b", 0.5));

        List<NearbyDriverCandidate> ranked = ranker().rank(List.of(candidate("driver-a", 3.0), candidate("driver-b", 1.0)), null, null);

        assertThat(ids(ranked)).containsExactly("driver-b", "driver-a");
    }

    @Test
    void aDriverWithNoRateCountsAsNeutral() {
        when(acceptanceRateService.getRates(anyList())).thenReturn(Map.of("reliable", 1.0));

        // no-history: 1.5 - 0; reliable: 2.0 - (1.0-0.5)*2.0 = 1.0
        List<NearbyDriverCandidate> ranked = ranker().rank(List.of(candidate("no-history", 1.5), candidate("reliable", 2.0)), null, null);

        assertThat(ids(ranked)).containsExactly("reliable", "no-history");
    }

    /** The order the ranker gave when the comparator read each rate during the sort; kept here as the reference. */
    @Test
    void theOrderIsTheSameAsSortingWithThePerComparisonScore() {
        for (int seed = 0; seed < 50; seed++) {
            Random random = new Random(seed);
            List<NearbyDriverCandidate> candidates = new ArrayList<>();
            Map<String, Double> rates = new HashMap<>();
            for (int i = 0; i < 120; i++) {
                String id = "d" + i;
                // few distinct values, so plenty of equal scores: their relative order must hold too
                candidates.add(candidate(id, random.nextInt(40) / 4.0));
                rates.put(id, random.nextInt(5) / 4.0);
            }
            when(acceptanceRateService.getRates(anyList())).thenReturn(rates);
            Comparator<NearbyDriverCandidate> reference = Comparator.comparingDouble(candidate ->
                    candidate.getDistanceKm() - (rates.get(candidate.getDriverId()) - 0.5) * INFLUENCE_KM);

            List<NearbyDriverCandidate> expected = candidates.stream().sorted(reference).toList();

            assertThat(ids(ranker().rank(candidates, null, null))).as("seed %d", seed).isEqualTo(ids(expected));
        }
    }

    @Test
    void ratesAreReadOnceInBulkNeverPerComparison() {
        when(acceptanceRateService.getRates(anyList())).thenReturn(Map.of("a", 0.5, "b", 0.5, "c", 0.5));

        ranker().rank(List.of(candidate("a", 3), candidate("b", 2), candidate("c", 1)), null, null);

        verify(acceptanceRateService, times(1)).getRates(any());
        verify(acceptanceRateService, never()).getRate(anyString());
    }
}
