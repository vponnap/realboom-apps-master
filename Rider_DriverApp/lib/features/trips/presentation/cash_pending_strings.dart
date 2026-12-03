/// Text of the home screen's "Cash pending" card (the driver app has no localization yet).
class CashPendingStrings {
  const CashPendingStrings._();

  static const String title = 'Cash pending';
  /// [amount] is already formatted with its currency (Money.format).
  static String body(String amount, String? drop) =>
      'Confirm $amount cash for the trip${drop == null || drop.isEmpty ? '' : ' to $drop'} to close the ride.';
  static const String action = 'Resume';

  static const String cardKey = 'dashboard-cash-pending';
}
