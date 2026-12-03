package com.rider.onboardingservice.integration.provisioning;

/** Wire names of the driver-profile create call to Rider_DispatchService ({@code POST /v1/dispatch/drivers}). */
public final class DriverProfileConstants {

    public static final String PATH = "/v1/dispatch/drivers";

    public static final String DRIVER_ID = "driverId";
    public static final String NAME = "name";
    public static final String PHONE_NUMBER = "phoneNumber";
    public static final String EMAIL = "email";
    public static final String VEHICLE_TYPE = "vehicleType";
    public static final String VEHICLE_NUMBER = "vehicleNumber";
    public static final String DATE_OF_BIRTH = "dateOfBirth";
    public static final String PAYOUT_ACCOUNT = "payoutAccount";
    public static final String ACCOUNT_HOLDER_NAME = "accountHolderName";
    public static final String ACCOUNT_NUMBER = "accountNumber";
    public static final String IFSC_CODE = "ifscCode";
    public static final String BANK_NAME = "bankName";
    public static final String UPI_ID = "upiId";

    /** Replaces a bank account number wherever it could reach a log or a message. */
    public static final String MASK = "***";

    private DriverProfileConstants() {
    }
}
