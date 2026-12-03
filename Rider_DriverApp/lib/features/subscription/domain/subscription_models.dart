import 'package:dio/dio.dart';

import '../../../core/models/money.dart';
import '../subscription_constants.dart';

String? _text(Object? value) {
  final text = value?.toString().trim();
  return text == null || text.isEmpty ? null : text;
}

num _number(Object? value, num fallback) {
  if (value is num) return value;
  return num.tryParse(value?.toString() ?? '') ?? fallback;
}

Map<String, dynamic>? _map(Object? value) => value is Map ? Map<String, dynamic>.from(value) : null;

/// One subscription plan as the driver may choose it.
class SubscriptionPlan {
  const SubscriptionPlan({
    required this.id,
    required this.name,
    required this.period,
    required this.price,
    required this.cashbackPercent,
    this.franchiseId,
    this.active = true,
  });

  final String id;
  final String? franchiseId;
  final String name;
  final String period;
  final Money price;
  final num cashbackPercent;
  final bool active;

  static SubscriptionPlan? fromJson(Object? json) {
    final map = _map(json);
    final id = _text(map?['id']);
    if (map == null || id == null) return null;
    final period = _text(map['period']) ?? '';
    return SubscriptionPlan(
      id: id,
      franchiseId: _text(map['franchiseId']),
      name: _text(map['name']) ?? SubscriptionStrings.period(period),
      period: period,
      price: Money.fromJson(map['price']) ?? const Money.zero(),
      cashbackPercent: _number(map['cashbackPercent'], 0),
      active: map['active'] != false,
    );
  }
}

/// The driver's subscription.
class DriverSubscription {
  const DriverSubscription({
    required this.id,
    required this.status,
    required this.autoRenew,
    this.planId,
    this.planName,
    this.nextPlanId,
    this.period,
    this.price,
    this.currentPeriodStart,
    this.currentPeriodEnd,
    this.validUntil,
    this.blockedReason,
  });

  final String id;
  final String status;
  final bool autoRenew;
  final String? planId;
  final String? planName;
  final String? nextPlanId;
  final String? period;
  final Money? price;
  final String? currentPeriodStart;
  final String? currentPeriodEnd;
  final String? validUntil;
  final String? blockedReason;

  bool get isActive => status == SubscriptionCodes.active;

  static DriverSubscription? fromJson(Object? json) {
    final map = _map(json);
    final id = _text(map?['id']);
    if (map == null || id == null) return null;
    return DriverSubscription(
      id: id,
      status: _text(map['status']) ?? '',
      autoRenew: map['autoRenew'] != false,
      planId: _text(map['planId']),
      planName: _text(map['planName']),
      nextPlanId: _text(map['nextPlanId']),
      period: _text(map['period']),
      price: Money.fromJson(map['price']),
      currentPeriodStart: _text(map['currentPeriodStart']),
      currentPeriodEnd: _text(map['currentPeriodEnd']),
      validUntil: _text(map['validUntil']),
      blockedReason: _text(map['blockedReason']),
    );
  }
}

/// What one period cost and its cashback.
class SubscriptionCharge {
  const SubscriptionCharge({
    required this.id,
    required this.amount,
    required this.status,
    required this.cashbackStatus,
    this.periodStart,
    this.periodEnd,
    this.cashbackAmount,
    this.cashbackDueOn,
    this.cashbackCreditedAt,
    this.chargedAt,
  });

  final String id;
  final String? periodStart;
  final String? periodEnd;
  final Money amount;
  final Money? cashbackAmount;
  final String status;
  final String? cashbackDueOn;
  final String cashbackStatus;
  final String? cashbackCreditedAt;
  final String? chargedAt;

