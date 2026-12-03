package com.railcab.train.admin.dashboard.dto;

import com.railcab.train.common.money.Money;
import com.railcab.train.admin.booking.dto.PassengerItem;

import java.math.BigDecimal;
import java.util.List;

/** Today's numbers, the status distribution and the latest bookings for the train dashboard. */
public record TrainDashboardSummaryResponse(Metrics metrics, List<StatusDistributionItem> statusDistribution,
                                            List<RecentActivityItem> recentActivity) {

    /** Headline metrics; deltas are percentage changes against yesterday. */
    public record Metrics(long bookingsToday, double bookingsTodayDelta, Money revenueToday,
                          double revenueTodayDelta, long activeUsers, double activeUsersDelta, double successRate,
                          double successRateDelta, long pendingBookings, long failedBookings, long refundsToday,
                          long pendingTdrs) {
    }

    /** One slice of the status chart. */
    public record StatusDistributionItem(String name, long value) {
    }

    /**
     * A recent booking. Passenger identity numbers are blanked: this list is for glancing, the booking
     * detail shows them.
     */
    public record RecentActivityItem(String id, String pnr, String userName, String userPhone, String userId,
                                     String trainNumber, String trainName, String journeyDate, String from,
                                     String fromName, String to, String toName, String travelClass,
                                     List<PassengerItem> passengers, Money amount, Fare fare,
                                     String paymentStatus, String paymentMethod, String transactionId,
                                     String bookingStatus, String bookingDate, String irctcUser, String irctcTxnId,
                                     String boardingPoint, int distance, String quota) {

        /** Fare split of a recent booking. */
        public record Fare(Money base, Money reservation, Money gst, Money irctcCharge,
                           Money ourCharge) {
        }
    }
}
