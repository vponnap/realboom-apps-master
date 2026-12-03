import '../../../core/money/money.dart';
import '../../../core/money/money_constants.dart';
import '../../../core/util/enum_json.dart';
import '../../../l10n/generated/app_localizations.dart';

enum SubscriptionStatus { active, expired, cancelled }

extension SubscriptionStatusX on SubscriptionStatus {
  String get apiValue => switch (this) {
    SubscriptionStatus.active => 'ACTIVE',
    SubscriptionStatus.expired => 'EXPIRED',
    SubscriptionStatus.cancelled => 'CANCELLED',
  };
  String label(AppLocalizations l10n) => switch (this) {
    SubscriptionStatus.active => l10n.subscriptionStatusActive,
    SubscriptionStatus.expired => l10n.subscriptionStatusExpired,
    SubscriptionStatus.cancelled => l10n.subscriptionStatusCancelled,
  };
  static SubscriptionStatus? fromApi(String? raw) =>
      enumFromApi(SubscriptionStatus.values, raw, (v) => v.apiValue);
}

/// `SubscriptionPlanResponse`.
class SubscriptionPlan {
  const SubscriptionPlan({
    required this.id,
    required this.name,
    required this.durationDays,
    required this.price,
    required this.active,
    this.tier,
    this.tagline,
    this.benefits = const [],
    this.contactViews = 0,
    this.unlimitedInterests = false,
    this.premiumSearchFilters = false,
    this.profileHighlight = false,
    this.relationshipManager = false,
    this.recommended = false,
    this.listPrice,
    this.discountPercent,
  });

  final String id;
  final String name;
  final int durationDays;
  /// `{code, value}` on the wire; a legacy bare number is read in the
  /// response's old `currency` field (INR when absent).
  final Money price;
  /// The plan's currency (now carried inside [price]).
  String get currency => price.code;
  final bool active;

  /// `SILVER`, `GOLD` or `PLATINUM`; null for a plan with no tier.
  final String? tier;
  final String? tagline;

  /// Extra benefit lines the operations team wrote for the plan.
  final List<String> benefits;

  /// Contact views while the plan runs: -1 unlimited, 0 none, n a cap.
  final int contactViews;
  final bool unlimitedInterests;
  final bool premiumSearchFilters;
  final bool profileHighlight;
  final bool relationshipManager;

  /// Marked by the operations team as the one to suggest.
  final bool recommended;

  /// The price before a discount, and the discount, when there is one.
  final Money? listPrice;
  final int? discountPercent;

  bool get hasDiscount =>
      listPrice != null &&
      listPrice!.value > price.value &&
      (discountPercent ?? 0) > 0;

  factory SubscriptionPlan.fromJson(Map<String, dynamic> json) =>
      SubscriptionPlan(
        id: json['id'] as String,
        name: json['name'] as String,
        durationDays: (json['durationDays'] as num?)?.toInt() ?? 0,
        price: Money.fromJsonOrZero(
          json['price'],
          defaultCode: _legacyCurrency(json),
        ),
        active: json['active'] as bool? ?? true,
        tier: json['tier'] as String?,
        tagline: json['tagline'] as String?,
        benefits: [
          for (final line in (json['benefits'] as List?) ?? const [])
            if (line != null) line.toString(),
        ],
        contactViews: (json['contactViews'] as num?)?.toInt() ?? 0,
        unlimitedInterests: json['unlimitedInterests'] as bool? ?? false,
        premiumSearchFilters: json['premiumSearchFilters'] as bool? ?? false,
        profileHighlight: json['profileHighlight'] as bool? ?? false,
        relationshipManager: json['relationshipManager'] as bool? ?? false,
        recommended: json['recommended'] as bool? ?? false,
        listPrice: Money.fromJson(
          json['listPrice'],
          defaultCode: _legacyCurrency(json),
        ),
        discountPercent: (json['discountPercent'] as num?)?.toInt(),
      );
}

/// `SubscriptionResponse` — the caller's own subscription, past or present.
class Subscription {
  const Subscription({
    required this.id,
    required this.planId,
    required this.planName,
    required this.startedAt,
    required this.expiresAt,
    required this.status,
  });

  final String id;
  final String planId;
  final String planName;
  final DateTime startedAt;
  final DateTime expiresAt;
  final SubscriptionStatus status;

  factory Subscription.fromJson(Map<String, dynamic> json) => Subscription(
    id: json['id'] as String,
    planId: json['planId'] as String,
    planName: json['planName'] as String,
    startedAt: DateTime.parse(json['startedAt'] as String),
    expiresAt: DateTime.parse(json['expiresAt'] as String),
    status:
        SubscriptionStatusX.fromApi(json['status'] as String?) ??
        SubscriptionStatus.expired,
  );
}

/// `PlanHistoryResponse` - one plan the member has had, with what they used during it.
class PlanHistoryEntry {
  const PlanHistoryEntry({
    required this.id,
    required this.planName,
    required this.startedAt,
    required this.expiresAt,
    required this.status,
    required this.current,
    this.amount,
    this.contactViewsUsed = 0,
    this.contactViewsIncluded = 0,
    this.interestsSent = 0,
    this.messagesSent = 0,
    this.profileViewsReceived = 0,
    this.profilesSaved = 0,
    this.premiumSearches = 0,
  });

  final String id;
  final String planName;
  final DateTime startedAt;
  final DateTime expiresAt;
  final SubscriptionStatus status;
  final bool current;
  /// What was paid, `{code, value}` on the wire; null when unknown.
  final Money? amount;
  String? get currency => amount?.code;
  final int contactViewsUsed;

