import '../../../core/money/money.dart';
import '../../../core/money/money_constants.dart';
import '../../../core/util/enum_json.dart';
import '../../../l10n/generated/app_localizations.dart';
import '../../monetization/domain/monetization.dart';

/// `PaymentStatus` — the transaction lifecycle, server-owned end to end. The
/// client never decides one of these; it reads whatever the last gateway
/// status check settled on.
enum PaymentStatus {
  created,
  pending,
  succeeded,
  failed,
  cancelled,
  expired,

  /// A status this build doesn't know. Treated as "still in flight, don't
  /// claim anything" rather than guessed at.
  unknown,
}

extension PaymentStatusX on PaymentStatus {
  String get apiValue => switch (this) {
    PaymentStatus.created => 'CREATED',
    PaymentStatus.pending => 'PENDING',
    PaymentStatus.succeeded => 'SUCCEEDED',
    PaymentStatus.failed => 'FAILED',
    PaymentStatus.cancelled => 'CANCELLED',
    PaymentStatus.expired => 'EXPIRED',
    PaymentStatus.unknown => 'UNKNOWN',
  };

  String label(AppLocalizations l10n) => switch (this) {
    PaymentStatus.created || PaymentStatus.pending => l10n.paymentStatusPending,
    PaymentStatus.succeeded => l10n.paymentStatusPaid,
    PaymentStatus.failed => l10n.paymentStatusFailed,
    PaymentStatus.cancelled => l10n.paymentStatusCancelled,
    PaymentStatus.expired => l10n.paymentStatusExpired,
    PaymentStatus.unknown => l10n.paymentStatusUnknown,
  };

  /// Still resolvable — worth offering the customer a "check again".
  bool get isInFlight =>
      this == PaymentStatus.created ||
      this == PaymentStatus.pending ||
      this == PaymentStatus.unknown;

  bool get isPaid => this == PaymentStatus.succeeded;

  /// Settled, and not in the customer's favour — the point at which offering
  /// a retry is the right thing to do.
  bool get isUnsuccessful =>
      this == PaymentStatus.failed ||
      this == PaymentStatus.cancelled ||
      this == PaymentStatus.expired;

  static PaymentStatus fromApi(String? raw) =>
      enumFromApi(PaymentStatus.values, raw, (v) => v.apiValue) ??
      PaymentStatus.unknown;
}

/// What a transaction was for — decides which confirm endpoint fulfils it.
enum PaymentTransactionType { subscription, creditPack, unknown }

extension PaymentTransactionTypeX on PaymentTransactionType {
  String get apiValue => switch (this) {
    PaymentTransactionType.subscription => 'SUBSCRIPTION',
    PaymentTransactionType.creditPack => 'CREDIT_PACK',
    PaymentTransactionType.unknown => 'UNKNOWN',
  };

  String label(AppLocalizations l10n) => switch (this) {
    PaymentTransactionType.subscription => l10n.paymentTypeSubscription,
    PaymentTransactionType.creditPack => l10n.paymentTypeCreditPack,
    PaymentTransactionType.unknown => l10n.paymentTypePurchase,
  };

  static PaymentTransactionType fromApi(String? raw) =>
      enumFromApi(PaymentTransactionType.values, raw, (v) => v.apiValue) ??
      PaymentTransactionType.unknown;
}

/// `PaymentTransactionResponse` — one receipt.
class PaymentTransaction {
  const PaymentTransaction({
    required this.id,
    required this.type,
    required this.referenceId,
    required this.amount,
    required this.status,
    required this.gatewayType,
    required this.createdAt,
    required this.updatedAt,
    this.productName,
    this.gatewayReference,
  });

  final String id;
  final PaymentTransactionType type;
  final String referenceId;

  /// Null when the plan/pack has since been deleted — the charge still
  /// happened, so the receipt renders without it.
  final String? productName;

  /// `{code, value}` on the wire; a legacy bare number is read in the
  /// response's old `currency` field (INR when absent).
  final Money amount;
  String get currency => amount.code;
  final PaymentStatus status;
  final PaymentGatewayType gatewayType;

  /// The gateway's own id for the payment (Razorpay's order id) — what
  /// support will ask for.
  final String? gatewayReference;

  final DateTime createdAt;
  final DateTime updatedAt;

  /// What to call this purchase when the product name is gone.
  String displayName(AppLocalizations l10n) => productName ?? type.label(l10n);

  factory PaymentTransaction.fromJson(Map<String, dynamic> json) =>
      PaymentTransaction(
        id: json['id'] as String,
        type: PaymentTransactionTypeX.fromApi(json['type'] as String?),
        referenceId: json['referenceId'] as String? ?? '',
        productName: json['productName'] as String?,
        amount: Money.fromJsonOrZero(
          json['amount'],
          defaultCode:
              (json['currency'] as String?) ?? MoneyConstants.defaultCurrency,
        ),
        status: PaymentStatusX.fromApi(json['status'] as String?),
        gatewayType: paymentGatewayTypeFromApi(json['gatewayType'] as String?),
        gatewayReference: json['gatewayReference'] as String?,
        createdAt: DateTime.parse(json['createdAt'] as String),
        updatedAt: DateTime.parse(json['updatedAt'] as String),
      );
}
