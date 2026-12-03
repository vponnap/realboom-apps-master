package com.rider.driverearningsservice.incentive.dto;

import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;

import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.shared.money.MoneyDefaults;

/** One incentive award; {@code bonusAmount} is {@code {code, value}} in the currency stored with it. */
public record DriverIncentiveResponse(
        String id,
        String driverId,
        String ruleName,
        String description,
        Money bonusAmount,
        String weekStartDate,
        String awardedAt,
        String status
) {
    public static DriverIncentiveResponse from(DriverIncentiveEntity incentive) {
        return new DriverIncentiveResponse(
                incentive.getId(),
                incentive.getDriverId(),
                incentive.getRuleName(),
                incentive.getDescription(),
                Money.ofNullable(incentive.getBonusAmount(), incentive.getBonusAmountCurrency() != null
                        ? incentive.getBonusAmountCurrency() : MoneyDefaults.currency()),
                incentive.getWeekStartDate() != null ? incentive.getWeekStartDate().toString() : null,
                incentive.getAwardedAt() != null ? incentive.getAwardedAt().toString() : null,
                incentive.getStatus()
        );
    }
}