  /// -1 unlimited, 0 none, n a cap.
  final int contactViewsIncluded;
  final int interestsSent;
  final int messagesSent;
  final int profileViewsReceived;
  final int profilesSaved;
  final int premiumSearches;

  bool get contactViewsUnlimited => contactViewsIncluded < 0;

  factory PlanHistoryEntry.fromJson(Map<String, dynamic> json) {
    int count(String key) => (json[key] as num?)?.toInt() ?? 0;
    return PlanHistoryEntry(
      id: json['id'] as String,
      planName: json['planName'] as String? ?? '',
      startedAt: DateTime.parse(json['startedAt'] as String),
      expiresAt: DateTime.parse(json['expiresAt'] as String),
      status:
          SubscriptionStatusX.fromApi(json['status'] as String?) ??
          SubscriptionStatus.expired,
      current: json['current'] as bool? ?? false,
      amount: Money.fromJson(
        json['amount'],
        defaultCode: _legacyCurrency(json),
      ),
      contactViewsUsed: count('contactViewsUsed'),
      contactViewsIncluded: count('contactViewsIncluded'),
      interestsSent: count('interestsSent'),
      messagesSent: count('messagesSent'),
      profileViewsReceived: count('profileViewsReceived'),
      profilesSaved: count('profilesSaved'),
      premiumSearches: count('premiumSearches'),
    );
  }
}

/// How the server says this checkout should be finished. Branch on this —
/// never on [PurchaseCheckout.redirectUrl] being null, which cannot tell the
/// dev gateway's "nothing to pay" apart from Razorpay's "pay via our widget"
/// (both return no redirect url, and treating the latter as auto-approved
/// confirmed unpaid orders, failing with PAYMENT_NOT_SUCCEEDED).
enum CheckoutCompletionMode {
  autoConfirm,
  redirect,
  formPost,
  clientSdk,

  /// Server sent a mode this build doesn't know — treat as "cannot complete
  /// here" rather than guessing.
  unknown,
}

CheckoutCompletionMode _completionModeFromApi(String? raw) => switch (raw) {
  'AUTO_CONFIRM' => CheckoutCompletionMode.autoConfirm,
  'REDIRECT' => CheckoutCompletionMode.redirect,
  'FORM_POST' => CheckoutCompletionMode.formPost,
  'CLIENT_SDK' => CheckoutCompletionMode.clientSdk,
  _ => CheckoutCompletionMode.unknown,
};

/// Which processor produced a checkout. Only [PaymentGatewayType.razorpay]
/// has a client-side SDK this app embeds; the rest arrive as a redirect, a
/// form post, or (dev only) nothing to pay at all.
enum PaymentGatewayType { razorpay, payu, toucan, devLogging, unknown }

extension PaymentGatewayTypeX on PaymentGatewayType {
  /// How the gateway is named on a receipt. The named gateways (Razorpay,
  /// PayU, Toucan) are brand names and stay as-is in every locale.
  String label(AppLocalizations l10n) => switch (this) {
    PaymentGatewayType.razorpay => 'Razorpay',
    PaymentGatewayType.payu => 'PayU',
    PaymentGatewayType.toucan => 'Toucan',
    PaymentGatewayType.devLogging => l10n.paymentGatewayTest,
    PaymentGatewayType.unknown => l10n.paymentGatewayGeneric,
  };
}

PaymentGatewayType paymentGatewayTypeFromApi(String? raw) => switch (raw) {
  'RAZORPAY' => PaymentGatewayType.razorpay,
  'PAYU' => PaymentGatewayType.payu,
  'TOUCAN' => PaymentGatewayType.toucan,
  'DEV_LOGGING' => PaymentGatewayType.devLogging,
  _ => PaymentGatewayType.unknown,
};

/// `PurchaseCheckoutResponse` for a subscription purchase.
class PurchaseCheckout {
  const PurchaseCheckout({
    required this.transactionId,
    required this.completionMode,
    required this.gatewayType,
    this.redirectUrl,
    this.formFields,
    this.clientParams,
  });

  final String transactionId;
  final CheckoutCompletionMode completionMode;
  final PaymentGatewayType gatewayType;
  final String? redirectUrl;
  final Map<String, String>? formFields;

  /// Publishable values the [gatewayType]'s widget needs to open — for
  /// Razorpay: `keyId`, `orderId`, `amountInSubunits`, `currency`. Non-null
  /// only for [CheckoutCompletionMode.clientSdk]. Never carries a secret; the
  /// signature is verified server-side when the purchase is confirmed, so
  /// nothing here is worth trusting on its own.
  final Map<String, String>? clientParams;

  factory PurchaseCheckout.fromJson(Map<String, dynamic> json) =>
      PurchaseCheckout(
        transactionId: json['transactionId'] as String,
        completionMode: _completionModeFromApi(
          json['completionMode'] as String?,
        ),
        gatewayType: paymentGatewayTypeFromApi(json['gatewayType'] as String?),
        redirectUrl: json['redirectUrl'] as String?,
        formFields: (json['formFields'] as Map?)?.map(
          (k, v) => MapEntry(k.toString(), v.toString()),
        ),
        clientParams: (json['clientParams'] as Map?)?.map(
          (k, v) => MapEntry(k.toString(), v.toString()),
        ),
      );
}

/// Currency of a legacy (bare number) amount: the response's old separate
/// `currency` field, which the object shape replaces.
String _legacyCurrency(Map<String, dynamic> json) =>
    (json['currency'] as String?) ?? MoneyConstants.defaultCurrency;
