/// Centralizes every REST/WebSocket path segment the driver app calls,
/// grouped by the microservice (or monolith module) that owns it.
///
/// Each service's *base* URL (host + `/api`, no version) lives in
/// [AppConfig] — that's the part that changes per environment. The version
/// segment lives here, baked into each path (e.g. `/v1/drivers`), so
/// bumping one endpoint to a new API version is a one-line change to that
/// method rather than a change to AppConfig (which would affect every
/// endpoint on that service at once) or a grep across every repository
/// method.
///
/// To move a single endpoint to v2: change just that method's returned
/// path (e.g. `drivers()` from `/v1/drivers` to `/v2/drivers`) —
/// everything else on the service stays on v1 until moved the same way.
library;

/// Rider_RideService (`AppConfig.rideServiceBaseUrl`) — trip lifecycle
/// actions the driver drives, chat, call signaling.
class RideServiceEndpoints {
  const RideServiceEndpoints._();

  static String ride(String rideId) => '/v1/ride/rides/$rideId';
  /// Paged ride list; with `driverId` it returns every ride (active and finished) of that driver.
  static String history() => '/v1/ride/rides/history';
  static String driverArriving(String rideId) => '/v1/ride/rides/$rideId/driver-arriving';
  static String driverArrived(String rideId) => '/v1/ride/rides/$rideId/driver-arrived';
  static String start(String rideId) => '/v1/ride/rides/$rideId/start';
  static String complete(String rideId) => '/v1/ride/rides/$rideId/complete';
  /// Driver asks to end the trip before the drop; the customer accepts or declines.
  static String earlyDrop(String rideId) => '/v1/ride/rides/$rideId/early-drop';
  static String confirmCash(String rideId) => '/v1/ride/rides/$rideId/confirm-cash';
  /// The driver received a cash or UPI ride's fare directly (body `{channel: CASH|UPI}`).
  static String confirmCollection(String rideId) => '/v1/ride/rides/$rideId/confirm-collection';
  static String cancel(String rideId) => '/v1/ride/rides/$rideId/cancel';
  static String sos(String rideId) => '/v1/ride/rides/$rideId/sos';
  static String chat(String rideId) => '/v1/ride/rides/$rideId/chat';
  static String callInitiate(String rideId) => '/v1/ride/rides/$rideId/call/initiate';
  static String callAnswer(String rideId) => '/v1/ride/rides/$rideId/call/answer';
  static String callDecline(String rideId) => '/v1/ride/rides/$rideId/call/decline';
  static String callEnd(String rideId) => '/v1/ride/rides/$rideId/call/end';
}

/// Rider_DispatchService (`AppConfig.dispatchServiceBaseUrl`) — driver
/// profile/vehicle/KYC-document CRUD, online status, offer acceptance.
class DispatchServiceEndpoints {
  const DispatchServiceEndpoints._();

  static String drivers() => '/v1/dispatch/drivers';
  static String driver(String driverId) => '/v1/dispatch/drivers/$driverId';
  static String driverStatus(String driverId) => '/v1/dispatch/drivers/$driverId/status';
  static String driverDocuments(String driverId) => '/v1/dispatch/drivers/$driverId/documents';
  /// The driver's payout bank account (GET answers it with the number masked, PUT saves it).
  static String driverPayoutAccount(String driverId) => '/v1/dispatch/drivers/$driverId/payout-account';
  static String offerAccept(String rideId) => '/v1/dispatch/offers/$rideId/accept';
  static String offerDecline(String rideId) => '/v1/dispatch/offers/$rideId/decline';
}

/// Rider_LocationService (`AppConfig.locationServiceBaseUrl`) — driver GPS
/// ping and route/ETA computation.
class LocationServiceEndpoints {
  const LocationServiceEndpoints._();

  static String driverPing(String driverId) => '/v1/location/drivers/$driverId/ping';
  /// Routed path + ETA between two points; the backend uses OSRM or Google per its profile.
  static String route() => '/v1/location/route';
}

/// Rider_UAM (`AppConfig.uamBaseUrl`) — identity/auth (register, OTP,
/// Google/local login). No version segment is added here: UAM's base URL
/// already carries both the version AND the `/uam` module segment
/// (`.../api/v1/uam`), unlike the services above where version sits alone
/// right after `/api` — moving it into the path here would change the
/// resulting URL's segment order, not just where the "v1" text lives.
class UamServiceEndpoints {
  const UamServiceEndpoints._();

  static String sendPhoneOtp() => '/identity/auth/phone/send-otp';
  static String verifyPhoneOtp() => '/identity/auth/phone/verify-otp';
  static String sendEmailOtp() => '/identity/auth/email/send-otp';
  static String verifyEmailOtp() => '/identity/auth/email/verify-otp';
  static String login() => '/identity/auth/login';
  static String register() => '/identity/auth/register';
  static String refresh() => '/identity/auth/refresh';
  /// Public list of the organizations open for self-signup to an application (`?applicationCode=`).
  static String signupOrganizations() => '/identity/auth/signup-organizations';

