package com.rider.driverearningsservice.earnings.dto;

import com.rider.driverearningsservice.shared.money.Money;

/**
 * Field names kept snake_case to match the monolith's Rider_BookingsAPI shape exactly
 * (DriverEarningsResponse / dashboard_models.dart's EarningsSummary.fromJson already reads
 * these). Every amount is a {@link Money} ({@code {code, value}}) in the deployment currency.
 *
 * <p>A ride's net and platform fee come only from its own split, fixed by Rider_RideService from the central commission plan;
 * this service never estimates one. A finished ride whose split is not fixed yet is "pending split":
 * <ul>
 *   <li>{@code daily/weekly/monthly_earnings} (gross) include it;</li>
 *   <li>{@code net_*_earnings}, {@code platform_fee_monthly} and {@code available_for_payout} do not, until its split is fixed;</li>
 *   <li>{@code pending_split_daily/weekly/monthly} are the gross fares of such rides in each period (zero when none);</li>
 *   <li>{@code pending_split_rides} is how many of the driver's finished rides (all time) are still pending split.</li>
 * </ul>
 */
public record DriverEarningsResponse(
        Money daily_earnings,
        Money weekly_earnings,
        Money monthly_earnings,
        Money net_daily_earnings,
        Money net_weekly_earnings,
        Money net_monthly_earnings,
        Money platform_fee_monthly,
        Money available_for_payout,
        Money pending_split_daily,
        Money pending_split_weekly,
        Money pending_split_monthly,
        long pending_split_rides
) {
}
