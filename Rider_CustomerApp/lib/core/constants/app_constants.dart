/// Hardcoded vocabulary shared across repositories/screens that isn't a
/// per-environment config value (that belongs in AppConfig) and isn't a
/// REST/WS path (that belongs in api_endpoints.dart) — vehicle-type codes,
/// role/status strings, default values, etc. Centralized so a renamed enum
/// value on the backend is a one-line change here instead of a grep for a
/// string literal across the app.
library;

/// The built-in vehicle types, used only until the organization's catalogue
/// has ever been loaded from Rider_ConfigService (VehicleTypeRepository, which
/// drives the one-call-per-type fare fan-out of BookingRepository.calculateFares).
/// Codes match Rider_PricingService's built-in rates.
const List<String> kVehicleTypes = [
  'BIKE',
  'AUTO',
  'CAB_ECONOMY',
  'CAB_PREMIUM',
  'BATTERY_CAB',
];

/// Actor-role strings sent to backends that key behavior off who performed
/// an action (cancellation attribution, SOS origin, call-signaling role).
class ActorRoles {
  const ActorRoles._();

  static const String customer = 'CUSTOMER';
  static const String driver = 'DRIVER';
}

class PaymentMethods {
  const PaymentMethods._();

  static const String cash = 'Cash';
  static const String wallet = 'Wallet';
  static const String upi = 'UPI';
  static const String card = 'Card';

  /// This app's spelling of each method by its upper-case backend code (RideResponse.paymentMethod is always upper
  /// case: CASH, UPI, CARD, WALLET, ...).
  static const Map<String, String> _byCode = {'CASH': cash, 'WALLET': wallet, 'UPI': upi, 'CARD': card};

  /// The app's spelling of a payment method in any case ('CASH', 'cash' -> 'Cash'); an unknown code is kept as it
  /// came, and null or blank gives null.
  static String? normalize(String? method) {
    final code = method?.trim().toUpperCase();
    if (code == null || code.isEmpty) return null;
    return _byCode[code] ?? method!.trim();
  }

  /// Case-insensitive comparison of a payment method with one of the constants above.
  static bool same(String? method, String expected) => method?.trim().toUpperCase() == expected.toUpperCase();

  static bool isCash(String? method) => same(method, cash);
  static bool isWallet(String? method) => same(method, wallet);
  static bool isUpi(String? method) => same(method, upi);

  /// Cash and UPI are paid to the driver directly (UPI to the driver's own UPI id, no payment gateway); the driver
  /// confirms the payment and the ride then shows as paid.
  static bool isDirectCollection(String? method) => isCash(method) || isUpi(method);
}

/// Static fallback for BookingRepository.getCancellationReasons — not backed
/// by a confirmed real endpoint (see that method's doc comment).
const List<Map<String, String>> kFallbackCancellationReasons = [
  {'code': 'DRIVER_NOT_ARRIVING', 'label': 'Driver is not arriving'},
  {'code': 'LONG_WAIT_TIME', 'label': 'Wait time is too long'},
  {'code': 'WRONG_PICKUP', 'label': 'Wrong pickup location'},
  {'code': 'CHANGED_PLANS', 'label': 'Plans have changed'},
  {'code': 'BOOKED_BY_MISTAKE', 'label': 'Booked by mistake'},
  {'code': 'FOUND_ALTERNATIVE', 'label': 'Found another option'},
  {'code': 'OTHER', 'label': 'Other reason'},
];

/// HTTP header used for the backend's @Idempotent aspect.
const String kIdempotencyKeyHeader = 'Idempotency-Key';

/// Rider_RideService's real RideStatus enum values (see RideStatus.java) —
/// the exact strings RideResponse.status carries. Several screens used to
/// compare against the OLD monolith's different status vocabulary
/// (EN_ROUTE/ARRIVED/STARTED/COMPLETED instead of DRIVER_ARRIVING/
/// DRIVER_AT_PICKUP/RIDE_STARTED/RIDE_COMPLETED) — harmless while the
/// monolith socket was the only source of these values, but silently wrong
/// once ride creation moved to RideService, whose real status string never
/// matched those checks. Fixed by making every consumer (and
/// BookingFlowNotifier.handleRideEvent, which used to synthesize the old
/// vocabulary) agree on this one.
/// Rider_PaymentService payment statuses and how the app confirms a payment after Razorpay checkout.
class PaymentStatuses {
  const PaymentStatuses._();

  /// The money has been taken.
  static const Set<String> paid = {'CAPTURED', 'SETTLED'};

