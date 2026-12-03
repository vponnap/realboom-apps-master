package com.railcab.wallet.application;

/** Fixed values of the dashboard trend and its rollup. Per-deployment values (zone, switch) are properties. */
public final class WalletTrendConstants {

    /** Lease name that lets one instance at a time rebuild the daily numbers. */
    public static final String LOCK_DAILY_STATS = "wallet-daily-stats";

    /** How many days the trend can ask for at most, and so how far back the rollup keeps numbers. */
    public static final int MAX_DAYS = 90;
    public static final int MIN_DAYS = 7;
    public static final int DEFAULT_DAYS = 30;

    /** How many of the latest days each regular run recomputes. The ledger is append-only, so older days do not change. */
    public static final int RECENT_DAYS = 3;

    /** How many journal types the trend draws, the busiest by value. */
    public static final int SERIES_LIMIT = 4;

    /** Default time zone that defines a calendar day (India); override with railcab.wallet.stats.zone. */
    public static final String DEFAULT_ZONE = "Asia/Kolkata";

    private WalletTrendConstants() {
    }
}
