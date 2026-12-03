/// User-visible text of the trip summary's payment cards. The driver app has no
/// localization setup yet, so these stay English here until one exists.
class TripSummaryStrings {
  const TripSummaryStrings._();

  /// The [amount] arguments below are already formatted with their currency (Money.format).
  static String collectCashTitle(String amount) => 'Collect $amount cash';
  static const String collectCashBody =
      'Take the fare from the customer, then confirm here to close the ride.';
  static const String confirmCash = 'Confirm Cash Received';
  static const String confirmingCash = 'Confirming...';
  static const String retryConfirmCash = 'Retry confirmation';
  static const String confirmCashFailed =
      'Could not confirm the cash payment. Check your connection and try again.';
  static const String cashConfirmedTitle = 'Cash received, ride completed';
  static String cashConfirmedBody(String amount) => '$amount received from the customer.';

  static const String loadingPayment = 'Loading payment details...';
  static const String paymentLookupFailed = 'Could not load the payment method of this ride.';
  static const String retry = 'Retry';
  static const String waitingCharge = 'Waiting charge';

  // Back to Home on a cash ride whose cash is not confirmed yet.
  static const String backHome = 'Back to Home';
  static const String cashQuestionTitle = 'Cash received?';
  static String cashQuestionBody(String amount) => 'Did you receive $amount cash from the customer?';
  static const String cashYes = 'Yes, received';
  static const String cashNo = 'Not yet';
  // Paid to the driver's own UPI id (QR code) or in cash.
  static String upiQrTitle(String amount) => 'Collect $amount by UPI or cash';
  static const String upiQrBody = 'Ask the customer to scan this code with any UPI app. It pays your own UPI ID.';
  static String upiPaysTo(String upiId) => 'Pays to $upiId';
  static const String upiReceived = 'Received by UPI';
  static const String cashReceived = 'Received in cash';
  static const String upiQuestionTitle = 'Payment received?';
  static String upiQuestionBody(String amount) =>
      'Did you receive $amount in your UPI account? Check your UPI app before confirming.';
  static const String addUpiLink = 'Add a UPI ID in payout details to get paid by QR code';

  static const String cashPendingLeft =
      'The ride stays open as "Cash pending". Confirm the cash from the home screen when you receive it.';
  static const String upiPendingLeft =
      'The ride stays open as "Payment pending". Confirm the UPI payment from the home screen when you receive it.';

  // Rate the rider.
  static const int maxStars = 5;
  static const int commentMaxLength = 500;
  static const String rateTitle = 'Rate your rider';
  static String starLabel(int stars) => '$stars star${stars == 1 ? '' : 's'}';
  static const String rateCommentHint = 'Add a comment (optional)';
  static const String rateSubmit = 'Submit rating';
  static const String rateSending = 'Sending...';
  static const String rateThanks = 'Thanks! Your rating was saved.';
  static const String rateFailed = 'Could not send your rating. Please try again.';
}

/// Widget keys of the trip summary (tests and the QA suite find elements by them).
class TripSummaryKeys {
  const TripSummaryKeys._();

  static const String backHome = 'summary-back-home';
  static const String cashQuestion = 'summary-cash-question';
  static const String cashYes = 'summary-cash-yes';
  static const String cashNo = 'summary-cash-no';
  static const String upiQr = 'summary-upi-qr';
  static const String upiReceived = 'summary-upi-received';
  static const String cashReceived = 'summary-cash-received';
  static const String addUpiLink = 'summary-add-upi';
  static const String rateCard = 'summary-rate-card';
  static const String rateDone = 'summary-rate-done';
  static const String rateSubmit = 'summary-rate-submit';
  static const String ratingStarPrefix = 'summary-rate-star-';
}

/// Routes the trip summary opens.
class TripSummaryRoutes {
  const TripSummaryRoutes._();

  /// Payout details (bank account and UPI ID).
  static const String bankDetails = '/detail/bank';
}
