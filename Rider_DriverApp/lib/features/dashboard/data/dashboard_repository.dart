import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'dart:math';

import '../../../core/api/api_endpoints.dart';
import '../../../core/config/app_config.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/location/active_ride_relay.dart';
import '../../../core/models/money.dart';
import '../../../core/models/money_constants.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/trip_action_outbox.dart';
import '../../../core/socket/ride_cancellation.dart';
import '../../auth/data/auth_repository.dart';
import '../../trips/domain/booking_details.dart';
import '../../trips/domain/location_fix.dart';
import '../../trips/domain/ride_request.dart';
import '../../trips/domain/ride_snapshot.dart';
import '../../trips/domain/upi_payment_constants.dart';
import '../domain/dashboard_models.dart';
import '../domain/ride_request_events.dart';

final dashboardRepositoryProvider = Provider<DashboardRepository>((ref) {
  return DashboardRepository(
    rideDio: ref.watch(rideServiceDioProvider),
    dispatchDio: ref.watch(dispatchServiceDioProvider),
    earningsDio: ref.watch(driverEarningsServiceDioProvider),
    locationDio: ref.watch(locationServiceDioProvider),
    outbox: ref.watch(tripActionOutboxProvider),
  );
});

/// Trip-lifecycle actions (accept/en-route/arrived/complete/cancel), online-
/// status toggling, and location pings are migrated to Rider_RideService/
/// Rider_DispatchService/Rider_LocationService below. Dashboard analytics
/// (earnings/payouts/performance/today's-trips/ride-request-event logging)
/// and OTP verification stay on the monolith — see each method's own comment
/// for why (no confirmed extracted-service equivalent, or — for OTP — a real
/// gap: Rider_RideService's ride entity has otp/otpVerified fields but
/// nothing anywhere generates or verifies one yet).
class DashboardRepository {
  DashboardRepository({
    required Dio rideDio,
    required Dio dispatchDio,
    required Dio earningsDio,
    required Dio locationDio,
    required TripActionOutbox outbox,
  })  : _rideDio = rideDio,
        _dispatchDio = dispatchDio,
        _earningsDio = earningsDio,
        _locationDio = locationDio,
        _outbox = outbox;

  final Dio _rideDio;
  final Dio _dispatchDio;
  final Dio _earningsDio;
  final Dio _locationDio;
  final TripActionOutbox _outbox;

  /// Lets the backend's @Idempotent aspect dedupe a request that's actually
  /// retried at the transport layer (dropped response, proxy/OS-level
  /// re-delivery). Does not dedupe independent calls from this method being
  /// invoked twice (e.g. a UI double-tap) — that's guarded separately by the
  /// UI's own disabled-while-loading state. Not cryptographically unique;
  /// avoids a new `uuid` package dependency for something this low-stakes.
  ///
  /// The random bound must stay below 2^31: on web Dart ints follow JavaScript's 32-bit shift rules, so the
  /// previous `1 << 32` evaluated to 0 there and `nextInt(0)` threw before any request was sent.
  static const int _idempotencyRandomBound = 1 << 30;

  static String _idempotencyKey() =>
      '${DateTime.now().microsecondsSinceEpoch}-${Random().nextInt(_idempotencyRandomBound)}';

  /// POSTs a trip-mutating action with its idempotency key. On a network-class
  /// failure (no server response — e.g. connection dropped), queues the exact
  /// same request (same key, so a later successful replay is safely deduped
  /// against one that actually reached the server) for automatic retry once
  /// connectivity returns, then rethrows — today's UI error handling is
  /// unchanged, this only adds a background retry behind it.
  ///
  /// [dio] is whichever service's client the caller wants this specific
  /// action to hit (RideService/DispatchService/monolith all have trip-
  /// mutating actions now) — but TripActionOutbox.flush() always replays
  /// through its own single fixed Dio instance, so [url] must be the FULL
  /// absolute URL (base + path), not a path relative to [dio]'s own base.
  /// Dio posts to an absolute URL exactly as given regardless of which
  /// instance's baseUrl is configured, so this replays correctly even
  /// through a different Dio than the one that originally attempted it —
  /// every instance in this app shares the same auth-token interceptor.
  Future<Response> _postIdempotent(Dio dio, String url, Map<String, dynamic> data) async {
    final key = _idempotencyKey();
    try {
      return await dio.post(url, data: data, options: Options(headers: {kIdempotencyKeyHeader: key}));
    } on DioException catch (e) {
      if (TripActionOutbox.isNetworkFailure(e)) {
        await _outbox.enqueue(idempotencyKey: key, path: url, data: data);
      }
      rethrow;
    }
  }

