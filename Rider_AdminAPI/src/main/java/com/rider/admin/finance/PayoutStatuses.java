package com.rider.admin.finance;

/** Rules on the free-text payout status of driver and vendor earnings rows. */
public final class PayoutStatuses {

    /** Status of an earnings row that has not been paid out yet (compared ignoring case). */
    public static final String PENDING = "PENDING";

    private PayoutStatuses() {
    }

    /** An earnings row is still owed when it has no status yet or its status is PENDING in any case. */
    public static boolean isPending(String status) {
        return status == null || PENDING.equalsIgnoreCase(status);
    }
}
