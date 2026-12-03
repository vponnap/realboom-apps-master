import 'upi_payment_constants.dart';

/// Trims and lower-cases a typed UPI id; an empty value becomes null.
String? normalizeUpiId(String? value) {
  final trimmed = value?.trim() ?? '';
  return trimmed.isEmpty ? null : trimmed.toLowerCase();
}

/// True when [value] (after [normalizeUpiId]) is a well-formed UPI id such as `ravi.kumar@okhdfc`.
bool isValidUpiId(String? value) {
  final normalized = normalizeUpiId(value);
  return normalized != null &&
      normalized.length <= UpiPaymentConstants.upiIdMaxLength &&
      UpiPaymentConstants.upiIdPattern.hasMatch(normalized);
}

/// The UPI deep link a rider's payment app reads from the QR code:
/// `upi://pay?pa=<upiId>&pn=<payee>&am=<amount, 2 decimals>&cu=INR&tn=<BestRide ride <first 8 of rideId>>`.
/// The payee name and note are percent-encoded (spaces as %20, never '+'); the UPI id is lower-cased and left as is
/// (it is validated to letters, digits, '.', '_', '-' and one '@').
String buildUpiPayUri({
  required String upiId,
  required String payeeName,
  required num amount,
  required String rideId,
}) {
  final shortRideId = rideId.length > UpiPaymentConstants.rideIdNoteLength
      ? rideId.substring(0, UpiPaymentConstants.rideIdNoteLength)
      : rideId;
  final note = '${UpiPaymentConstants.notePrefix} $shortRideId';
  final params = [
    'pa=${upiId.trim().toLowerCase()}',
    'pn=${Uri.encodeComponent(payeeName.trim())}',
    'am=${amount.toStringAsFixed(UpiPaymentConstants.amountDecimals)}',
    'cu=${UpiPaymentConstants.currency}',
    'tn=${Uri.encodeComponent(note)}',
  ];
  return '${UpiPaymentConstants.scheme}?${params.join('&')}';
}