  /// GET against the earnings service that returns null instead of throwing on an HTTP/network error.
  Future<Response<dynamic>?> _optionalGet(String path) async {
    try {
      return await _earningsDio.get<dynamic>(path);
    } on DioException {
      return null;
    }
  }

  /// DriverEarningsService returns bare JSON; tolerate the older `{object: ...}` envelope too.
  dynamic _body(Response<dynamic> response) {
    final data = response.data;
    return data is Map && data.containsKey('object') ? data['object'] : data;
  }

  Map<String, dynamic> _bodyMap(Response<dynamic> response) {
    final body = _body(response);
    return body is Map ? Map<String, dynamic>.from(body) : <String, dynamic>{};
  }

  List<dynamic> _bodyList(Response<dynamic> response) {
    final body = _body(response);
    return body is List ? body : const [];
  }

  Map<String, dynamic> _unwrap(Response<dynamic> response) {
    final data = Map<String, dynamic>.from(response.data as Map);
    return Map<String, dynamic>.from(data['object'] as Map);
  }

  /// The driver's current Dispatch status (OFFLINE, AVAILABLE, OFFERED, BUSY, ON_TRIP, SUSPENDED), or null if unknown.
  Future<String?> fetchDriverStatus(String driverId) async {
    if (kMockAuth) return DriverStatuses.available;
    final response = await _dispatchDio.get<dynamic>(DispatchServiceEndpoints.driver(driverId));
    return _unwrap(response)['status']?.toString();
  }

