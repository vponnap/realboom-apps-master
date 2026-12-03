package com.rider.admin.ride.service;

/** Fixed values of the admin rides CSV export. */
public final class RideExportConstants {

    /** Most rows one export returns; the list screen is the place to narrow further. */
    public static final int MAX_ROWS = 5000;
    /** Rows read from the source per page while exporting. */
    public static final int CHUNK_SIZE = 100;
    public static final String FILE_PREFIX = "rides-";
    public static final String FILE_EXTENSION = ".csv";
    public static final String CSV_CONTENT_TYPE = "text/csv; charset=UTF-8";
    /** Column headings of the export, in output order. */
    public static final String[] CSV_HEADER = {
            "rideId", "status", "createdAt", "userId", "driverId", "vehicleType", "pickup", "drop",
            "totalFare", "cancellationFee", "cancelReason"};
    /** Line ending of the export (RFC 4180). */
    public static final String CSV_LINE_END = "\r\n";

    private RideExportConstants() {
    }
}
