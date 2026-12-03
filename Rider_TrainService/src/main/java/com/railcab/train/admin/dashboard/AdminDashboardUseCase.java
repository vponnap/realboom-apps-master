package com.railcab.train.admin.dashboard;

import com.railcab.train.admin.dashboard.dto.TrainDashboardChartResponse;
import com.railcab.train.admin.dashboard.dto.TrainDashboardSummaryResponse;

/** Admin train dashboard. */
public interface AdminDashboardUseCase {

    /** @return today's metrics against yesterday, status distribution and the five latest bookings */
    TrainDashboardSummaryResponse summary();

    /**
     * @param period 7d (default), 30d or 90d
     * @return one point per day of the period
     */
    TrainDashboardChartResponse chart(String period);
}
