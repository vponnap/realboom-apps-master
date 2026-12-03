package com.rider.dispatchservice.dispatch.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ported verbatim (same algorithm/constants) from the monolith's
 * booking.service.DriverAcceptanceRateService — a Redis-backed exponential moving
 * average of each driver's ride-offer acceptance rate, used to nudge dispatch ranking
 * beyond pure distance.
 */
@Service
@RequiredArgsConstructor
public class DriverAcceptanceRateService {

    private final StringRedisTemplate redisTemplate;

    public double getRate(String driverId) {
        return parseRate(redisTemplate.opsForValue().get(DispatchConstants.ACCEPTANCE_RATE_KEY_PREFIX + driverId));
    }

    /** {@link #getRate} for many drivers at one Redis round trip. */
    public Map<String, Double> getRates(List<String> driverIds) {
        Map<String, Double> rates = new HashMap<>();
        if (driverIds.isEmpty()) {
            return rates;
        }
        List<String> values = redisTemplate.opsForValue().multiGet(
                driverIds.stream().map(id -> DispatchConstants.ACCEPTANCE_RATE_KEY_PREFIX + id).toList());
        for (int i = 0; i < driverIds.size(); i++) {
            rates.put(driverIds.get(i), parseRate(values == null ? null : values.get(i)));
        }
        return rates;
    }

    private static double parseRate(String value) {
        if (value == null) {
            return DispatchConstants.NEUTRAL_ACCEPTANCE_RATE;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return DispatchConstants.NEUTRAL_ACCEPTANCE_RATE;
        }
    }

    public void recordOutcome(String driverId, boolean accepted) {
        double previous = getRate(driverId);
        double outcome = accepted ? 1.0 : 0.0;
        double updated = previous * (1 - DispatchConstants.ACCEPTANCE_RATE_EMA_WEIGHT)
                + outcome * DispatchConstants.ACCEPTANCE_RATE_EMA_WEIGHT;
        redisTemplate.opsForValue().set(DispatchConstants.ACCEPTANCE_RATE_KEY_PREFIX + driverId, String.valueOf(updated),
                DispatchConstants.ACCEPTANCE_RATE_TTL);
    }
}