  /// Path prefix every endpoint above shares — used only to detect "this
  /// failing request already was a UAM auth call" so the 401-retry
  /// interceptor never tries to refresh-and-retry a refresh call itself.
  static const String authPathPrefix = '/identity/auth/';
}

/// Rider_NMS (`AppConfig.nmsBaseUrl`) — FCM device-token registration. No
/// version segment added here: NMS's version (v1) is baked into
/// `AppConfig.nmsBaseUrl` wholesale, same as UAM above, since NMS's own
/// controllers reinsert the literal "nms" segment right after "v1" too.
class NmsServiceEndpoints {
  const NmsServiceEndpoints._();

  static String fcmToken() => '/devices/fcm-token';
  /// The signed-in user's own in-app notification inbox (newest first, paged).
  static String inAppNotifications() => '/in-app/notifications';
  static String inAppNotificationsReadAll() => '/in-app/notifications/read-all';
}

/// Rider_OnboardingService (`AppConfig.onboardingBaseUrl`, which is the full service prefix
/// `/api/v1/onboarding`) — schema-driven KYC/questionnaire runtime. `type` is the onboarding type
/// code (e.g. "DRIVER") admins author schemas for; the service serves `/api/v1/onboarding/{type}/...`
/// itself and the gateway forwards it unchanged.
class OnboardingServiceEndpoints {
  const OnboardingServiceEndpoints._();

  static String activeSchema(String type) => '/$type/active-schema';
  static String submissions(String type) => '/$type/submissions';
  static String submission(String type, String id) => '/$type/submissions/$id';
  static String submit(String type, String id) => '/$type/submissions/$id/submit';
  static String documents(String type, String id) => '/$type/submissions/$id/documents';
  /// Public: the franchises (each with its city) a new applicant may join (`?organizationCode=`).
  static String franchiseOptions(String type) => '/$type/franchise-options';
}

/// Rider_DriverEarningsService (`AppConfig.driverEarningsServiceBaseUrl`) — earnings, trips today,
/// performance, payments, incentives and payout requests. Responses are bare JSON (no `object` wrapper).
class DriverEarningsServiceEndpoints {
  const DriverEarningsServiceEndpoints._();

  static String earnings(String driverId) => '/v1/driver-earnings/drivers/$driverId/earnings';
  static String tripsToday(String driverId) => '/v1/driver-earnings/drivers/$driverId/trips-today';
  static String payments(String driverId) => '/v1/driver-earnings/drivers/$driverId/payments';
  static String performance(String driverId) => '/v1/driver-earnings/drivers/$driverId/performance';
  static String incentives(String driverId) => '/v1/driver-earnings/drivers/$driverId/incentives';
  static String incentivesWeekly(String driverId) => '/v1/driver-earnings/drivers/$driverId/incentives/weekly';
  static String incentivesCalculate(String driverId) => '/v1/driver-earnings/drivers/$driverId/incentives/calculate';
  static String payoutRequests(String driverId) => '/v1/driver-earnings/drivers/$driverId/payout-requests';
}

/// Rider_WalletService (`AppConfig.walletServiceBaseUrl`) — the caller's own credit wallet; identity
/// comes from the token, so no driver id is sent.
class WalletServiceEndpoints {
  const WalletServiceEndpoints._();

  static String me() => '/v1/wallet/me';
}

/// Rider_ConfigService public content (`AppConfig.configServiceBaseUrl`).
class ConfigServiceEndpoints {
  const ConfigServiceEndpoints._();

  /// The organization's helpline: `{supportPhone, supportEmail, supportWhatsapp}`, each nullable.
  static String supportContacts() => '/v1/config/public/support-contacts';
}

/// Rider_AdminAPI self-service help desk (`AppConfig.adminApiBaseUrl`). The
/// requester (driver), its type and organization come from the token.
class HelpdeskEndpoints {
  const HelpdeskEndpoints._();

  static String tickets() => '/v1/helpdesk/tickets';
  static String ticket(String ticketId) => '/v1/helpdesk/tickets/$ticketId';
  static String messages(String ticketId) => '/v1/helpdesk/tickets/$ticketId/messages';
}

/// STOMP destinations. These are not REST paths and carry no API version —
/// Rider_RideService's own broker is in-process and topic names are just
/// "/topic/rides/{id}...", unrelated to its REST context-path/version. Rider_RideService's
/// broker accepts "/" freely in topic names.
class SocketTopics {
  const SocketTopics._();

  static String driverOffers(String driverId) => '/topic/drivers/$driverId/offers';
  static String rideLifecycle(String rideId) => '/topic/rides/$rideId';
  static String rideCall(String rideId) => '/topic/rides/$rideId/call';
}

/// Rider_CustomerService (`AppConfig.customerServiceBaseUrl`): the driver's rating of the rider. The driver comes from
/// the token; the service checks the caller drove the ride and that it is finished.
class CustomerServiceEndpoints {
  const CustomerServiceEndpoints._();

  static String customerRating(String rideId) => '/v1/customer/rides/$rideId/customer-rating';
}
