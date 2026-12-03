package com.railcab.wallet.adapter.out.persistence;

/** Fixed values of the persistence adapters. */
public final class PersistenceConstants {

    private PersistenceConstants() {
    }

    /** Longest account number (column width). */
    public static final int ACCOUNT_NO_MAX = 32;
    /** Random hex characters of a party account number. */
    public static final int ACCOUNT_NO_RANDOM = 12;
    /** Random hex characters appended to a system account number that collided. */
    public static final int ACCOUNT_NO_SUFFIX = 6;
    /** Separator in account numbers. */
    public static final String ACCOUNT_NO_SEPARATOR = "-";
    /** Transaction-local Postgres setting that bounds how long a statement waits for a row lock. */
    public static final String SETTING_LOCK_TIMEOUT = "lock_timeout";
    /** Unit suffix of the lock_timeout value. */
    public static final String LOCK_TIMEOUT_UNIT = "ms";
    /** Postgres array literal parts, for a list of ids bound as one {@code uuid[]} parameter. */
    public static final String ARRAY_OPEN = "{";
    public static final String ARRAY_SEPARATOR = ",";
    public static final String ARRAY_CLOSE = "}";
    /** Mismatch kinds of the reconciliation checks. */
    public static final String MISMATCH_ACCOUNT_BALANCE = "ACCOUNT_BALANCE";
    public static final String MISMATCH_JOURNAL_BALANCE = "JOURNAL_BALANCE";
    public static final String MISMATCH_GLOBAL_BALANCE = "GLOBAL_BALANCE";
    public static final String MISMATCH_LOT_REMAINDER = "LOT_REMAINDER";
    public static final String MISMATCH_HELD_ALLOCATION = "HELD_ALLOCATION";
    public static final String MISMATCH_PENDING_SETTLEMENT = "PENDING_SETTLEMENT";
    public static final String GLOBAL_REF = "LEDGER";
}
