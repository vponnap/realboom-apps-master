/// Fixed vocabulary for the RealBoom credits feature (Rider_WalletService):
/// route path, backend codes, friendly labels and UI copy. Backend codes are
/// never shown raw when a label exists; unknown codes fall back to the raw
/// value so a new backend enum never renders as blank.
library;

/// Route path of the credits screen. Its audit screen key is
/// `ScreenKeys.walletCredits` (`wallet.credits`) — never rename either once
/// released.
class WalletCreditsRoutes {
  const WalletCreditsRoutes._();

  static const String credits = '/wallet-credits';
}

/// Query/paging values and wire codes from docs/WALLET_API_CONTRACT.md.
class WalletCreditsCodes {
  const WalletCreditsCodes._();

  /// Transactions page size (the service caps it at 100).
  static const int pageSize = 20;

  static const String directionCredit = 'CREDIT';
  static const String directionDebit = 'DEBIT';

  static const String accountActive = 'ACTIVE';
  static const String accountFrozen = 'FROZEN';
  static const String accountClosed = 'CLOSED';

  static const String journalReversed = 'REVERSED';

  static const String errorDownstreamUnavailable = 'DOWNSTREAM_UNAVAILABLE';
  static const String errorNotFound = 'NOT_FOUND';
  static const String errorForbidden = 'FORBIDDEN';

  /// Query parameter names of GET /me/transactions.
  static const String paramApp = 'app';
  static const String paramDirection = 'direction';
  static const String paramType = 'type';
  static const String paramFrom = 'from';
  static const String paramTo = 'to';
  static const String paramPage = 'page';
  static const String paramSize = 'size';
}

/// Rider_UAM application catalogue codes the wallet reports entries under.
class WalletAppCodes {
  const WalletAppCodes._();

  static const String matrimony = 'PASUPU_KUMKUMA_MATRIMONY_APP';
  static const String bestRide = 'BESTRIDE_RIDER_APP';
  static const String food = 'FOOD_DELIVER_APP';
  static const String ecommerce = 'ECOMMERCE_APP';
  static const String wallet = 'CENTRALISED_WALLET_APP';
}

/// App code (Rider_UAM application catalogue) -> readable name.
/// Fallback: the raw code.
const Map<String, String> kWalletAppNames = {
  WalletAppCodes.matrimony: 'Matrimony',
  WalletAppCodes.bestRide: 'BestRide',
  WalletAppCodes.food: 'Food',
  WalletAppCodes.ecommerce: 'E-commerce',
  WalletAppCodes.wallet: 'Wallet',
};

/// Apps always offered as history filters, even before the customer has any
/// entry in them (the per-app breakdown adds any other app it reports).
const List<String> kWalletFilterApps = [
  WalletAppCodes.bestRide,
  WalletAppCodes.matrimony,
  WalletAppCodes.food,
];

/// Journal type -> friendly label. Fallback: the raw code.
const Map<String, String> kJournalTypeLabels = {
  'AGENT_LOAD': 'Credits loaded by agent',
  'ADMIN_GRANT': 'Credits granted',
  'PURCHASE': 'Credits purchased',
  'CONSUME': 'Credits used',
  'HOLD': 'Credits on hold',
  'HOLD_CAPTURE': 'Held credits used',
  'HOLD_RELEASE': 'Hold released',
  'REFUND': 'Credits refunded',
  'AGENT_FLOAT_TOPUP': 'Agent float top-up',
  'AGENT_COMMISSION': 'Agent commission',
  'ADJUSTMENT': 'Adjustment',
  'REVERSAL': 'Reversal',
  'RIDE_SETTLEMENT': 'Ride payment',
};

/// Credit lot source type -> friendly label. Fallback: the raw code.
const Map<String, String> kLotSourceLabels = {
  'AGENT_LOAD': 'Loaded by an agent',
  'ADMIN_GRANT': 'Granted by RealBoom',
  'PURCHASE': 'Purchased',
  'ADJUSTMENT': 'Adjustment',
  'PROMO': 'Promotion',
  'RIDE_EARNING': 'Ride earnings',
};

/// Readable app name for [code], or the raw code when unknown.
String walletAppName(String? code) {
  if (code == null || code.isEmpty) return '—';
  return kWalletAppNames[code] ?? code;
}

/// Friendly label for a journal type, or the raw code when unknown.
String journalTypeLabel(String code) => kJournalTypeLabels[code] ?? code;

/// Friendly label for a lot source type, or the raw code when unknown.
String lotSourceLabel(String code) => kLotSourceLabels[code] ?? code;

/// UI copy (the app's screens are English-only today).
class WalletCreditsStrings {
  const WalletCreditsStrings._();

  static const String cardTitle = 'RealBoom credits';
  static const String screenTitle = 'RealBoom Credits';
  static const String screenSubtitle = 'One balance across every RealBoom app';
  static const String usableEverywhere = 'Usable in every RealBoom app';
  static const String balanceLabel = 'Available credits';
  static const String unit = 'credits';
  static const String held = 'On hold';
  static const String noCreditsYet = 'No credits yet';
  static const String loading = 'Loading credits...';
  static const String unavailable = 'Credits are temporarily unavailable';
  static const String unavailableHint =
      'Your other wallet details are not affected.';
  static const String loadFailed = 'Could not load your credits';
  static const String retry = 'Retry';
  static const String viewDetails = 'View credits';
  static const String frozenTitle = 'Credits wallet frozen';
  static const String frozenBody =
      'Your credits are frozen and cannot be used right now. Contact support for help.';
  static const String closedTitle = 'Credits wallet closed';
  static const String closedBody = 'This credits wallet is closed.';

  static const String perAppTitle = 'By app';
  static const String perAppEmpty =
      'Credits you receive or use in any RealBoom app show up here.';
  static const String credited = 'Credited';
  static const String spent = 'Spent';

  static const String historyTitle = 'History';
  static const String filterAll = 'All apps';
  static const String historyEmpty = 'No credit transactions yet';
  static const String historyEmptyHint =
      'Credits added to or used from your wallet will appear here.';
  static const String loadMoreFailed = 'Could not load more transactions';

  static const String detailTitle = 'Transaction details';
  static const String detailFailed = 'Could not load this transaction';
  static const String detailNotFound = 'This transaction could not be found';
  static const String app = 'App';
  static const String date = 'Date';
  static const String status = 'Status';
  static const String reference = 'Reference';
  static const String note = 'Note';
  static const String reversed = 'Reversed';
  static const String creditsCameFrom = 'Where these credits came from';
  static const String paidFrom = 'Paid from';
  static const String agent = 'Agent';
  static const String usedIn = 'Used in';
  static const String remaining = 'Remaining';
  static const String noSourceDetails =
      'No source details for this transaction.';
}
