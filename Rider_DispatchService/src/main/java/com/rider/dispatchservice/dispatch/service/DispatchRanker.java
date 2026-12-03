package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.dispatch.dto.NearbyDriverCandidate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ranks nearby driver candidates by distance adjusted for each driver's acceptance-rate
 * history — ported from RideDispatchService.byDispatchScore() in the monolith. A driver
 * with a consistently high acceptance rate effectively gets up to
 * acceptanceRateInfluenceKm "closer"; a consistently low one gets up to that far
 * "farther" — bounded so this only re-orders close calls, never overrides a genuinely
 * distant candidate. Pulled out as its own small component (rather than inlined in
 * DispatchService) so the ranking math can be unit-tested without any Postgres/Redis
 * HTTP infra.
 */
@Component
@RequiredArgsConstructor
public class DispatchRanker {

    private final DriverAcceptanceRateService acceptanceRateService;
    private final DispatchSettings dispatchSettings;

    /**
     * Candidates best first. Every score is worked out once, up front, from one bulk read of the acceptance rates, and
     * candidates with equal scores keep their order.
     *
     * @param cityCode the ride's city, for a city value of the acceptance-rate influence; null for none
     * @param tenantId the ride's organization (passed explicitly: consumer and scheduler threads have none)
     */
    public List<NearbyDriverCandidate> rank(List<NearbyDriverCandidate> candidates, String cityCode, String tenantId) {
        double influenceKm = dispatchSettings.acceptanceRateInfluenceKm(cityCode, tenantId);
        Map<String, Double> rates = acceptanceRateService.getRates(
                candidates.stream().map(NearbyDriverCandidate::getDriverId).toList());
        Map<NearbyDriverCandidate, Double> scores = new IdentityHashMap<>();
        for (NearbyDriverCandidate candidate : candidates) {
            double rate = rates.getOrDefault(candidate.getDriverId(), DispatchConstants.NEUTRAL_ACCEPTANCE_RATE);
            scores.put(candidate, score(candidate, rate, influenceKm));
        }
        return candidates.stream().sorted(Comparator.comparingDouble(scores::get)).toList();
    }

    private static double score(NearbyDriverCandidate candidate, double acceptanceRate, double influenceKm) {
        return candidate.getDistanceKm() - (acceptanceRate - DispatchConstants.NEUTRAL_ACCEPTANCE_RATE) * influenceKm;
    }
}