  /// The payment will not complete.
  static const Set<String> failed = {'FAILED', 'CANCELLED', 'EXPIRED', 'REVERSED', 'AMOUNT_MISMATCH'};

  /// How many times, and how far apart, the app asks for the outcome while Razorpay catches up.
  static const int confirmAttempts = 6;
  static const Duration confirmDelay = Duration(seconds: 2);
}

/// Values of RideResponse.paymentStatus (Rider_RideService's own record of the ride's payment).
class RidePaymentStatuses {
  const RidePaymentStatuses._();

  static const String completed = 'COMPLETED';
}

/// Ride payment methods as the ride service sends them (upper case).
class RidePaymentMethods {
  const RidePaymentMethods._();

  static const String cash = 'CASH';
  static const String wallet = 'WALLET';

  /// Settled without the customer doing anything in the app: the server charges the wallet, the driver confirms cash.
  static const Set<String> settledWithoutCustomer = {cash, wallet};
}

class RideStatuses {
  const RideStatuses._();

  static const String scheduled = 'SCHEDULED';
  static const String created = 'CREATED';
  static const String searching = 'SEARCHING';
  static const String driverAssigned = 'DRIVER_ASSIGNED';
  static const String driverAccepted = 'DRIVER_ACCEPTED';
  static const String driverArriving = 'DRIVER_ARRIVING';
  static const String driverAtPickup = 'DRIVER_AT_PICKUP';
  static const String rideStarted = 'RIDE_STARTED';
  static const String rideCompleted = 'RIDE_COMPLETED';
  static const String paymentPending = 'PAYMENT_PENDING';
  static const String paymentCompleted = 'PAYMENT_COMPLETED';
  static const String closed = 'CLOSED';
  static const String cancelled = 'CANCELLED';
  static const String expired = 'EXPIRED';
  static const String noDriver = 'NO_DRIVER';
  static const String paymentFailed = 'PAYMENT_FAILED';

  /// The driver asked to end the trip before the drop and waits for the customer's answer (7.3). Accepting completes
  /// the ride; declining (or a timeout with action REJECT) moves it back to RIDE_STARTED.
  static const String earlyDropRequested = 'EARLY_DROP_REQUESTED';

  /// The customer is in the car: the trip has started and is not over yet.
  static const Set<String> inTrip = {rideStarted, earlyDropRequested};

  /// A driver is on the ride (assigned, on the way, at pickup or driving).
  static const Set<String> driverOnRide = {
    driverAssigned,
    driverAccepted,
    driverArriving,
    driverAtPickup,
    rideStarted,
    earlyDropRequested,
  };

  /// Statuses in which a live trip share link may be created (7.4: DRIVER_ASSIGNED..RIDE_STARTED or
  /// EARLY_DROP_REQUESTED).
  static const Set<String> shareable = driverOnRide;

  /// The trip is over and payment is next. RideService moves a completed ride straight on to PAYMENT_PENDING, so the
  /// app seldom sees RIDE_COMPLETED itself; every one of these means "show the payment/summary screen".
  /// PAYMENT_FAILED also belongs here: it is reached only after the trip, and the summary screen is where it is retried.
  static const Set<String> tripFinished = {rideCompleted, paymentPending, paymentFailed, paymentCompleted, closed};

  /// Statuses after which the ride never changes again, so there is nothing left to poll for or listen to.
  /// RIDE_COMPLETED, PAYMENT_PENDING, PAYMENT_FAILED and PAYMENT_COMPLETED are not here: the ride still moves on to
  /// CLOSED (for a cash ride RideService publishes only the RIDE_CLOSED event once the driver confirms the cash).
  static const Set<String> ended = {closed, cancelled, expired, noDriver};

  /// The trip is over (shown under "Completed" in My Trips together with [paymentDue]).
  static const Set<String> completed = {rideCompleted, paymentCompleted, closed};

  /// The trip is over but the fare has not been settled yet.
  static const Set<String> paymentDue = {paymentPending, paymentFailed};

  /// After the trip, the statuses whose summary a restart/resume brings back: the fare is still owed. A paid ride
  /// (PAYMENT_COMPLETED, CLOSED) is never reopened by itself.
  static const Set<String> restorableAfterTrip = {rideCompleted, paymentPending, paymentFailed};

  /// The fare has been settled.
  static const Set<String> paid = {paymentCompleted, closed};

  /// Local-only sentinel this app sets right after requestRide succeeds,
  /// before the first real status is known — never a value RideService
  /// itself returns.
  static const String localPending = 'PENDING';

  /// The ride is booked and still waiting for a driver to accept (including this app's own [localPending]).
  static const Set<String> searchingForDriver = {localPending, created, searching};
}
