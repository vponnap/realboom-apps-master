/// Stable screen keys for the audit trail. Keys are queryable history: never rename one once
/// released, and never translate it. A new route only needs a constant here plus an entry in
/// [screenKeyByRoute] (keyed by the GoRoute path template, as declared in app_router.dart).
/// Unmapped routes still report, using a sanitised dotted form of their path.
class ScreenKeys {
  ScreenKeys._();

  // auth / entry
  static const String splash = 'auth.splash';
  static const String intro = 'onboarding.intro';
  static const String login = 'auth.login';
  static const String otp = 'auth.otp';
  static const String register = 'auth.register';
  static const String pendingApproval = 'auth.pending_approval';

  // dashboard
  static const String dashboard = 'dashboard.home';
  static const String backgroundTracking = 'dashboard.background_tracking';

  // rides / trips
  static const String rideRequests = 'rides.requests';
  static const String rideHistory = 'rides.history';
  static const String rideHistoryDetail = 'rides.history_detail';
  static const String tripDetails = 'trips.details';
  static const String tripStart = 'trips.start';
  static const String tripLive = 'trips.live';
  static const String tripSummary = 'trips.summary';
  static const String tripChat = 'trips.chat';

  // profile
  static const String profile = 'profile.overview';
  static const String profileEdit = 'profile.edit';
  static const String profileVerifyEmail = 'profile.verify_email';

  // more / detail screens
  static const String more = 'more.menu';
  static const String moreDetail = 'more.detail';
  static const String earnings = 'earnings.overview';
  static const String performance = 'performance.overview';
  static const String wallet = 'wallet.overview';
  static const String notifications = 'notifications.inbox';
  static const String shifts = 'shifts.list';
  static const String incentives = 'incentives.list';
  static const String subscription = 'subscription.overview';
  static const String kyc = 'kyc.documents';
  static const String support = 'support.center';
  static const String supportTickets = 'support.tickets';
  static const String supportTicketNew = 'support.ticket_new';
  static const String supportTicketThread = 'support.ticket_thread';
}

/// GoRoute path template (full path, ShellRoute is transparent) -> screen key.
const Map<String, String> screenKeyByRoute = {
  '/splash': ScreenKeys.splash,
  '/onboarding': ScreenKeys.intro,
  '/login': ScreenKeys.login,
  '/otp': ScreenKeys.otp,
  '/register': ScreenKeys.register,
  '/pending-approval': ScreenKeys.pendingApproval,
  '/dashboard': ScreenKeys.dashboard,
  '/enable-background-tracking': ScreenKeys.backgroundTracking,
  '/ride-requests': ScreenKeys.rideRequests,
  '/my-rides': ScreenKeys.rideHistory,
  '/my-rides/:id': ScreenKeys.rideHistoryDetail,
  '/trip-details': ScreenKeys.tripDetails,
  '/start-trip': ScreenKeys.tripStart,
  '/live-trip': ScreenKeys.tripLive,
  '/trip-summary': ScreenKeys.tripSummary,
  '/chat-ride': ScreenKeys.tripChat,
  '/profile': ScreenKeys.profile,
  '/edit-profile': ScreenKeys.profileEdit,
  '/verify-email': ScreenKeys.profileVerifyEmail,
  '/more': ScreenKeys.more,
  '/detail/earnings': ScreenKeys.earnings,
  '/detail/performance': ScreenKeys.performance,
  '/detail/wallet': ScreenKeys.wallet,
  '/detail/notifications': ScreenKeys.notifications,
  '/detail/shifts': ScreenKeys.shifts,
  '/detail/incentives': ScreenKeys.incentives,
  '/detail/subscription': ScreenKeys.subscription,
  '/detail/kyc': ScreenKeys.kyc,
  '/detail/help': ScreenKeys.support,
  '/detail/support': ScreenKeys.support,
  '/detail/:kind': ScreenKeys.moreDetail,
  '/support': ScreenKeys.support,
  '/support/tickets': ScreenKeys.supportTickets,
  '/support/tickets/new': ScreenKeys.supportTicketNew,
  '/support/tickets/:ticketId': ScreenKeys.supportTicketThread,
};
