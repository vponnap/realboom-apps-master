import '../router/route_names.dart';

/// Stable screen keys for the audit trail (Rider_AuditService screen views).
/// Keys are queryable history: never rename one once released, never translate
/// one, and never put an id in one. Lower-case dotted, `matrimony.` feature
/// prefix, matching the server pattern `^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$`.
/// A new route needs a constant here plus an entry in [screenKeyByRoute].
abstract final class ScreenKeys {
  static const String splash = 'matrimony.splash';
  static const String intro = 'matrimony.intro';
  static const String login = 'matrimony.login';
  static const String emailLogin = 'matrimony.email_login';
  static const String otp = 'matrimony.otp';
  static const String register = 'matrimony.register';
  static const String home = 'matrimony.home';
  static const String search = 'matrimony.search';
  static const String interests = 'matrimony.interests';
  static const String messages = 'matrimony.messaging';
  static const String profile = 'matrimony.profile.view';
  static const String profileEdit = 'matrimony.profile.edit';
  static const String profileDetail = 'matrimony.profile.detail';
  static const String chat = 'matrimony.messaging.chat';
  static const String notifications = 'matrimony.notifications';
  static const String settings = 'matrimony.settings';
  static const String settingsBlocked = 'matrimony.settings.blocked';
  static const String settingsVerifyPhone = 'matrimony.settings.verify_phone';
  static const String settingsNotificationPreferences =
      'matrimony.settings.notification_preferences';
  static const String settingsLanguage = 'matrimony.settings.language';
  static const String help = 'matrimony.help';
  static const String preferences = 'matrimony.preferences';
  static const String referrals = 'matrimony.referrals';
  static const String favorites = 'matrimony.favorites';
  static const String viewers = 'matrimony.viewers';
  static const String agentRequests = 'matrimony.agent_requests';

  /// Shared across RealBoom apps (same key as Rider_CustomerApp), hence no
  /// `matrimony.` prefix.
  static const String walletCredits = 'wallet.credits';
  static const String subscription = 'matrimony.subscription';
  static const String matches = 'matrimony.matches';
  static const String payments = 'matrimony.payments';
  static const String paymentResult = 'matrimony.payments.result';
  static const String successStories = 'matrimony.success_stories';
  static const String successStoriesSubmit = 'matrimony.success_stories.submit';
  static const String myAgent = 'matrimony.my_agent';
}

/// Screen key per GoRoute path template (as declared in app_router.dart).
const Map<String, String> screenKeyByRoute = {
  RouteNames.splash: ScreenKeys.splash,
  RouteNames.intro: ScreenKeys.intro,
  RouteNames.login: ScreenKeys.login,
  RouteNames.emailLogin: ScreenKeys.emailLogin,
  RouteNames.otp: ScreenKeys.otp,
  RouteNames.register: ScreenKeys.register,
  RouteNames.home: ScreenKeys.home,
  RouteNames.search: ScreenKeys.search,
  RouteNames.interests: ScreenKeys.interests,
  RouteNames.messages: ScreenKeys.messages,
  RouteNames.profile: ScreenKeys.profile,
  RouteNames.profileEdit: ScreenKeys.profileEdit,
  RouteNames.profileDetail: ScreenKeys.profileDetail,
  RouteNames.chat: ScreenKeys.chat,
  RouteNames.notifications: ScreenKeys.notifications,
  RouteNames.settings: ScreenKeys.settings,
  RouteNames.settingsBlocked: ScreenKeys.settingsBlocked,
  RouteNames.settingsVerifyPhone: ScreenKeys.settingsVerifyPhone,
  RouteNames.settingsNotificationPreferences:
      ScreenKeys.settingsNotificationPreferences,
  RouteNames.settingsLanguage: ScreenKeys.settingsLanguage,
  RouteNames.help: ScreenKeys.help,
  RouteNames.preferences: ScreenKeys.preferences,
  RouteNames.referrals: ScreenKeys.referrals,
  RouteNames.favorites: ScreenKeys.favorites,
  RouteNames.viewers: ScreenKeys.viewers,
  RouteNames.agentRequests: ScreenKeys.agentRequests,
  RouteNames.myAgent: ScreenKeys.myAgent,
  RouteNames.walletCredits: ScreenKeys.walletCredits,
  RouteNames.subscription: ScreenKeys.subscription,
  RouteNames.matches: ScreenKeys.matches,
  RouteNames.payments: ScreenKeys.payments,
  RouteNames.paymentResult: ScreenKeys.paymentResult,
  RouteNames.successStories: ScreenKeys.successStories,
  RouteNames.successStoriesSubmit: ScreenKeys.successStoriesSubmit,
};
