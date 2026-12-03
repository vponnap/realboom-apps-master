/// Path templates of every GoRoute in app_router.dart. The router declares its
/// routes with these constants, and screen_keys.dart maps each one to its audit
/// screen key, so a new route needs exactly one constant here plus one key there
/// (a test fails if a constant has no key).
abstract final class RouteNames {
  static const String splash = '/splash';
  static const String intro = '/onboarding';
  static const String login = '/login';
  static const String emailLogin = '/email-login';
  static const String otp = '/otp';
  static const String register = '/register';
  static const String home = '/home';
  static const String search = '/search';
  static const String interests = '/interests';
  static const String messages = '/messages';
  static const String profile = '/profile';
  static const String profileEdit = '/profile/edit';
  static const String profileDetail = '/profile/:profileId';
  static const String chat = '/chat/:profileId';
  static const String notifications = '/notifications';
  static const String settings = '/settings';
  static const String settingsBlocked = '/settings/blocked';
  static const String settingsVerifyPhone = '/settings/verify-phone';
  static const String settingsNotificationPreferences =
      '/settings/notification-preferences';
  static const String settingsLanguage = '/settings/language';
  static const String help = '/help';
  static const String preferences = '/preferences';
  static const String referrals = '/referrals';
  static const String favorites = '/favorites';
  static const String viewers = '/viewers';

  /// Agent-led mode: the member's requests to their agent. Audit key
  /// `matrimony.agent_requests`.
  static const String agentRequests = '/agent-requests';

  /// Old credit-pack store path. Credit packs are discontinued (the shared
  /// RealBoom wallet is the only source of credits), so this only redirects
  /// stale links to [walletCredits]; it is not a screen and has no audit key.
  static const String legacyCredits = '/credits';

  /// Shared RealBoom credits (Rider_WalletService): balance, per-app
  /// breakdown and history. Audit key `wallet.credits`.
  static const String walletCredits = '/wallet-credits';
  static const String subscription = '/subscription';
  static const String matches = '/matches';
  static const String payments = '/payments';
  static const String paymentResult = '/payments/:transactionId';
  static const String successStories = '/success-stories';
  static const String successStoriesSubmit = '/success-stories/submit';

  /// Rate the member's agent and file or follow complaints. Audit key `matrimony.my_agent`.
  static const String myAgent = '/my-agent';

  /// Every route template, for tests and tooling.
  static const List<String> all = [
    splash,
    intro,
    login,
    emailLogin,
    otp,
    register,
    home,
    search,
    interests,
    messages,
    profile,
    profileEdit,
    profileDetail,
    chat,
    notifications,
    settings,
    settingsBlocked,
    settingsVerifyPhone,
    settingsNotificationPreferences,
    settingsLanguage,
    help,
    preferences,
    referrals,
    favorites,
    viewers,
    agentRequests,
    walletCredits,
    subscription,
    matches,
    payments,
    paymentResult,
    successStories,
    successStoriesSubmit,
    myAgent,
  ];
}
