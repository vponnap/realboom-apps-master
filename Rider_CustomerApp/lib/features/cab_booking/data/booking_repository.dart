import 'dart:math';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:latlong2/latlong.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/money/money.dart';
import '../../../core/money/money_constants.dart';
import '../../../core/network/dio_client.dart';
import '../cab_booking_constants.dart';
import '../domain/booking_details.dart';
import '../domain/cancellation_reason.dart';
import '../domain/invoice_models.dart';
import '../domain/json_readers.dart';
import '../domain/map_models.dart';
import '../domain/promo_models.dart';
import '../domain/share_link.dart';
import '../domain/vehicle_type_info.dart';
import '../vehicle_type_constants.dart';
import 'vehicle_type_repository.dart';

final bookingRepositoryProvider = Provider<BookingRepository>((ref) {
  return BookingRepository(
    locationDio: ref.watch(locationServiceDioProvider),
    pricingDio: ref.watch(pricingServiceDioProvider),
    rideDio: ref.watch(rideServiceDioProvider),
    customerServiceDio: ref.watch(customerServiceDioProvider),
    vehicleTypes: ref.watch(vehicleTypeRepositoryProvider),
  );
});

/// Fares of one trip: per vehicle-type code the total and its breakdown (types without a fare are absent), and the
/// types to list for it, in display order (the catalogue minus the types Pricing has no fare for).
typedef FareQuote = ({
  Map<String, double> fares,
  Map<String, FareBreakdown> breakdowns,
  List<VehicleTypeInfo> offered,
});

class BookingRepository {
  BookingRepository({
    required Dio locationDio,
    required Dio pricingDio,
    required Dio rideDio,
    required Dio customerServiceDio,
    VehicleTypeRepository? vehicleTypes,
  })  : _locationDio = locationDio,
        _pricingDio = pricingDio,
        _rideDio = rideDio,
        _customerServiceDio = customerServiceDio,
        _vehicleTypes = vehicleTypes;

  /// The organization's vehicle types; null uses the built-in list.
  final VehicleTypeRepository? _vehicleTypes;

  /// submitFeedback/fetchInvoice/saved-places/search-history were migrated to
  /// Rider_CustomerService. Cash is confirmed by the driver
  /// (POST /rides/{id}/confirm-cash in the driver app), not by the customer.
  final Dio _locationDio;
  final Dio _pricingDio;
  final Dio _rideDio;
  final Dio _customerServiceDio;

  /// Lets the backend's @Idempotent aspect dedupe a request that's actually
  /// retried at the transport layer. Not cryptographically unique; avoids a
  /// new `uuid` package dependency for something this low-stakes.
  static Options _idempotentOptions() => Options(headers: {
        kIdempotencyKeyHeader:
            '${DateTime.now().microsecondsSinceEpoch}-${Random().nextInt(4294967296)}',
      });

  Map<String, dynamic> _unwrap(Response<dynamic> response) {
    final data = Map<String, dynamic>.from(response.data as Map);
    return Map<String, dynamic>.from(data['object'] as Map);
  }

