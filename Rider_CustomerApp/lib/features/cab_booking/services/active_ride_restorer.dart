import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/constants/app_constants.dart';
import '../../../core/socket/socket_service.dart';
import '../../../core/storage/secure_storage.dart';
import '../data/booking_repository.dart';
import '../domain/booking_details.dart';
import '../providers/booking_flow_provider.dart';

/// Routes of the ride screens the restore can open.
class ActiveRideRoutes {
  const ActiveRideRoutes._();

  static const String locateDriver = '/locate-driver';
  static const String liveRide = '/ride-active';
  static const String summary = '/booking-confirmation';

  /// Every ride screen: a restore never navigates away from one of these (they move on by themselves).
  static const Set<String> rideScreens = {locateDriver, liveRide, '/live-navigation', summary};

  /// Screens a restore may replace with the ride screen: the home tabs and lists, where the user is not in the middle
  /// of something else (booking a new ride, a form, a call).
  static const Set<String> replaceable = {'/home', '/bookings', '/support', '/profile', '/my-trips', '/notifications'};
}

/// The screen for a ride in [status]: finding a driver, the live ride, or the
/// summary while the fare is still owed (RIDE_COMPLETED, PAYMENT_PENDING or
/// PAYMENT_FAILED and not [paid]: the cash card / payment retry). Null for a
/// scheduled ride and for one that is over, including a paid one
/// (PAYMENT_COMPLETED, CLOSED): the ride service still reports a
/// PAYMENT_COMPLETED ride as "active", and reopening its summary on every
/// start/resume brought the rating popup back again and again (9.9).
///
/// A finished ride comes back only when the customer still has to act in the app: an online payment that is due or
/// failed. A WALLET ride is settled by the server and a CASH ride is confirmed by the driver, so neither is ever
/// reopened (a wallet ride stuck in PAYMENT_PENDING otherwise reopened its summary and rating on every start).
String? activeRideRoute(String status, {bool paid = false, String? paymentMethod}) {
  if (RideStatuses.ended.contains(status) || status == RideStatuses.scheduled) return null;
  if (RideStatuses.tripFinished.contains(status)) {
    final method = paymentMethod?.trim().toUpperCase();
    final customerMustPay = method != null && !RidePaymentMethods.settledWithoutCustomer.contains(method);
    return !paid && customerMustPay && RideStatuses.restorableAfterTrip.contains(status)
        ? ActiveRideRoutes.summary
        : null;
  }
  if (RideStatuses.driverOnRide.contains(status)) return ActiveRideRoutes.liveRide;
  return ActiveRideRoutes.locateDriver;
}

/// Whether a restore found while the user is on [currentLocation] should
/// navigate to [target]: only from a replaceable screen, never from a ride
/// screen (those follow the ride themselves) or the middle of another flow.
bool shouldNavigateToActiveRide(String? currentLocation, String target) {
  if (currentLocation == null || currentLocation == target) return false;
  if (ActiveRideRoutes.rideScreens.contains(currentLocation)) return false;
  return ActiveRideRoutes.replaceable.contains(currentLocation);
}

/// Result of a restore: the ride and the screen it belongs on.
class ActiveRideRestore {
  const ActiveRideRestore({required this.ride, required this.route});

  final BookingDetails ride;
  final String route;
}

final activeRideRestorerProvider = Provider<ActiveRideRestorer>((ref) {
  final repository = ref.watch(bookingRepositoryProvider);
  final storage = ref.watch(secureStorageProvider);
  return ActiveRideRestorer(
    fetchActiveRideId: () async => repository.fetchActiveRideId(customerId: await storage.getUserId()),
    fetchRide: repository.fetchRideStatus,
    flow: () => ref.read(bookingFlowProvider.notifier),
    currentRideId: () => ref.read(bookingFlowProvider).rideId,
    subscribe: (rideId) => ref.read(socketServiceProvider).subscribeToRideLifecycleEvents(rideId),
    hasSession: () async => (await storage.getToken()) != null,
  );
});

/// Brings back the customer's ride in flight after the app was killed, on
/// login and on resume (B4): asks the ride service for the active ride (the
/// customer comes from the token), seeds the booking flow with it, subscribes
/// to its topic and says which screen it belongs on.
class ActiveRideRestorer {
  ActiveRideRestorer({
    required Future<String?> Function() fetchActiveRideId,
    required Future<BookingDetails> Function(String rideId) fetchRide,
    required BookingFlowNotifier Function() flow,
    required String? Function() currentRideId,
    required void Function(String rideId) subscribe,
    required Future<bool> Function() hasSession,
  })  : _fetchActiveRideId = fetchActiveRideId,
        _fetchRide = fetchRide,
        _flow = flow,
        _currentRideId = currentRideId,
        _subscribe = subscribe,
        _hasSession = hasSession;

  final Future<String?> Function() _fetchActiveRideId;
  final Future<BookingDetails> Function(String rideId) _fetchRide;
  final BookingFlowNotifier Function() _flow;
  final String? Function() _currentRideId;
  final void Function(String rideId) _subscribe;
  final Future<bool> Function() _hasSession;
  Future<ActiveRideRestore?>? _inFlight;

  /// The restored ride and its screen, or null when there is none (or no
  /// session, or the read failed: best effort, the next start/resume retries).
  Future<ActiveRideRestore?> restore() => _inFlight ??= _restore().whenComplete(() => _inFlight = null);

  Future<ActiveRideRestore?> _restore() async {
    try {
      if (!await _hasSession()) return null;
      final rideId = await _fetchActiveRideId();
      if (rideId == null) return null;
      final ride = await _fetchRide(rideId);
      final route = activeRideRoute(ride.status, paid: ride.isPaid, paymentMethod: ride.paymentMethod);
      if (route == null) return null;
      // Never replace a booking the user is in the middle of (a socket reconnect during a new booking used to swap the
      // new ride for the old one, so the booking screens jumped to the old ride's summary and rating).
      final current = _currentRideId();
      if (current != null && current != ride.rideId) return null;
      final flow = _flow();
      if (current == ride.rideId) {
        flow.reconcileRideStatus(ride);
      } else {
        flow.restoreBooking(ride);
        // Driver details (name, vehicle, OTP) come with the reconcile path.
        flow.reconcileRideStatus(ride);
      }
      _subscribe(ride.rideId);
      return ActiveRideRestore(ride: ride, route: route);
    } catch (_) {
      return null;
    }
  }
}
