/// Rider_FranchiseService driver subscription, as the driver app uses it (self-service: the organization and the
/// driver come from the JWT, nothing is sent in the body that says who the driver is).
class SubscriptionApi {
  const SubscriptionApi._();

  /// The driver's subscription, whether one is needed to go online, and the last charge.
  static const String mePath = '/v1/franchise/drivers/me/subscription';

  /// The plans open to the driver (their franchise's plan replaces the organization's for the same period).
  static const String plansPath = '/v1/franchise/drivers/me/subscription/plans';

  /// Switches auto-renew on or off.
  static const String autoRenewPath = '/v1/franchise/drivers/me/subscription/auto-renew';

  /// The charges of every period, newest first.
  static const String historyPath = '/v1/franchise/drivers/me/subscription/history';

  /// Size of one history page.
  static const int historyPageSize = 20;
}

/// Where the subscription screen lives (and which audit screen key it reports, see screen_keys.dart).
class SubscriptionRoutes {
  const SubscriptionRoutes._();

  static const String mySubscription = '/detail/subscription';
}

/// Codes the backend sends; never shown to the driver as they are.
class SubscriptionCodes {
  const SubscriptionCodes._();

  // subscription status
  static const String active = 'ACTIVE';
  static const String blockedDues = 'BLOCKED_DUES';
  static const String expired = 'EXPIRED';

  // blocked reasons
  static const String duesLimit = 'DUES_LIMIT';
  static const String paymentRefused = 'PAYMENT_REFUSED';
  static const String planUnavailable = 'PLAN_UNAVAILABLE';
  static const String noSubscription = 'NO_SUBSCRIPTION';

  // periods
  static const String daily = 'DAILY';
  static const String weekly = 'WEEKLY';
  static const String monthly = 'MONTHLY';

  // charge and cashback status
  static const String charged = 'CHARGED';
  static const String queued = 'QUEUED';
  static const String failed = 'FAILED';
  static const String pending = 'PENDING';
  static const String credited = 'CREDITED';

  // Dispatch go-online refusals
  static const String subscriptionRequired = 'SUBSCRIPTION_REQUIRED';
  static const String subscriptionBlockedDues = 'SUBSCRIPTION_BLOCKED_DUES';
  static const String subscriptionCheckUnavailable = 'SUBSCRIPTION_CHECK_UNAVAILABLE';

  /// Push and local-notification type of the renewal reminder (NMS event).
  static const String reminderEvent = 'DRIVER_SUBSCRIPTION_REMINDER';
}

/// Texts of the subscription screen, plan picker and go-online refusal. The driver app is English-only today; all
/// texts live here so they can move to the app's localization in one place when it gets one.
class SubscriptionStrings {
  const SubscriptionStrings._();

  static const String title = 'My subscription';
  static const String menuTitle = 'My subscription';
  static const String menuSubtitle = 'Plan, renewal and cashback';
  static const String loadFailed = 'Could not load your subscription. Pull down to try again.';
  static const String actionFailed = 'That did not work. Check your connection and try again.';
  static const String notRequired = 'Your organization does not need a subscription to go online.';
  static const String noSubscription = 'You have no subscription yet. Pick a plan to go online.';
  static const String currentPlan = 'Current plan';
  static const String status = 'Status';
  static const String validUntil = 'Valid until';
  static const String nextPlan = 'From next renewal';
  static const String autoRenew = 'Renew automatically';
  static const String autoRenewHint = 'Paid from your ride earnings at the end of each period.';
  static const String lastCashback = 'Cashback of the last charge';
  static const String history = 'History';
  static const String noHistory = 'No charges yet.';
  static const String loadMore = 'Show more';
  static const String choosePlan = 'Choose a plan';
  static const String changePlan = 'Change plan';
  static const String noPlans = 'No plans are open to you right now. Ask your franchise or support.';
  static const String subscribe = 'Subscribe';
  static const String cancel = 'Cancel';
  static const String confirmTitle = 'Confirm plan';
  static const String paidFromEarnings =
      'It is paid from your ride earnings; what your earnings do not cover is added to your dues.';
  static const String changeAtRenewal = 'Your current plan stays until it ends; the new plan starts at the next renewal.';
  static const String subscribed = 'Subscribed. You can go online.';
  static const String planChanged = 'Plan change saved for the next renewal.';
  static const String openSubscription = 'Open my subscription';
  static const String retry = 'Try again';

  static String cashbackNextDay(num percent) => '${_percent(percent)}% cashback next day';
  static String confirmBody(String plan, String price) => 'Subscribe to $plan for $price?';
  static String cashbackAmount(String amount) => 'Cashback $amount';
  static String periodRange(String from, String to) => '$from – $to';

  static String period(String? code) => switch (code) {
        SubscriptionCodes.daily => 'Daily',
        SubscriptionCodes.weekly => 'Weekly',
        SubscriptionCodes.monthly => 'Monthly',
        _ => code ?? '',
      };

  static String perPeriod(String? code) => switch (code) {
        SubscriptionCodes.daily => 'per day',
        SubscriptionCodes.weekly => 'per week',
        SubscriptionCodes.monthly => 'per month',
        _ => '',
      };

  static String statusLabel(String? code) => switch (code) {
        SubscriptionCodes.active => 'Active',
        SubscriptionCodes.blockedDues => 'Blocked: dues over the limit',
        SubscriptionCodes.expired => 'Expired',
        _ => code ?? '',
      };

  static String blockedReason(String? code) => switch (code) {
        SubscriptionCodes.duesLimit =>
          'Your dues are over the limit, so the plan could not renew. Pay your dues and it renews automatically.',
        SubscriptionCodes.paymentRefused => 'The last renewal could not be paid. Pick a plan to subscribe again.',
        SubscriptionCodes.planUnavailable => 'Your plan is no longer offered. Pick another plan.',
        SubscriptionCodes.noSubscription => noSubscription,
        SubscriptionCodes.expired => 'Your subscription has ended. Pick a plan to go online again.',
        _ => '',
      };

  static String chargeStatus(String? code) => switch (code) {
        SubscriptionCodes.charged => 'Paid',
        SubscriptionCodes.queued => 'Being paid',
        SubscriptionCodes.failed => 'Failed',
        _ => code ?? '',
      };

  static String cashbackStatus(String? code) => switch (code) {
        SubscriptionCodes.pending => 'Pending',
        SubscriptionCodes.credited => 'Credited',
        _ => 'None',
      };

  // renewal reminder (when the push carries no text of its own)
  static const String reminderTitle = 'Your subscription renews tomorrow';
  static const String reminderBody = 'Keep enough ride earnings to renew it, or open My subscription to change your plan.';

  // go-online refusal
  static const String refusalRequired = 'Subscribe to go online.';
  static const String refusalDues = 'Your dues are over the limit. Pay your dues to go online.';
  static const String refusalUnavailable = 'We could not check your subscription. Please try again in a minute.';

  static String _percent(num percent) =>
      percent == percent.roundToDouble() ? percent.toInt().toString() : percent.toStringAsFixed(1);
}
