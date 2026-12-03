/// Fixed vocabulary for the RealBoom credits feature (Rider_WalletService):
/// route path, backend codes and friendly labels. UI copy lives in the ARB
/// files (`walletCredits*` keys in lib/l10n). Backend codes are
/// never shown raw when a label exists; unknown codes fall back to the raw
/// value so a new backend enum never renders as blank.
library;

import '../../core/router/route_names.dart';

/// Route path of the credits screen ([RouteNames.walletCredits]). Its audit
/// screen key is `ScreenKeys.walletCredits` (`wallet.credits`) — never rename
/// either once released.
class WalletCreditsRoutes {
  const WalletCreditsRoutes._();

  static const String credits = RouteNames.walletCredits;
}

/// Rider_WalletService paths, relative to `AppConfig.walletServiceBaseUrl`
/// (`<gateway>/api`). Identity is the JWT subject; no path carries a user id.
class WalletServiceEndpoints {
  const WalletServiceEndpoints._();

  static String me() => '/v1/wallet/me';
  static String myTransactions() => '/v1/wallet/me/transactions';
  static String myTransaction(String journalId) =>
      '/v1/wallet/me/transactions/${Uri.encodeComponent(journalId)}';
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
};

/// Credit lot source type -> friendly label. Fallback: the raw code.
const Map<String, String> kLotSourceLabels = {
  'AGENT_LOAD': 'Loaded by an agent',
  'ADMIN_GRANT': 'Granted by RealBoom',
  'PURCHASE': 'Purchased',
  'ADJUSTMENT': 'Adjustment',
  'PROMO': 'Promotion',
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
