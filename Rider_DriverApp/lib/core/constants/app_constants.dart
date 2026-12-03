/// Hardcoded vocabulary shared across repositories/screens that isn't a
/// per-environment config value (that belongs in AppConfig) and isn't a
/// REST/WS path (that belongs in api_endpoints.dart) — role/status strings,
/// default values, etc. Centralized so a renamed enum value on the backend
/// is a one-line change here instead of a grep for a string literal across
/// the app.
library;

/// Actor-role strings sent to backends that key behavior off who performed
/// an action (cancellation attribution, SOS origin, call-signaling role).
class ActorRoles {
  const ActorRoles._();

  static const String driver = 'DRIVER';
  static const String customer = 'CUSTOMER';
}

/// Rider_DispatchService's driver-status model.
class DriverStatuses {
  const DriverStatuses._();

  static const String available = 'AVAILABLE';
  static const String offline = 'OFFLINE';
}

/// HTTP header used for the backend's @Idempotent aspect.
const String kIdempotencyKeyHeader = 'Idempotency-Key';

/// Rider_RideService's real RideStatus enum values (see RideStatus.java) —
/// the exact strings RideResponse.status carries. Several screens used to
/// compare against the OLD monolith's different status vocabulary
/// (STARTED/COMPLETED instead of RIDE_STARTED/RIDE_COMPLETED, and no
/// DRIVER_ACCEPTED/DRIVER_ARRIVING/DRIVER_AT_PICKUP at all) — harmless while
/// the monolith was the source of these values, but silently wrong once
/// trip actions moved to RideService, whose real status string never
/// matched those checks.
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
  /// The driver asked to end the trip before the drop; the customer decides.
  static const String earlyDropRequested = 'EARLY_DROP_REQUESTED';
  static const String rideCompleted = 'RIDE_COMPLETED';
  static const String paymentPending = 'PAYMENT_PENDING';
  static const String paymentCompleted = 'PAYMENT_COMPLETED';
  static const String closed = 'CLOSED';
  static const String cancelled = 'CANCELLED';
  static const String expired = 'EXPIRED';
  static const String noDriver = 'NO_DRIVER';
  static const String paymentFailed = 'PAYMENT_FAILED';

  /// Local-only sentinel this app sets before the first real status is
  /// known — never a value RideService itself returns.
  static const String localPending = 'PENDING';
}

/// Ride payment methods and payment statuses as Rider_RideService stores them.
/// The backend's casing is not uniform (a cash ride is stored as "Cash"), so
/// always compare through [PaymentMethods.isCash] / [PaymentStatuses.isSettled].
class PaymentMethods {
  const PaymentMethods._();

  static const String cash = 'CASH';

  /// Paid to the driver's own UPI id (QR code or the customer app's UPI link), like cash: no gateway.
  static const String upi = 'UPI';

  static bool isCash(String? method) => method?.trim().toUpperCase() == cash;

  /// Cash and UPI rides are paid to the driver directly; the driver confirms the payment.
  static bool isDirectCollection(String? method) {
    final value = method?.trim().toUpperCase();
    return value == cash || value == upi;
  }

  static bool isUpi(String? method) => method?.trim().toUpperCase() == upi;
}

class PaymentStatuses {
  const PaymentStatuses._();

  static const String completed = 'COMPLETED';
  static const String failed = 'FAILED';

  /// Values that mean the customer's payment is settled.
  static const Set<String> settled = {completed, 'PAID', 'SUCCESS'};

  static bool isSettled(String? status) => settled.contains(status?.trim().toUpperCase());

  static bool isFailed(String? status) => status?.trim().toUpperCase() == failed;
}
