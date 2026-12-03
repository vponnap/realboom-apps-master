package com.rider.rideservice.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rider.rideservice.client.SaleSplitClient;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitAnswer;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitRequest;
import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Test double of Rider_FranchiseService's sale split: a commission plan ("plan-10", version 1) in force for every organization
 * that gives the platform 10% of the gross and the driver the rest. The percentage lives in this stand-in for the central plan
 * only; the ride service itself never computes one.
 */
final class TenPercentPlan {

    private static final BigDecimal PLATFORM_PERCENT = new BigDecimal("10");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private TenPercentPlan() {
    }

    /** A split client answering every request with the 10% plan. */
    static SaleSplitClient client() {
        SaleSplitClient client = mock(SaleSplitClient.class);
        when(client.split(any())).thenAnswer(call -> Optional.of(answer(call.getArgument(0))));
        return client;
    }

    private static SplitAnswer answer(SplitRequest request) {
        Money gross = request.gross();
        BigDecimal fee = gross.value().multiply(PLATFORM_PERCENT).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        return new SplitAnswer("plan-10", 1, "ORGANIZATION", gross, new Money(gross.code(), fee),
                new Money(gross.code(), gross.value().subtract(fee)));
    }
}