  Future<DriverDashboardData> fetchDashboard(String driverId) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 500));
      return const DriverDashboardData(
        isOnline: false,
        onlineHours: 3.5,
        todayTrips: 4,
        earnings: EarningsSummary(daily: Money(code: MoneyConstants.defaultCode, value: 480), weekly: Money(code: MoneyConstants.defaultCode, value: 2800), monthly: Money(code: MoneyConstants.defaultCode, value: 11200)),
        performance: DriverPerformanceData(
          averageRating: 4.7,
          feedbackCount: 18,
          missedRides: 1,
          declinedRides: 2,
          acceptanceRate: 92,
        ),
      );
    }
    // The driver's own status is essential, the earnings figures are not: if the earnings service is
    // down or the driver is not yet allowed to read it, the dashboard still loads (with zeros).
    final results = await Future.wait<Response<dynamic>?>([
      _dispatchDio.get<dynamic>(DispatchServiceEndpoints.driver(driverId)),
      _optionalGet(DriverEarningsServiceEndpoints.earnings(driverId)),
      _optionalGet(DriverEarningsServiceEndpoints.tripsToday(driverId)),
      _optionalGet(DriverEarningsServiceEndpoints.performance(driverId)),
    ]);

    final status = _unwrap(results[0]!);
    final earnings = results[1] == null ? <String, dynamic>{} : _bodyMap(results[1]!);
    final trips = results[2] == null ? const <dynamic>[] : _bodyList(results[2]!);
    final performance = results[3] == null ? <String, dynamic>{} : _bodyMap(results[3]!);

    return DriverDashboardData(
      isOnline: _isDispatchOnline(status['status']?.toString()),
      onlineHours: _onlineHoursOf(status),
      todayTrips: trips.length,
      earnings: EarningsSummary.fromJson(earnings),
      performance: DriverPerformanceData.fromJson(performance),
    );
  }

  Future<DriverDashboardData> toggleStatus(String driverId) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 400));
      return const DriverDashboardData(isOnline: true, onlineHours: 3.5);
    }
    final profileResponse = await _dispatchDio.get(DispatchServiceEndpoints.driver(driverId));
    final current = _unwrap(profileResponse);
    final isCurrentlyOnline = current['status']?.toString() == DriverStatuses.available;
    return setOnlineStatus(driverId: driverId, isOnline: !isCurrentlyOnline);
  }

  /// Hours the driver has been online since midnight, as tracked by Dispatch (0 when it is unknown).
  Future<double> fetchOnlineHoursToday(String driverId) async {
    if (kMockAuth) return 3.5;
    final response = await _dispatchDio.get<dynamic>(DispatchServiceEndpoints.driver(driverId));
    return _onlineHoursOf(_unwrap(response));
  }

  double _onlineHoursOf(Map<String, dynamic> driver) => (driver['onlineHoursToday'] as num?)?.toDouble() ?? 0;

  /// Sets the driver online or offline in Rider_DispatchService; the answer carries today's online hours.
  Future<DriverDashboardData> setOnlineStatus({
    required String driverId,
    required bool isOnline,
  }) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 400));
      return DriverDashboardData(isOnline: isOnline, onlineHours: 3.5);
    }
    final response = await _dispatchDio.post(DispatchServiceEndpoints.driverStatus(driverId), data: {
      'status': isOnline ? DriverStatuses.available : DriverStatuses.offline,
    });
    final obj = _unwrap(response);
    return DriverDashboardData(
      isOnline: obj['status']?.toString() == DriverStatuses.available,
      onlineHours: _onlineHoursOf(obj),
    );
  }

  Future<void> updateLocation({
    required String driverId,
    String? rideId,
    required double latitude,
    required double longitude,
    double? speedMetersPerSecond,
    double? heading,
    double? accuracyMeters,
  }) async {
    if (kMockAuth) return;
    String? activeRideId = rideId;
    if (activeRideId == null) {
      try {
        final activeResponse = await _rideDio.get(
          '${AppConfig.rideServiceBaseUrl}/v1/ride/rides/driver-active',
        );
        final active = activeResponse.data;
        activeRideId = active is Map && active['object'] is Map
            ? active['object']['id']?.toString()
            : null;
      } catch (_) {
        // LocationService availability must continue even if RideService is unavailable.
      }
    }
    await Future.wait([
      if (activeRideId != null) _rideDio.post('${AppConfig.rideServiceBaseUrl}/v1/ride/rides/$activeRideId/location', data: {
        'lat': latitude, 'lng': longitude,
        'headingDegrees': heading,
        if (speedMetersPerSecond != null) 'speedKmh': speedMetersPerSecond * 3.6,
      }),
      _locationDio.post(LocationServiceEndpoints.driverPing(driverId), data: {
      'latitude': latitude,
      'longitude': longitude,
      // Rider_LocationService's LocationPingRequest takes km/h, not m/s.
      if (speedMetersPerSecond != null) 'speedKmh': speedMetersPerSecond * 3.6,
      'heading': heading,
      'accuracyMeters': accuracyMeters,
    }),
    ]);
  }

  /// Rider_DispatchService's own accept-offer endpoint (which internally
  /// calls Rider_RideService's assign-driver step) — not RideService
  /// directly. Neither caller of this method reads the returned map today
  /// (verified: both build their own RideRequest from the ride object they
  /// already had), so an empty map is fine.
  Future<Map<String, dynamic>> acceptRide(RideRequest ride, String driverId) async {
    await _dispatchDio.post(DispatchServiceEndpoints.offerAccept(ride.rideId), data: {
      'driverId': driverId,
    });
    ActiveRideRelay.notifyStarted(ride.rideId);
    return const {};
  }

  /// Signals the driver has started heading to the pickup point. Fire-and-forget:
  /// this is a progress signal for the customer's UI, not a blocking step in the
  /// driver's own flow, so a failure here should never stop the driver from
  /// proceeding — same reasoning as [recordRideRequestEvent]. [fix] is the
  /// device position (section 7.1 of RIDE_COMPLETION_SHARING_SUPPORT_CASH.md).
  Future<void> markEnRoute({required String rideId, required String driverId, LocationFix? fix}) async {
    await _postIdempotent(_rideDio,
        '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.driverArriving(rideId)}', _fixBody(fix));
  }

  /// Signals the driver has reached the pickup point, with the device position
  /// (or an override reason when there is none). The server checks the
  /// distance to the pickup and answers 422 RIDE_NOT_AT_PICKUP /
  /// RIDE_LOCATION_REQUIRED / RIDE_LOCATION_OVERRIDE_NOT_ALLOWED when its
  /// per-city check refuses it: callers must surface those, not swallow them.
  Future<void> markArrived({required String rideId, required String driverId, LocationFix? fix}) async {
    await _postIdempotent(_rideDio,
        '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.driverArrived(rideId)}', _fixBody(fix));
  }

  /// The ride as the ride service has it now (GET /rides/{id}; bare
  /// `RideResponse`, the `{object: ...}` envelope is accepted too). Errors propagate.
  Future<RideSnapshot?> fetchRide(String rideId) async {
    final response = await _rideDio.get<dynamic>(RideServiceEndpoints.ride(rideId));
    return RideSnapshot.fromResponse(response.data);
  }

  /// Asks the customer to accept ending the trip here (POST /rides/{id}/early-drop).
  /// Answers the ride with status EARLY_DROP_REQUESTED and `earlyDropExpiresAt`.
  Future<RideSnapshot?> requestEarlyDrop({required String rideId, LocationFix? fix, String? reason}) async {
    final response = await _postIdempotent(_rideDio,
        '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.earlyDrop(rideId)}', {
      ..._fixBody(fix),
      if (reason != null && reason.isNotEmpty) 'reason': reason,
    });
    return RideSnapshot.fromResponse(response.data);
  }

  static Map<String, dynamic> _fixBody(LocationFix? fix) => fix?.toJson() ?? <String, dynamic>{};

  Future<BookingList> fetchDriverBookings(String driverId) async {
    final response = await _rideDio.get(
      RideServiceEndpoints.history(),
      queryParameters: {'driverId': driverId, 'page': 0, 'size': 100},
    );
    // RideService wraps the page as {status, object: {content: [...], ...}}.
    final data = response.data;
    final page = data is Map ? data['object'] : null;
    final rides = page is Map ? page['content'] : null;
    return BookingList.fromRides(rides is List ? rides : const []);
  }

  Future<DriverPerformanceData> fetchDriverPerformance(String driverId) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 300));
      return const DriverPerformanceData(
        averageRating: 4.7,
        feedbackCount: 18,
        completedTrips: 42,
        cancelledTrips: 3,
        missedRides: 1,
        declinedRides: 2,
        acceptanceRate: 92,
        recentFeedback: [
          DriverFeedbackItem(id: '1', rideId: 'RCB-1024', rating: 5, content: 'Polite driver and clean cab.'),
          DriverFeedbackItem(id: '2', rideId: 'RCB-1019', rating: 4, content: 'Reached pickup on time.'),
        ],
      );
    }
    final response = await _earningsDio.get(DriverEarningsServiceEndpoints.performance(driverId));
    return DriverPerformanceData.fromJson(_bodyMap(response));
  }

  /// A declined or timed-out offer is handed back to Rider_DispatchService
  /// (POST /dispatch/offers/{rideId}/decline) so it re-dispatches the ride at
  /// once instead of waiting for the offer to expire. Fire-and-forget: callers
  /// never wait on it and a failure is only logged (the offer still expires
  /// server-side). Other event types are not sent anywhere.
  Future<void> recordRideRequestEvent({
    required String driverId,
    required String rideId,
    required String eventType,
    String? reason,
  }) async {
    if (!RideRequestEvents.declinesOffer(eventType)) return;
    try {
      await _dispatchDio.post(DispatchServiceEndpoints.offerDecline(rideId), data: {
        'driverId': driverId,
        if (reason != null && reason.isNotEmpty) 'reason': reason,
      });
    } catch (error) {
      debugPrint('[Dispatch] decline of offer $rideId failed: $error');
    }
  }

  /// Reconciliation for socket reconnect: recovers a ride offer the driver's
  /// STOMP socket (and FCM fallback) may have missed while it was disconnected.
  /// Returns null if there's no currently-active, unexpired offer for this driver.
  Future<RideRequest?> fetchPendingOffer(String driverId) async {
    final response = await _dispatchDio.get('/v1/dispatch/offers/pending');
    final data = Map<String, dynamic>.from(response.data as Map);
    final object = data['object'];
    if (object == null) return null;
    return RideRequest.fromJson(Map<String, dynamic>.from(object as Map));
  }

  /// Rider_RideService now generates a real otp at driver-assignment time and
  /// verifies it here before starting the trip (previously a real gap: the
  /// otp/otpVerified columns existed but nothing ever populated or checked
  /// them). `otp` is a query param on RideController.start, not a body field
  /// — a mismatch surfaces as a 400 with a clear errorMsg, same shape any
  /// other rejection from this service already has.
  /// Answers the started ride (it carries `waitingMinutes` / `waitingCharge`, F2) when the server sent one.
  Future<RideSnapshot?> verifyTripOtp({
    required String rideId,
    required String otp,
    LocationFix? fix,
  }) async {
    final response = await _postIdempotent(_rideDio,
        '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.start(rideId)}?otp=${Uri.encodeQueryComponent(otp)}',
        _fixBody(fix));
    return RideSnapshot.fromResponse(response.data);
  }

  /// Completes the trip with the device position (section 7.2). No fare is
  /// sent: the server charges the ride's estimate for drivers. Far from the
  /// drop the server answers 409 EARLY_DROP_CONFIRMATION_REQUIRED.
  Future<void> endRide({
    required String rideId,
    required String driverId,
    LocationFix? fix,
  }) async {
    await _postIdempotent(_rideDio,
        '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.complete(rideId)}', _fixBody(fix));
    ActiveRideRelay.notifyEnded(rideId);
  }

  Future<void> cancelAcceptedRide({
    required String rideId,
    required String driverId,
  }) async {
    // Its RIDE_CANCELLED echo must not be announced as a customer cancellation.
    SelfCancelledRides.mark(rideId);
    await _postIdempotent(_rideDio,
        '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.cancel(rideId)}', {
      'cancelledBy': ActorRoles.driver,
    });
    ActiveRideRelay.notifyEnded(rideId);
  }

  Future<EarningsSummary> fetchEarnings(String driverId) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 300));
      return const EarningsSummary(daily: Money(code: MoneyConstants.defaultCode, value: 480), weekly: Money(code: MoneyConstants.defaultCode, value: 2800), monthly: Money(code: MoneyConstants.defaultCode, value: 11200));
    }
    final response = await _earningsDio.get(DriverEarningsServiceEndpoints.earnings(driverId));
    return EarningsSummary.fromJson(_bodyMap(response));
  }

  Future<List<DriverPaymentRecord>> fetchDriverPayments(String driverId) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 400));
      return const [];
    }
    final response = await _earningsDio.get(DriverEarningsServiceEndpoints.payments(driverId));
    final list = _bodyList(response);
    return list
        .whereType<Map>()
        .map((item) => DriverPaymentRecord.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }

  /// The earnings service keeps no driver profile, so the bank details travel
  /// with every payout request (they are stored on-device, see BankDetailsStore).
  Future<DriverPayoutRecord> requestPayout({
    required String driverId,
    required Money requestedAmount,
    required String accountHolderName,
    required String accountNumber,
    required String ifscCode,
    required String bankName,
  }) async {
    final response = await _earningsDio.post(DriverEarningsServiceEndpoints.payoutRequests(driverId), data: {
      'requestedAmount': requestedAmount.toJson(),
      'accountHolderName': accountHolderName,
      'accountNumber': accountNumber,
      'ifscCode': ifscCode,
      'bankName': bankName,
    });
    return DriverPayoutRecord.fromJson(_bodyMap(response));
  }

  Future<List<DriverPayoutRecord>> fetchPayoutHistory(String driverId) async {
    if (kMockAuth) return const [];
    final response = await _earningsDio.get(DriverEarningsServiceEndpoints.payoutRequests(driverId));
    final list = _bodyList(response);
    return list
        .whereType<Map>()
        .map((item) => DriverPayoutRecord.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }

  Future<Map<String, dynamic>> fetchDriverProfile(String driverId) async {
    if (kMockAuth) {
      return {'id': driverId, 'name': 'Demo Driver', 'mobile': '9999999999', 'email': 'demo@example.com'};
    }
    final response = await _dispatchDio.get(DispatchServiceEndpoints.driver(driverId));
    return _unwrap(response);
  }


  Future<void> triggerSos({
    required String rideId,
    required String driverId,
    double? lat,
    double? lng,
  }) async {
    await _rideDio.post(RideServiceEndpoints.sos(rideId), data: {
      'rideId': rideId,
      'userId': driverId,
      'userType': ActorRoles.driver,
      if (lat != null) 'lat': lat,
      if (lng != null) 'lng': lng,
    });
  }

  /// Records that the driver received the fare of a cash or UPI ride directly
  /// (POST /rides/{id}/confirm-collection). The driver is identified by the bearer token. The endpoint is idempotent,
  /// so calling it again after a failure is safe. [collectedVia] says how the fare came: `CASH` (default) or `UPI`
  /// (the rider paid the driver's own UPI id from the QR code or the customer app's link); the ride service records it.
  ///
  /// Falls back to the older POST /rides/{id}/confirm-cash (same effect) when the newer path is refused with 403 (its
  /// privilege is not granted to the driver role yet) or 404 (an older ride service).
  Future<void> confirmCashPayment(String rideId, {String collectedVia = CashCollectedVia.cash}) async {
    try {
      await _postIdempotent(_rideDio, '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.confirmCollection(rideId)}',
          {CashCollectedVia.channelField: collectedVia});
    } on DioException catch (e) {
      if (!CashCollectedVia.fallbackStatuses.contains(e.response?.statusCode)) rethrow;
      await _postIdempotent(_rideDio, '${AppConfig.rideServiceBaseUrl}${RideServiceEndpoints.confirmCash(rideId)}',
          {CashCollectedVia.legacyField: collectedVia});
    }
  }

  /// Dispatch driver statuses: OFFLINE, AVAILABLE, OFFERED, BUSY, ON_TRIP, SUSPENDED. Anything
  /// the driver is actively taking or doing rides in counts as online.
  bool _isDispatchOnline(String? status) =>
      status == DriverStatuses.available ||
      status == 'OFFERED' ||
      status == 'BUSY' ||
      status == 'ON_TRIP';
}
