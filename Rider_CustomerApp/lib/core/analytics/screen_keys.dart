import '../../features/support/support_constants.dart';
import '../../features/wallet_credits/wallet_credits_constants.dart';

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
  static const String emailLogin = 'auth.email_login';
  static const String register = 'auth.register';
  static const String otp = 'auth.otp';
  static const String kycOnboarding = 'auth.kyc_onboarding';

  // home / shell tabs
  static const String home = 'home.main';
  static const String bookings = 'rides.bookings';
  static const String support = 'support.center';
  static const String profile = 'profile.overview';

  // rides
  static const String myTrips = 'rides.my_trips';
  static const String bookRide = 'rides.book';
  static const String pickupMap = 'rides.pickup_map';
  static const String dropLocation = 'rides.drop_location';
  static const String vehicleSelect = 'rides.vehicle_select';
  static const String placeSearch = 'rides.place_search';
  static const String chooseOnMap = 'rides.choose_on_map';
  static const String confirmDetails = 'rides.confirm_details';
  static const String locateDriver = 'rides.locate_driver';
  static const String rideActive = 'rides.active';
  static const String liveNavigation = 'rides.live_navigation';
  static const String bookingConfirm = 'rides.booking_confirm';
  static const String driverFeedback = 'rides.driver_feedback';
  static const String chat = 'rides.chat';

  // offers / payments / corporate
  static const String offers = 'offers.live';
  /// Retired with the customer-side cash confirmation screen (the driver confirms cash now). Kept so the key
  /// is never reused for another screen: it is queryable audit history.
  static const String cashConfirmation = 'payments.cash_confirmation';
  static const String splitFare = 'payments.split_fare';
  static const String addMoney = 'payments.add_money';
  static const String wallet = 'payments.wallet';
  static const String walletCredits = 'wallet.credits';
  static const String corporateAccount = 'corporate.account';

  // notifications
  static const String notifications = 'notifications.inbox';

  // safety
  static const String safety = 'safety.center';
  static const String trustedContacts = 'safety.trusted_contacts';

  // profile / settings
  static const String editProfile = 'profile.edit';
  static const String profileDetail = 'profile.detail';
  static const String savedPlaces = 'profile.saved_places';
  static const String appearance = 'profile.appearance';
  static const String privacy = 'profile.privacy';
  static const String deleteAccount = 'profile.delete_account';

  // help / legal
  static const String faq = 'support.faq';
  static const String contactUs = 'support.contact';
  static const String myTickets = 'support.my_tickets';
  static const String ticketThread = 'support.ticket_thread';
  static const String terms = 'legal.terms';
}

/// GoRoute path template (full path, ShellRoute is transparent) -> screen key.
const Map<String, String> screenKeyByRoute = {
  '/splash': ScreenKeys.splash,
  '/onboarding': ScreenKeys.intro,
  '/login': ScreenKeys.login,
  '/email-login': ScreenKeys.emailLogin,
  '/register': ScreenKeys.register,
  '/otp': ScreenKeys.otp,
  '/kyc-onboarding': ScreenKeys.kycOnboarding,
  '/home': ScreenKeys.home,
  '/bookings': ScreenKeys.bookings,
  '/support': ScreenKeys.support,
  '/profile': ScreenKeys.profile,
  '/my-trips': ScreenKeys.myTrips,
  '/offers': ScreenKeys.offers,
  '/book-ride': ScreenKeys.bookRide,
  '/pickup-map': ScreenKeys.pickupMap,
  '/drop-location': ScreenKeys.dropLocation,
  '/vehicle-select': ScreenKeys.vehicleSelect,
  '/place-search': ScreenKeys.placeSearch,
  '/choose-on-map': ScreenKeys.chooseOnMap,
  '/confirm-details': ScreenKeys.confirmDetails,
  '/locate-driver': ScreenKeys.locateDriver,
  '/ride-active': ScreenKeys.rideActive,
  '/live-navigation': ScreenKeys.liveNavigation,
  '/booking-confirmation': ScreenKeys.bookingConfirm,
  '/driver-feedback': ScreenKeys.driverFeedback,
  '/chat/:rideId': ScreenKeys.chat,
  '/notifications': ScreenKeys.notifications,
  '/split-fare': ScreenKeys.splitFare,
  '/corporate-account': ScreenKeys.corporateAccount,
  '/trusted-contacts': ScreenKeys.trustedContacts,
  '/edit-profile': ScreenKeys.editProfile,
  '/add-money': ScreenKeys.addMoney,
  '/wallet': ScreenKeys.wallet,
  WalletCreditsRoutes.credits: ScreenKeys.walletCredits,
  '/appearance': ScreenKeys.appearance,
  '/safety': ScreenKeys.safety,
  '/faq': ScreenKeys.faq,
  '/delete-account': ScreenKeys.deleteAccount,
  '/contact-us': ScreenKeys.contactUs,
  SupportRoutes.myTickets: ScreenKeys.myTickets,
  SupportRoutes.ticketThreadTemplate: ScreenKeys.ticketThread,
  '/terms': ScreenKeys.terms,
  '/profile-detail': ScreenKeys.profileDetail,
  '/saved-places': ScreenKeys.savedPlaces,
  '/privacy': ScreenKeys.privacy,
};
