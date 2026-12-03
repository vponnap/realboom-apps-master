package com.rider.dispatchservice.driver;

/** Validation rules of the driver profile and payout account inputs (names, bank account, date of birth). */
public final class DriverValidationConstants {

    private DriverValidationConstants() {
    }

    /**
     * A person's name: Unicode letters (any script, including Indian scripts) and combining marks, spaces, '.',
     * apostrophe (' and the typographic ’) and hyphen; it must start with a letter. Digits and other symbols are refused.
     */
    public static final String PERSON_NAME_PATTERN = "^[\\p{L}\\p{M}][\\p{L}\\p{M} .'’-]*$";
    public static final String PERSON_NAME_MESSAGE =
            "Name may contain only letters, spaces, '.', apostrophe and hyphen.";

    /** Length of a driver's full name, after trimming. */
    public static final int DRIVER_NAME_MIN_LENGTH = 2;
    public static final int DRIVER_NAME_MAX_LENGTH = 80;
    public static final String DRIVER_NAME_LENGTH_MESSAGE = "Name must be between 2 and 80 characters.";

    /** Length of a bank account holder's name, after trimming. */
    public static final int ACCOUNT_HOLDER_NAME_MIN_LENGTH = 3;
    public static final int ACCOUNT_HOLDER_NAME_MAX_LENGTH = 100;
    public static final String ACCOUNT_HOLDER_NAME_LENGTH_MESSAGE =
            "Account holder name must be between 3 and 100 characters.";

    /** Indian bank account number: 9 to 18 digits. */
    public static final String ACCOUNT_NUMBER_PATTERN = "^[0-9]{9,18}$";
    public static final String ACCOUNT_NUMBER_MESSAGE = "Account number must be 9 to 18 digits.";

    /** IFSC: four bank letters, a zero, then six letters or digits (checked after upper-casing). */
    public static final String IFSC_PATTERN = "^[A-Z]{4}0[A-Z0-9]{6}$";
    public static final String IFSC_MESSAGE = "IFSC code must look like ABCD0123456.";

    public static final int BANK_NAME_MAX_LENGTH = 100;
    public static final String BANK_NAME_LENGTH_MESSAGE = "Bank name must be at most 100 characters.";

    /**
     * UPI id (VPA): a handle of letters, digits, '.', '_' or '-' then '@' and the payment provider's letters, e.g.
     * {@code ravi.kumar@okhdfc}. Checked after trimming and lower-casing.
     */
    public static final String UPI_ID_PATTERN = "^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$";
    public static final int UPI_ID_MAX_LENGTH = 100;
    public static final String UPI_ID_MESSAGE = "UPI ID must look like name@bank.";
    public static final String UPI_ID_LENGTH_MESSAGE = "UPI ID must be at most 100 characters.";
    /** The internal UPI id read must name the organization it acts in (X-Tenant-Id with the service token). */
    public static final String UPI_ID_TENANT_REQUIRED_MESSAGE = "X-Tenant-Id is required to read a driver's UPI ID.";
    /** A first payout account must carry the account number; later updates may leave it out to keep the stored one. */
    public static final String ACCOUNT_NUMBER_REQUIRED_MESSAGE = "accountNumber: Account number is required.";

    /** Number of trailing account digits shown; the rest are replaced by {@link #ACCOUNT_MASK_CHAR}. */
    public static final int ACCOUNT_VISIBLE_DIGITS = 4;
    public static final char ACCOUNT_MASK_CHAR = 'X';

    /** Lowest configurable minimum driver age, and the message for a too-young or future date of birth. */
    public static final int MIN_AGE_YEARS_FLOOR = 16;
    public static final int DEFAULT_MIN_AGE_YEARS = 18;
    public static final String MIN_AGE_MESSAGE_TEMPLATE = "Driver must be at least %d years old.";

    /** Messages of the payout account access checks. */
    public static final String PAYOUT_ACCOUNT_AUTH_REQUIRED_MESSAGE = "Authentication required. Please login.";
    public static final String PAYOUT_ACCOUNT_FORBIDDEN_MESSAGE = "A driver may only access their own payout account.";
    public static final String DRIVER_NOT_FOUND_MESSAGE_PREFIX = "Driver not found: ";
}