  static SubscriptionCharge? fromJson(Object? json) {
    final map = _map(json);
    final id = _text(map?['id']);
    if (map == null || id == null) return null;
    return SubscriptionCharge(
      id: id,
      periodStart: _text(map['periodStart']),
      periodEnd: _text(map['periodEnd']),
      amount: Money.fromJson(map['amount']) ?? const Money.zero(),
      cashbackAmount: Money.fromJson(map['cashbackAmount']),
      status: _text(map['status']) ?? '',
      cashbackDueOn: _text(map['cashbackDueOn']),
      cashbackStatus: _text(map['cashbackStatus']) ?? '',
      cashbackCreditedAt: _text(map['cashbackCreditedAt']),
      chargedAt: _text(map['chargedAt']),
    );
  }
}

/// The driver's view: whether a subscription is needed, whether theirs is active, and its details.
class SubscriptionOverview {
  const SubscriptionOverview({
    required this.required,
    required this.active,
    this.validUntil,
    this.blockedReason,
    this.subscription,
    this.plan,
    this.nextPlan,
    this.lastCharge,
  });

  const SubscriptionOverview.empty() : this(required: false, active: false);

  final bool required;
  final bool active;
  final String? validUntil;
  final String? blockedReason;
  final DriverSubscription? subscription;
  final SubscriptionPlan? plan;
  final SubscriptionPlan? nextPlan;
  final SubscriptionCharge? lastCharge;

  factory SubscriptionOverview.fromJson(Object? json) {
    final map = _map(json);
    if (map == null) return const SubscriptionOverview.empty();
    return SubscriptionOverview(
      required: map['required'] == true,
      active: map['active'] == true,
      validUntil: _text(map['validUntil']),
      blockedReason: _text(map['blockedReason']),
      subscription: DriverSubscription.fromJson(map['subscription']),
      plan: SubscriptionPlan.fromJson(map['plan']),
      nextPlan: SubscriptionPlan.fromJson(map['nextPlan']),
      lastCharge: SubscriptionCharge.fromJson(map['lastCharge']),
    );
  }
}

/// One page of charges.
class SubscriptionHistoryPage {
  const SubscriptionHistoryPage({required this.items, required this.page, required this.total});

  final List<SubscriptionCharge> items;
  final int page;
  final int total;

  factory SubscriptionHistoryPage.fromJson(Object? json) {
    final map = _map(json);
    final items = map?['items'] is List ? map!['items'] as List : const [];
    final charges = items.map(SubscriptionCharge.fromJson).whereType<SubscriptionCharge>().toList();
    return SubscriptionHistoryPage(
      items: charges,
      page: _number(map?['page'], 0).toInt(),
      total: _number(map?['total'], charges.length).toInt(),
    );
  }
}

/// Why Dispatch refused to put the driver online because of the subscription.
enum GoOnlineRefusal {
  /// The organization needs a subscription and the driver has none active.
  subscriptionRequired,

  /// The last renewal was not done: dues are over the organization's limit.
  duesOverLimit,

  /// The subscription could not be checked right now; going online may be tried again shortly.
  checkUnavailable;

  /// The refusal in a failed go-online call, or null when the failure has nothing to do with the subscription.
  static GoOnlineRefusal? fromError(Object error) {
    if (error is! DioException) return null;
    final data = error.response?.data;
    final code = data is Map ? data['errorCode']?.toString() : null;
    return switch (code) {
      SubscriptionCodes.subscriptionRequired => subscriptionRequired,
      SubscriptionCodes.subscriptionBlockedDues => duesOverLimit,
      SubscriptionCodes.subscriptionCheckUnavailable => checkUnavailable,
      _ => null,
    };
  }

  String get message => switch (this) {
        subscriptionRequired => SubscriptionStrings.refusalRequired,
        duesOverLimit => SubscriptionStrings.refusalDues,
        checkUnavailable => SubscriptionStrings.refusalUnavailable,
      };

  /// Retrying is the fix (the check itself failed); otherwise the driver has to act on the subscription screen.
  bool get retryable => this == checkUnavailable;
}
