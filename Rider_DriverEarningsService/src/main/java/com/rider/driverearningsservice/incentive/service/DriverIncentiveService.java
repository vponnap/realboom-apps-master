package com.rider.driverearningsservice.incentive.service;

import com.rider.driverearningsservice.client.CustomerServiceClient;
import com.rider.driverearningsservice.client.RideServiceClient;
import com.rider.driverearningsservice.client.dto.RideStatuses;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.earnings.service.DriverEarningsProperties;
import com.rider.driverearningsservice.earnings.service.EarningsCalculator;
import com.rider.driverearningsservice.incentive.IncentiveConstants;
import com.rider.driverearningsservice.incentive.dto.DriverIncentiveResponse;
import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;
import com.rider.driverearningsservice.incentive.repository.DriverIncentiveRepository;
import com.rider.driverearningsservice.incentive.rule.DriverIncentiveContext;
import com.rider.driverearningsservice.incentive.rule.IncentiveRule;
import com.rider.driverearningsservice.incentive.rule.IncentiveRuleRegistry;
import com.rider.driverearningsservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ported from Rider_BookingsAPI's driver/incentive/DriverIncentiveService, with the context
 * built from real data instead of the monolith's two bugs (hardcoded averageRating=4.0, and
 * tripsWithoutCancellation accidentally reusing tripsThisWeek) — see DriverIncentiveContext's
 * javadoc, and this session's explicit direction to fix both rather than port them as-is.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverIncentiveService {

    private final DriverIncentiveRepository incentiveRepository;
    private final IncentiveRuleRegistry ruleRegistry;
    private final RideServiceClient rideServiceClient;
    private final CustomerServiceClient customerServiceClient;
    private final EarningsCalculator earningsCalculator;
    private final DriverEarningsProperties properties;

    @Transactional
    public List<DriverIncentiveResponse> calculateAndAwardIncentives(String driverId, String authorizationHeader) {
        LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
        DriverIncentiveContext ctx = buildContext(driverId, weekStart, authorizationHeader);

        List<DriverIncentiveEntity> existing = incentiveRepository.findByDriverIdAndWeekStartDate(driverId, weekStart);
        Set<String> alreadyAwardedRules = existing.stream().map(DriverIncentiveEntity::getRuleName).collect(Collectors.toSet());

        List<DriverIncentiveResponse> newlyAwarded = new ArrayList<>();
        for (IncentiveRule rule : ruleRegistry.getRules()) {
            if (rule.isEligible(ctx) && !alreadyAwardedRules.contains(rule.getRuleName())) {
                BigDecimal bonus = rule.calculateBonus(ctx);
                DriverIncentiveEntity incentive = DriverIncentiveEntity.builder()
                        .id(UUID.randomUUID().toString())
                        .driverId(driverId)
                        .tenantId(TenantAccess.stamp())
                        .ruleName(rule.getRuleName())
                        .description(rule.getDescription())
                        .bonusAmount(bonus)
                        .bonusAmountCurrency(properties.getCurrency())
                        .weekStartDate(weekStart)
                        .awardedAt(LocalDateTime.now())
                        .status(IncentiveConstants.STATUS_PENDING)
                        .build();
                DriverIncentiveEntity saved = incentiveRepository.save(incentive);
                newlyAwarded.add(DriverIncentiveResponse.from(saved));
                log.info("Awarded incentive {} to driverId={} bonus={}", rule.getRuleName(), driverId, bonus);
            }
        }
        return newlyAwarded;
    }

    public List<DriverIncentiveResponse> getDriverIncentives(String driverId) {
        return incentiveRepository.findByDriverId(driverId).stream().map(DriverIncentiveResponse::from).toList();
    }

    public List<DriverIncentiveResponse> getWeeklyIncentives(String driverId, LocalDate weekStart) {
        return incentiveRepository.findByDriverIdAndWeekStartDate(driverId, weekStart).stream()
                .map(DriverIncentiveResponse::from).toList();
    }

    private DriverIncentiveContext buildContext(String driverId, LocalDate weekStart, String authorizationHeader) {
        List<RideSummary> completed = earningsCalculator.completedRides(driverId, authorizationHeader);
        int tripsThisWeek = (int) completed.stream()
                .filter(r -> earningsCalculator.isOnOrAfter(r, weekStart.atStartOfDay()))
                .count();

        double averageRating = customerServiceClient.getDriverRatingSummary(driverId, authorizationHeader).averageRating();

        int tripsWithoutCancellation = countTripsSinceLastCancellation(driverId, authorizationHeader);

        return new DriverIncentiveContext(driverId, tripsThisWeek, averageRating, tripsWithoutCancellation, weekStart);
    }

    /**
     * Real streak, replacing the monolith's bug (see DriverIncentiveContext's javadoc): walks
     * the driver's full ride history most-recent-first and counts completed-like rides until
     * hitting a cancellation (or running out of history).
     */
    private int countTripsSinceLastCancellation(String driverId, String authorizationHeader) {
        List<RideSummary> all = rideServiceClient.getDriverRideHistory(driverId, authorizationHeader);
        List<RideSummary> sorted = all.stream()
                .filter(r -> r.createdAt() != null)
                .sorted(Comparator.comparing(RideSummary::createdAt, Comparator.reverseOrder()))
                .toList();

        int streak = 0;
        for (RideSummary ride : sorted) {
            if (RideStatuses.CANCELLED.equals(ride.status())) {
                break;
            }
            if (RideStatuses.COMPLETED_LIKE.contains(ride.status())) {
                streak++;
            }
        }
        return streak;
    }
}
