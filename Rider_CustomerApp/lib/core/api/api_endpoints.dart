/// Centralizes every REST/WebSocket path segment the customer app calls,
/// grouped by the microservice (or monolith module) that owns it.
///
/// Each service's *base* URL (host + `/api`, no version) lives in
/// [AppConfig] — that's the part that changes per environment. The version
/// segment lives here, baked into each path (e.g. `/v1/rides`), so bumping
/// one endpoint to a new API version is a one-line change to that method
/// rather than a change to AppConfig (which would affect every endpoint on
/// that service at once) or a grep across every repository method.
///
/// To move a single endpoint to v2: change just that method's returned
/// path (e.g. `rides()` from `/v1/rides` to `/v2/rides`) — everything else
/// on the service stays on v1 until moved the same way.
library;

/// Rider_RideService (`AppConfig.rideServiceBaseUrl`) — ride lifecycle,
/// scheduled rides, history, chat, call signaling.
class RideServiceEndpoints {
  const RideServiceEndpoints._();

  static String rides() => '/v1/ride/rides';
  static String scheduledRides() => '/v1/ride/rides/scheduled';
  static String ride(String rideId) => '/v1/ride/rides/$rideId';
  static String history() => '/v1/ride/rides/history';
  static String activeRide() => '/v1/ride/rides/active';
  static String cancel(String rideId) => '/v1/ride/rides/$rideId/cancel';
  static String start(String rideId) => '/v1/ride/rides/$rideId/start';
  static String complete(String rideId) => '/v1/ride/rides/$rideId/complete';
  static String sos(String rideId) => '/v1/ride/rides/$rideId/sos';
  static String chat(String rideId) => '/v1/ride/rides/$rideId/chat';
  static String callInitiate(String rideId) => '/v1/ride/rides/$rideId/call/initiate';
  static String callAnswer(String rideId) => '/v1/ride/rides/$rideId/call/answer';
  static String callDecline(String rideId) => '/v1/ride/rides/$rideId/call/decline';
  static String callEnd(String rideId) => '/v1/ride/rides/$rideId/call/end';

  /// Customer's answer to the driver's early-drop request (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.3).
  static String earlyDropAccept(String rideId) => '/v1/ride/rides/$rideId/early-drop/accept';
  static String earlyDropDecline(String rideId) => '/v1/ride/rides/$rideId/early-drop/decline';

  /// POST creates (or returns the active) live trip share link, DELETE revokes it (7.4).
  static String shareLinks(String rideId) => '/v1/ride/rides/$rideId/share-links';

  /// Not backed by a confirmed real endpoint yet — see
  /// BookingRepository.getCancellationReasons for why this is kept anyway.
  static String cancellationReasons() => '/v1/ride/cancellation-reasons';
}

/// Rider_LocationService (`AppConfig.locationServiceBaseUrl`) — geocoding,
/// routing, nearby-driver search.
class LocationServiceEndpoints {
  const LocationServiceEndpoints._();

  static String geocode() => '/v1/location/geocode';
  static String route() => '/v1/location/route';
  static String reverseGeocode() => '/v1/location/reverse-geocode';
  static String nearbyDrivers() => '/v1/location/drivers/nearby';
}

/// Rider_PricingService (`AppConfig.pricingServiceBaseUrl`) — fare
/// estimation and promo validation.
class PricingServiceEndpoints {
  const PricingServiceEndpoints._();

  static String estimate() => '/v1/pricing/estimate';
  static String validatePromo() => '/v1/pricing/promo/validate';
}

/// Rider_PaymentService (`AppConfig.paymentServiceBaseUrl`) — ride payments, wallet
/// top-up/balance/transactions, split-fare.
class PaymentServiceEndpoints {
  const PaymentServiceEndpoints._();

  /// POST creates the payment (and its Razorpay order) for a ride; GET `.../{paymentId}` reads it.
  static String payments() => '/v1/payment/payments';
  static String paymentById(String paymentId) => '/v1/payment/payments/$paymentId';

  /// POST asks the gateway for the payment's live status and applies it (no webhook needed).
  static String paymentReconcile(String paymentId) => '/v1/payment/payments/$paymentId/reconcile';

  static String walletTopup() => '/v1/payment/wallet/topup';
  static String walletTopupStatus(String topupId) => '/v1/payment/wallet/topup/$topupId';
  static String walletBalance(String userId) => '/v1/payment/wallet/$userId/balance';
  static String walletTransactions(String userId) => '/v1/payment/wallet/$userId/transactions';
  static String splitFare() => '/v1/payment/split-fare';
  static String splitFareStatus(String splitId) => '/v1/payment/split-fare/$splitId';
  static String splitFareParticipantPay(String splitId, int participantOrder) =>
      '/v1/payment/split-fare/$splitId/participants/$participantOrder/pay';
}

