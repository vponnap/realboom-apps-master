/// Fixed values of the UPI QR code a driver shows to be paid a cash ride's fare into their own UPI id.
class UpiPaymentConstants {
  const UpiPaymentConstants._();

  static const String scheme = 'upi://pay';
  static const String currency = 'INR';

  /// Brand shown in the payment note: "BestRide ride 1a2b3c4d".
  static const String notePrefix = 'BestRide ride';

  /// How many leading characters of the ride id go into the payment note.
  static const int rideIdNoteLength = 8;

  /// Decimal places of the amount (`am`), as UPI expects.
  static const int amountDecimals = 2;

  /// Same rule as Rider_DispatchService (`DriverValidationConstants.UPI_ID_PATTERN`).
  static final RegExp upiIdPattern = RegExp(r'^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$');
  static const int upiIdMaxLength = 100;
}

/// How the driver received a cash or UPI ride's fare (Rider_RideService `CashCollectionChannel`): the confirm-collection
/// body's `channel`, or the older confirm-cash body's `collectedVia`.
class CashCollectedVia {
  const CashCollectedVia._();

  static const String cash = 'CASH';
  static const String upi = 'UPI';

  /// Body field of POST /rides/{id}/confirm-collection.
  static const String channelField = 'channel';

  /// Body field of the older POST /rides/{id}/confirm-cash.
  static const String legacyField = 'collectedVia';

  /// Answers of confirm-collection that mean "use confirm-cash instead": its privilege is not granted to drivers yet
  /// (403) or the ride service is older (404).
  static const Set<int> fallbackStatuses = {403, 404};
}
