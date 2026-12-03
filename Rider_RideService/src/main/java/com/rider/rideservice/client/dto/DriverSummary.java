package com.rider.rideservice.client.dto;

/**
 * Driver display info embedded into {@code RideResponse.driverSummary} so the rider app no
 * longer has to make a second round-trip to Dispatch's {@code GET /drivers/{driverId}} just to
 * show who's driving.
 *
 * Mapped from Dispatch's own {@code DriverResponse} (id/name/phoneNumber/vehicleType/
 * vehicleNumber/vehicleModel/profileImageUrl) via {@link com.rider.rideservice.client.DispatchServiceClient#getDriverSummary}.
 *
 * {@code rating} is deliberately left {@code null} in this pass — it would require a call to
 * Rider_CustomerService (driver ratings live there), which is out of scope here. The field is
 * kept present-but-unpopulated rather than dropped, so the shape is already stable for whenever
 * that integration lands.
 *
 * {@code upiId} is the driver's own UPI id, set only on the single-ride read by that ride's customer while a cash or UPI ride
 * awaits payment (PAYMENT_PENDING), so the customer app can show "Pay ₹X by UPI" ({@code upi://pay}); null everywhere else.
 */
public record DriverSummary(
        String driverId,
        String name,
        String phoneNumber,
        String vehicleType,
        String vehicleNumber,
        String vehicleModel,
        String profileImageUrl,
        Double rating,
        String upiId
) {

    /** A summary without the driver's UPI id (every read except the customer's payment step). */
    public DriverSummary(String driverId, String name, String phoneNumber, String vehicleType, String vehicleNumber,
                         String vehicleModel, String profileImageUrl, Double rating) {
        this(driverId, name, phoneNumber, vehicleType, vehicleNumber, vehicleModel, profileImageUrl, rating, null);
    }

    /** This summary with the driver's UPI id. */
    public DriverSummary withUpiId(String upi) {
        return new DriverSummary(driverId, name, phoneNumber, vehicleType, vehicleNumber, vehicleModel, profileImageUrl, rating, upi);
    }
}