/// Rider_WalletService (`AppConfig.walletServiceBaseUrl`) — RealBoom credits:
/// the signed-in customer's own shared credit balance, per-app breakdown and
/// history. Identity is the JWT subject; these paths never carry a user id.
class WalletServiceEndpoints {
  const WalletServiceEndpoints._();

  static String me() => '/v1/wallet/me';
  static String myTransactions() => '/v1/wallet/me/transactions';
  static String myTransaction(String journalId) =>
      '/v1/wallet/me/transactions/${Uri.encodeComponent(journalId)}';
}

/// Rider_UAM (`AppConfig.uamBaseUrl`) — identity/auth (register, OTP,
/// Google/local login). No version segment is added here: UAM's base URL
/// already carries both the version AND the `/uam` module segment
/// (`.../api/v1/uam`), unlike the other services above where version sits
/// alone right after `/api` — moving it into the path here would change the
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
}

/// Rider_CustomerService (`AppConfig.customerServiceBaseUrl`) — customer
/// profile data.
class CustomerServiceEndpoints {
  const CustomerServiceEndpoints._();

  static String customers() => '/v1/customer/customers';
  static String customer(String userId) => '/v1/customer/customers/$userId';
  static String profileImage(String userId) => '/v1/customer/customers/$userId/profile-image';
  static String privacyPreferences(String userId) => '/v1/customer/customers/$userId/privacy-preferences';
  static String emergencyContact(String userId) => '/v1/customer/customers/$userId/emergency-contact';
  static String rating(String rideId) => '/v1/customer/rides/$rideId/rating';
  static String customerRatings(String userId) => '/v1/customer/customers/$userId/ratings';
  static String savedPlaces(String userId) => '/v1/customer/customers/$userId/saved-places';
  static String searchHistory(String userId) => '/v1/customer/customers/$userId/search-history';
  static String rideInvoice(String userId, String rideId) =>
      '/v1/customer/customers/$userId/rides/$rideId/invoice';
  static String corporateForCustomer(String customerId) => '/v1/customer/corporate/customer/$customerId';
  static String corporateEnroll() => '/v1/customer/corporate/enroll';
  static String corporateDeactivate(String customerId) => '/v1/customer/corporate/customer/$customerId/enroll';
  static String offers() => '/v1/customer/offers';
}

/// Rider_AdminAPI help desk (`AppConfig.adminApiBaseUrl`) — the signed-in
/// customer's own support tickets and their message thread (7.5). The
/// requester comes from the token; no user id is ever sent. Replaces the
/// retired Rider_CustomerService `/v1/customer/support/tickets`.
class HelpdeskEndpoints {
  const HelpdeskEndpoints._();

  static String tickets() => '/v1/helpdesk/tickets';
  static String ticket(String ticketId) => '/v1/helpdesk/tickets/${Uri.encodeComponent(ticketId)}';
  static String messages(String ticketId) => '/v1/helpdesk/tickets/${Uri.encodeComponent(ticketId)}/messages';
}

/// Rider_ConfigService public content (`AppConfig.configServiceBaseUrl`).
class ConfigServiceEndpoints {
  const ConfigServiceEndpoints._();

  /// Helpline phone, email and WhatsApp of the session's organization (7.6).
  static String supportContacts() => '/v1/config/public/support-contacts';

  /// Active promotional banners (`PublicBanner`: id, title, imageUrl, linkUrl, displayOrder); no token needed.
  static String banners() => '/v1/config/public/banners';

  /// Bookable vehicle types of the session's organization (`PublicVehicleTypeView`: code, name, category,
  /// passengerCapacity, airConditioned, icon, sortOrder); active ones only, in display order.
  static String vehicleTypes() => '/v1/config/public/vehicle-types';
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
}

/// STOMP destinations. These are not REST paths and carry no API version —
/// Rider_RideService's own broker is in-process and topic names are just
/// "/topic/rides/{id}...", unrelated to its REST context-path/version. The
/// monolith socket's topics use "." as the path-style separator (RabbitMQ's
/// STOMP plugin rejects embedded "/" in a routing key — see
/// socket_service.dart); Rider_RideService's broker has no such restriction,
/// so its topics use "/" freely.
class SocketTopics {
  const SocketTopics._();

  static String rideLifecycle(String rideId) => '/topic/rides/$rideId';
  static String rideChat(String rideId) => '/topic/rides/$rideId/chat';
  static String rideCall(String rideId) => '/topic/rides/$rideId/call';
}
