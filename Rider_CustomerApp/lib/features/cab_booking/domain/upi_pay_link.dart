import '../cab_booking_constants.dart';

/// The UPI deep link that pays the driver's own UPI id:
/// `upi://pay?pa=<upiId>&pn=<payee>&am=<amount, 2 decimals>&cu=INR&tn=<BestRide ride <first 8 of rideId>>`, the same
/// link the driver app shows as its QR code. The payee name and note are percent-encoded (spaces as %20, never '+');
/// the UPI id is trimmed and lower-cased (Rider_DispatchService validates it to letters, digits, '.', '_', '-' and '@').
String buildUpiPayUri({
  required String upiId,
  required String payeeName,
  required num amount,
  required String rideId,
}) {
  final shortRideId =
      rideId.length > UpiPayConstants.rideIdNoteLength ? rideId.substring(0, UpiPayConstants.rideIdNoteLength) : rideId;
  final note = '${UpiPayConstants.notePrefix} $shortRideId';
  final params = [
    'pa=${upiId.trim().toLowerCase()}',
    'pn=${Uri.encodeComponent(payeeName.trim())}',
    'am=${amount.toStringAsFixed(UpiPayConstants.amountDecimals)}',
    'cu=${UpiPayConstants.currency}',
    'tn=${Uri.encodeComponent(note)}',
  ];
  return '${UpiPayConstants.scheme}?${params.join('&')}';
}
