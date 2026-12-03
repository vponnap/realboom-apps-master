/// User-visible text of the payout details' UPI ID card. The driver app has no localization setup yet, so these stay
/// English here until one exists.
class UpiIdStrings {
  const UpiIdStrings._();

  static const String label = 'UPI ID';
  static const String hint = 'yourname@bank';
  static const String dialogTitle = 'Your UPI ID';
  static const String notSet = 'Not set';
  static const String loading = 'Loading...';
  static const String explain =
      'Customers paying a cash ride can scan a QR code of this UPI ID on the trip summary. Leave it empty to remove it.';
  static const String add = 'Add';
  static const String edit = 'Edit';
  static const String save = 'Save';
  static const String cancel = 'Cancel';
  static const String invalid = 'Enter a UPI ID like name@bank';
  static const String saved = 'UPI ID saved';
  static const String saveFailed = 'Could not save the UPI ID. Check your connection and try again.';
  static const String needsBankAccount = 'Add your bank account first (it is asked when you request a payout).';
}

/// Widget keys of the UPI ID card (tests and the QA suite find elements by them).
class UpiIdKeys {
  const UpiIdKeys._();

  static const String card = 'payout-upi-card';
  static const String value = 'payout-upi-value';
  static const String edit = 'payout-upi-edit';
  static const String field = 'payout-upi-field';
  static const String save = 'payout-upi-save';
}
