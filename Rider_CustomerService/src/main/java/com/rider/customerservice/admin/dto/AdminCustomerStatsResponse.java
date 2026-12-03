package com.rider.customerservice.admin.dto;

import java.util.List;

public record AdminCustomerStatsResponse(long total, long active, long suspended, long banned,
                                         List<MonthlyCount> monthly) {

    /** month = "yyyy-MM"; cumulative = customers created up to the end of that month. */
    public record MonthlyCount(String month, long newCustomers, long cumulative) {
    }
}
