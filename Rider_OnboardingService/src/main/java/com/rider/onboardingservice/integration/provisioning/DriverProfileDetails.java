package com.rider.onboardingservice.integration.provisioning;

/**
 * The registration answers Rider_DispatchService keeps on a new driver's profile besides the name, contacts and vehicle:
 * the date of birth and the bank account payouts go to. Either may be absent.
 *
 * @param dateOfBirth   ISO date (yyyy-MM-dd) as answered, or null
 * @param payoutAccount the payout bank account, or null
 */
public record DriverProfileDetails(String dateOfBirth, PayoutAccount payoutAccount) {

    /** No date of birth and no payout account. */
    public static final DriverProfileDetails NONE = new DriverProfileDetails(null, null);

    /**
     * A payout bank account, with the driver's optional UPI id (shown to riders as a QR code to pay them directly).
     * {@link #toString()} masks the account number and the UPI id so the record can never print them into a log.
     *
     * @param bankName may be null
     * @param upiId    may be null
     */
    public record PayoutAccount(String accountHolderName, String accountNumber, String ifscCode, String bankName,
                                String upiId) {

        /** A bank account without a UPI id. */
        public PayoutAccount(String accountHolderName, String accountNumber, String ifscCode, String bankName) {
            this(accountHolderName, accountNumber, ifscCode, bankName, null);
        }

        @Override
        public String toString() {
            return "PayoutAccount[accountHolderName=" + accountHolderName + ", accountNumber="
                    + DriverProfileConstants.MASK + ", ifscCode=" + ifscCode + ", bankName=" + bankName + ", upiId="
                    + (upiId == null ? null : DriverProfileConstants.MASK) + "]";
        }
    }
}