  Future<List<PlaceSuggestion>> searchPlaces(String query, {LatLng? near}) async {
    final response = await _locationDio.get(LocationServiceEndpoints.geocode(), queryParameters: {
      'query': query,
      if (near != null) 'lat': near.latitude,
      if (near != null) 'lng': near.longitude,
    });
    final data = Map<String, dynamic>.from(response.data as Map);
    final items = data['object'] as List? ?? const [];
    return items
        .whereType<Map>()
        .map((item) => PlaceSuggestion.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }

  Future<RoutePlan> route(LatLng pickup, LatLng drop) async {
    final response = await _locationDio.post(LocationServiceEndpoints.route(), data: {
      'pickupLat': pickup.latitude,
      'pickupLng': pickup.longitude,
      'dropLat': drop.latitude,
      'dropLng': drop.longitude,
    });
    return RoutePlan.fromJson(_unwrap(response));
  }

  Future<PlaceSuggestion> reverseGeocode(LatLng point) async {
    final response = await _locationDio.post(LocationServiceEndpoints.reverseGeocode(), data: {
      'latitude': point.latitude,
      'longitude': point.longitude,
    });
    return PlaceSuggestion.fromJson(_unwrap(response));
  }

  /// Rider_LocationService's nearby-drivers search returns only
  /// driverId/lat/lng/distanceKm (it deliberately doesn't own vehicle
  /// availability/type/model — see its README) — driverName/vehicleType/
  /// vehicleNumber/vehicleModel come back null here, same graceful
  /// degradation NearbyVehicle's own nullable fields were already built for.
  Future<List<NearbyVehicle>> fetchNearbyVehicles(
    LatLng pickup, {
    String? vehicleType,
  }) async {
    final response = await _locationDio.get(LocationServiceEndpoints.nearbyDrivers(), queryParameters: {
      'lat': pickup.latitude,
      'lng': pickup.longitude,
      if (vehicleType != null) 'vehicleType': vehicleType,
    });
    final data = Map<String, dynamic>.from(response.data as Map);
    final items = data['object'] as List? ?? const [];
    return items.whereType<Map>().map((item) {
      final map = Map<String, dynamic>.from(item);
      return NearbyVehicle.fromJson({
        'driverId': map['driverId'],
        'latitude': map['latitude'],
        'longitude': map['longitude'],
        'distanceKm': map['distanceKm'],
      });
    }).toList();
  }

  /// Rider_PricingService.POST /pricing/estimate is one call per vehicle
  /// type (distanceKm/durationMinutes required) — unlike the monolith's
  /// single all-types call. The types are the organization's catalogue from
  /// Rider_ConfigService ([VehicleTypeRepository]; the built-in list only when
  /// it was never loaded). [route] must already be resolved (fetched via
  /// [route] above) since Pricing has no routing capability of its own.
  /// A vehicle type whose estimate call fails is left without a fare rather
  /// than failing the whole fare list; one Pricing refuses outright (no fare
  /// configured for it, a 4xx) is also dropped from [FareQuote.offered], so
  /// the screen hides it instead of showing an error.
  /// [pickup] and [drop] let Pricing find the city and zones (service area,
  /// zone fees, outside-area fee); without them those fields come back null.
  Future<FareQuote> calculateFares(
    RoutePlan route, {
    String? promoCode,
    String? userId,
    LatLng? pickup,
    LatLng? drop,
  }) async {
    final catalogue = _vehicleTypes == null ? VehicleTypeCatalogConfig.fallback : await _vehicleTypes.load();
    // All vehicle types are requested at once (they are independent), so the
    // wait is the slowest call rather than the sum of all of them. Each call
    // catches its own failure, so Future.wait never fails as a whole.
    final estimates = await Future.wait([
      for (final type in catalogue)
        _estimateFor(type.code, route,
            promoCode: promoCode, userId: userId, pickup: pickup, drop: drop),
    ]);

    // Filled in catalogue order, so the option order is the one Config gives.
    final fares = <String, double>{};
    final breakdowns = <String, FareBreakdown>{};
    final offered = <VehicleTypeInfo>[];
    for (var i = 0; i < catalogue.length; i++) {
      final estimate = estimates[i];
      if (estimate.unpriced) continue;
      offered.add(catalogue[i]);
      final breakdown = estimate.breakdown;
      if (breakdown == null) continue;
      fares[catalogue[i].code] = breakdown.total.doubleValue;
      breakdowns[catalogue[i].code] = breakdown;
    }

    return (fares: fares, breakdowns: breakdowns, offered: offered);
  }

  /// One vehicle type's estimate: the breakdown, or none when it is unavailable
  /// (that type then has no fare rather than failing every other type's price);
  /// [unpriced] when Pricing refused the type itself (no fare configured).
  Future<({FareBreakdown? breakdown, bool unpriced})> _estimateFor(
    String vehicleType,
    RoutePlan route, {
    String? promoCode,
    String? userId,
    LatLng? pickup,
    LatLng? drop,
  }) async {
    try {
      final response = await _pricingDio.post(PricingServiceEndpoints.estimate(), data: {
        'distanceKm': route.distanceKm,
        'durationMinutes': route.durationMinutes,
        'vehicleType': vehicleType,
        if (promoCode != null && promoCode.isNotEmpty) 'promoCode': promoCode,
        if (userId != null && userId.isNotEmpty) 'userId': userId,
        if (pickup != null) 'pickupLat': pickup.latitude,
        if (pickup != null) 'pickupLng': pickup.longitude,
        if (drop != null) 'dropLat': drop.latitude,
        if (drop != null) 'dropLng': drop.longitude,
      });
      return (
        breakdown: FareBreakdown.fromEstimateJson(
          _unwrap(response),
          fallbackDistanceKm: route.distanceKm,
        ),
        unpriced: false,
      );
    } on DioException catch (error) {
      final status = error.response?.statusCode;
      return (breakdown: null, unpriced: VehicleTypeCatalogConfig.unpricedStatuses.contains(status));
    } catch (_) {
      return (breakdown: null, unpriced: false);
    }
  }

  /// POST /rides (immediate) or POST /rides/scheduled (when [scheduledAt] is
  /// set) on Rider_RideService — that service resolves route + fare estimate
  /// itself server-side now (calls Location then Pricing internally), so
  /// unlike the monolith this call no longer sends distanceKm/totalAmount at
  /// all. Two real, accepted narrower spots versus the old flow: (1) no
  /// quoteToken support, so the fare actually charged is whatever RideService
  /// computes fresh at creation time, not necessarily the exact price shown
  /// on the confirm screen; (2) tipAmount has no field anywhere in
  /// RideService's schema, so it isn't persisted through this call at all.
  /// Scheduled rides additionally drop promoCode/ridePreferences (not on
  /// ScheduleRideRequest). `notifiedCount` is always 0 — driver-matching
  /// count isn't returned synchronously by this endpoint.
  Future<({String rideId, int notifiedCount})> requestRide({
    required String userId,
    required String vehicleType,
    required String pickupLabel,
    required String dropLabel,
    required LatLng pickup,
    required LatLng drop,
    required double distanceKm,
    required double totalAmount,
    required double tipAmount,
    String paymentMethod = PaymentMethods.cash,
    String? promoCode,
    double discountAmount = 0,
    DateTime? scheduledAt,
    String? notes,
    List<String> ridePreferences = const [],
    String? quoteToken,
  }) async {
    final path = scheduledAt != null
        ? RideServiceEndpoints.scheduledRides()
        : RideServiceEndpoints.rides();
    final data = <String, dynamic>{
      'customerId': userId,
      'pickupLat': pickup.latitude,
      'pickupLng': pickup.longitude,
      'pickupAddress': pickupLabel,
      'dropLat': drop.latitude,
      'dropLng': drop.longitude,
      'dropAddress': dropLabel,
      'vehicleType': vehicleType,
      'paymentMethod': paymentMethod,
      if (notes != null && notes.trim().isNotEmpty) 'notes': notes.trim(),
    };
    if (scheduledAt != null) {
      data['scheduledAt'] = scheduledAt.toIso8601String();
    } else {
      if (promoCode != null) data['promoCode'] = promoCode;
      if (ridePreferences.isNotEmpty) data['ridePreferences'] = ridePreferences;
    }

    final response = await _rideDio.post(path, data: data, options: _idempotentOptions());
    final object = _unwrap(response);
    return (
      rideId: object['id'].toString(),
      notifiedCount: 0,
    );
  }

  /// Rider_RideService's GET /rides/history returns every ride (no separate
  /// active-vs-history split like the monolith's single bundled response),
  /// paginated — requested with a large page size to approximate "all of
  /// them" since there's no dedicated "everything" endpoint. Split into
  /// active/history client-side using BookingDetails.isActive.
  Future<BookingList> fetchUserBookings(String userId) async {
    final response = await _rideDio.get(RideServiceEndpoints.history(), queryParameters: {
      'customerId': userId,
      'page': 0,
      'size': 100,
    });
    final object = _unwrap(response);
    final content = object['content'] as List? ?? const [];
    final all = content
        .whereType<Map>()
        .map((item) => BookingDetails.fromJson(Map<String, dynamic>.from(item)))
        .toList();
    return BookingList(
      activeBookings: all.where((b) => b.isActive).toList(),
      tripHistory: all.where((b) => !b.isActive).toList(),
    );
  }

  Future<BookingDetails> fetchRideStatus(String rideId) async {
    // GET /rides/{rideId} returns RideResponse directly — no {status,object}
    // envelope, unlike every other RideService endpoint (see RideController).
    final response = await _rideDio.get(RideServiceEndpoints.ride(rideId));
    return BookingDetails.fromJson(Map<String, dynamic>.from(response.data as Map));
  }

  /// GET /rides/active: the id of the signed-in customer's ride in flight, or
  /// null when there is none. The ride service takes the customer from the
  /// token (docs/RIDE_FLOW_FIXES_2026-11.md section 4); [customerId] is still
  /// sent for older deployments that require the parameter.
  Future<String?> fetchActiveRideId({String? customerId}) async {
    final response = await _rideDio.get(
      RideServiceEndpoints.activeRide(),
      queryParameters: {if (customerId != null && customerId.isNotEmpty) 'customerId': customerId},
    );
    final body = _objectOrBody(response.data);
    if (body == null || body['hasActiveRide'] == false) return null;
    final rideId = body['rideId']?.toString();
    return rideId == null || rideId.isEmpty ? null : rideId;
  }

  /// Body of a ride-service answer: the `object` of its `{status, object}`
  /// envelope, or the body itself when the endpoint answers bare (like
  /// GET /rides/{id}); null when there is no JSON object.
  static Map<String, dynamic>? _objectOrBody(Object? data) {
    if (data is! Map) return null;
    final inner = data['object'];
    return Map<String, dynamic>.from(inner is Map ? inner : data);
  }

  /// POST /rides/{id}/early-drop/accept (7.3): the customer agrees to end the
  /// trip here; the ride completes with the original estimate. Returns the
  /// updated ride when the answer carries one. A second answer after the
  /// decision fails with 409 RIDE_INVALID_STATE (left to the caller).
  Future<BookingDetails?> acceptEarlyDrop(String rideId) =>
      _answerEarlyDrop(RideServiceEndpoints.earlyDropAccept(rideId));

  /// POST /rides/{id}/early-drop/decline (7.3): the trip goes on (back to RIDE_STARTED).
  Future<BookingDetails?> declineEarlyDrop(String rideId) =>
      _answerEarlyDrop(RideServiceEndpoints.earlyDropDecline(rideId));

  Future<BookingDetails?> _answerEarlyDrop(String path) async {
    final response = await _rideDio.post(path, options: _idempotentOptions());
    final body = _objectOrBody(response.data);
    return body == null || body['status'] == null ? null : BookingDetails.fromJson(body);
  }

  /// POST /rides/{id}/share-links (7.4): the active live trip link, created
  /// when there is none. 409 RIDE_INVALID_STATE outside DRIVER_ASSIGNED..
  /// RIDE_STARTED / EARLY_DROP_REQUESTED; 503 RIDE_SHARE_NOT_CONFIGURED when the
  /// tracking page is not set up (both left to the caller).
  Future<TripShareLink> createShareLink(String rideId) async {
    final response = await _rideDio.post(RideServiceEndpoints.shareLinks(rideId));
    return TripShareLink.fromJson(rideId, _objectOrBody(response.data) ?? const {});
  }

  /// DELETE /rides/{id}/share-links (7.4): stops sharing; idempotent (204).
  Future<void> revokeShareLink(String rideId) async {
    await _rideDio.delete(RideServiceEndpoints.shareLinks(rideId));
  }

  /// POST /rides/{id}/cancel (9.8). The reason goes as `cancellationReason` (Ride accepts it as an alias of `reason`;
  /// sending both names in one body is refused by Jackson, so only the contract name is sent). The answer is the
  /// cancelled ride, whose `cancellationFee` is charged when the customer cancelled while the driver was arriving.
  Future<CancelRideOutcome> cancelRide({
    required String rideId,
    required String userId,
    String? reason,
  }) async {
    final trimmed = reason?.trim();
    final response = await _rideDio.post(RideServiceEndpoints.cancel(rideId), data: {
      'cancelledBy': ActorRoles.customer,
      if (trimmed != null && trimmed.isNotEmpty) ...{
        CancelRideConfig.reasonField: trimmed,
      },
    }, options: _idempotentOptions());
    final ride = _objectOrBody(response.data);
    return CancelRideOutcome(fee: ride == null ? null : readAmount(ride['cancellationFee']));
  }

  /// Ride ids the customer has already rated (Rider_CustomerService GET /customers/{id}/ratings), so a ride rated on
  /// another device or before a reinstall is not offered again.
  Future<Set<String>> fetchRatedRideIds(String userId) async {
    final response = await _customerServiceDio.get(CustomerServiceEndpoints.customerRatings(userId));
    final data = response.data;
    final list = data is List ? data : (data is Map && data['object'] is List ? data['object'] as List : const []);
    return list
        .whereType<Map>()
        .map((e) => e['rideId']?.toString() ?? '')
        .where((id) => id.isNotEmpty)
        .toSet();
  }

  /// Rider_CustomerService's POST /rides/{rideId}/rating replaces the
  /// monolith's /users/feedback — same user_feedbacks table underneath, but
  /// a generic rater/ratee shape (raterRole must be CUSTOMER here) instead
  /// of userId/driverId. Requires a known driverId, unlike the old monolith
  /// call which accepted feedback without one; every real call site already
  /// has driverId from the completed ride's driver assignment.
  Future<void> submitFeedback({
    required String userId,
    required String rideId,
    String? driverId,
    required int rating,
    String? content,
  }) async {
    if (driverId == null || driverId.isEmpty) return;
    await _customerServiceDio.post(CustomerServiceEndpoints.rating(rideId), data: {
      'raterId': userId,
      'raterRole': 'CUSTOMER',
      'rateeId': driverId,
      'rating': rating,
      if (content != null && content.trim().isNotEmpty) 'comment': content,
    });
  }

  /// Rider_CustomerService's GET /customers/{userId}/rides/{rideId}/invoice
  /// replaces the monolith's GET /invoice/{rideId} — same field shape
  /// (RideInvoice.fromJson unchanged), no {status,object} envelope, and it
  /// now needs the caller's own userId for the ownership check RideService
  /// enforces server-side (the monolith took just rideId).
  Future<RideInvoice> fetchInvoice({required String userId, required String rideId}) async {
    final response = await _customerServiceDio.get(CustomerServiceEndpoints.rideInvoice(userId, rideId));
    return RideInvoice.fromJson(Map<String, dynamic>.from(response.data as Map));
  }

  Future<void> triggerSos({
    required String rideId,
    required String userId,
    double? lat,
    double? lng,
  }) async {
    await _rideDio.post(RideServiceEndpoints.sos(rideId), data: {
      'rideId': rideId,
      'userId': userId,
      'userType': ActorRoles.customer,
      if (lat != null) 'lat': lat,
      if (lng != null) 'lng': lng,
    });
  }

  /// Moved to Rider_CustomerService — this is the same emergency-contact data
  /// trusted_contacts_screen.dart already reads/writes there; this read-at-
  /// ride-time path was the one call site still left on the monolith.
  Future<({String? name, String? phone})> fetchEmergencyContact(
      String userId) async {
    try {
      final response = await _customerServiceDio.get(CustomerServiceEndpoints.customer(userId));
      final object = Map<String, dynamic>.from(response.data as Map);
      return (
        name: object['emergencyContactName']?.toString(),
        phone: object['emergencyContactPhone']?.toString(),
      );
    } on DioException catch (e) {
      // No profile row yet (see AuthRepository.getUserProfile, which creates it) means no
      // emergency contact is on file -- not an error worth failing the ride flow over.
      if (e.response?.statusCode == 404) return (name: null, phone: null);
      rethrow;
    }
  }

  /// Rider_CustomerService's GET /customers/{id}/saved-places returns the
  /// list directly, no {status,object} envelope and no full profile wrapper
  /// (unlike the monolith, which only surfaced this via GET /users/profile).
  Future<List<Map<String, dynamic>>> fetchSavedPlaces(String userId) async {
    final response = await _customerServiceDio.get(CustomerServiceEndpoints.savedPlaces(userId));
    final list = response.data as List? ?? const [];
    return list.whereType<Map>().map((e) => Map<String, dynamic>.from(e)).toList();
  }

  /// Rider_CustomerService replaces the whole saved-places list in one PUT
  /// (label+address required per place, de-duped by label server-side)
  /// rather than the monolith's POST-one-place — fetch current, append,
  /// send the full list back.
  Future<void> savePlace({
    required String userId,
    required String label,
    required String address,
    double? latitude,
    double? longitude,
  }) async {
    final current = await fetchSavedPlaces(userId);
    final updated = [
      ...current,
      {
        'label': label,
        'address': address,
        'latitude': latitude?.toString() ?? '',
        'longitude': longitude?.toString() ?? '',
      },
    ];
    await _customerServiceDio.put(CustomerServiceEndpoints.savedPlaces(userId), data: {
      'places': updated,
    });
  }

  Future<void> deleteSavedPlace({
    required String userId,
    required String label,
  }) async {
    final current = await fetchSavedPlaces(userId);
    final remaining = current
        .where((p) => (p['label']?.toString() ?? '').toLowerCase() != label.toLowerCase())
        .toList();
    await _customerServiceDio.put(CustomerServiceEndpoints.savedPlaces(userId), data: {
      'places': remaining,
    });
  }

  Future<List<String>> fetchSearchHistory(String userId) async {
    final response = await _customerServiceDio.get(CustomerServiceEndpoints.searchHistory(userId));
    final list = response.data as List? ?? const [];
    return list
        .whereType<Map>()
        .map((e) => e['label']?.toString() ?? '')
        .where((s) => s.isNotEmpty)
        .toList();
  }

  Future<void> saveToSearchHistory(String userId, String label) async {
    await _customerServiceDio.post(
      CustomerServiceEndpoints.searchHistory(userId),
      data: {'label': label},
    );
  }

  Future<PromoValidationResult> validatePromo({
    required String code,
    required String userId,
    required String vehicleType,
    required double fareAmount,
    String currency = MoneyConstants.defaultCurrency,
  }) async {
    final response = await _pricingDio.post(PricingServiceEndpoints.validatePromo(), data: {
      'code': code,
      'userId': userId,
      'vehicleType': vehicleType,
      'fareAmount': Money.of(fareAmount, currency).toJson(),
    });
    return PromoValidationResult.fromJson(_unwrap(response));
  }

  /// GET /api/v1/ride/cancellation-reasons (9.8): `{status, object: [{code, label, appliesTo}]}`, narrowed to the
  /// reasons a customer may pick (with "Other" last). When the catalog cannot be read the built-in list is offered, so
  /// a customer can always cancel.
  Future<List<CancellationReason>> getCancellationReasons() async {
    List<CancellationReason> catalog;
    try {
      final response = await _rideDio.get(RideServiceEndpoints.cancellationReasons());
      final data = response.data;
      final list = data is List ? data : (data is Map && data['object'] is List ? data['object'] as List : const []);
      catalog = list.whereType<Map>().map((e) => CancellationReason.fromJson(Map<String, dynamic>.from(e))).toList();
    } catch (_) {
      catalog = const [];
    }
    if (catalog.isEmpty) {
      catalog = kFallbackCancellationReasons.map(CancellationReason.fromJson).toList();
    }
    return customerCancellationReasons(catalog);
  }
}
