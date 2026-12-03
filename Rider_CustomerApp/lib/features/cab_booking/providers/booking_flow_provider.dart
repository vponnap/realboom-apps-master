import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:latlong2/latlong.dart';

import '../../../core/constants/app_constants.dart';
import '../../../core/money/money_constants.dart';
import '../../../core/network/api_error.dart';
import '../cab_booking_constants.dart';
import '../data/booking_repository.dart';
import '../data/device_location.dart';
import '../place_search_constants.dart';
import '../../../core/storage/session_reset.dart';
import '../data/ride_area_error_mapper.dart';
import '../domain/booking_details.dart';
import '../domain/early_drop.dart';
import '../domain/map_models.dart';
import '../domain/json_readers.dart';
import '../domain/promo_models.dart';
import '../domain/ride_waiting.dart';
import '../domain/service_area.dart';
import '../domain/vehicle_type_info.dart';

final bookingFlowProvider =
    StateNotifierProvider<BookingFlowNotifier, BookingFlowState>((ref) {
  final notifier = BookingFlowNotifier(ref.watch(bookingRepositoryProvider));
  // Sign-out forgets the booking draft (contract 9.14).
  SessionResetHooks.register(BookingFlowConfig.sessionResetKey, () async {
    if (notifier.mounted) notifier.resetSession();
  });
  ref.onDispose(() => SessionResetHooks.unregister(BookingFlowConfig.sessionResetKey));
  return notifier;
});

class BookingFlowState {
  const BookingFlowState({
    this.pickup,
    this.drop,
    this.route,
    this.nearbyVehicles = const [],
    this.fares = const {},
    this.fareBreakdowns = const {},
    this.offeredVehicleTypes = const [],
    this.vehicleType,
    this.tipAmount = 0,
    this.paymentMethod = 'Cash',
    this.promoCode,
    this.discountAmount = 0,
    this.promoMessage,
    this.scheduledTime,
    this.notes,
    this.ridePreferences = const [],
    this.rideId,
    this.notifiedDriverCount,
    this.driverAssignment,
    this.driverLocation,
    this.rideStatus,
    this.rideMessage,
    this.finalAmount,
    this.isLoading = false,
    this.error,
    this.bookingRefusal,
    this.areaServiceRequest,
    this.longPickupFee,
    this.paymentStatus,
    this.earlyDrop,
    this.waiting,
    this.waitingCharge,
    this.driverNearbyMeters,
    this.dispute,
    this.searchStartedAt,
  });

  /// Driver-at-pickup waiting facts (free minutes, rate); null before the driver arrives.
  final RideWaiting? waiting;

  /// Waiting charge fixed when the ride started (already inside the fare); null or 0 when none.
  final double? waitingCharge;

  /// Set by the DRIVER_NEARBY frame / push: how far the driver was from the pickup, in metres.
  final int? driverNearbyMeters;

  /// Early-drop dispute under review, or its outcome; null when none.
  final RideDispute? dispute;

  /// When the current driver search started (the booking on this device, or the ride's creation when restored); drives
  /// the elapsed-time line and the app's own give-up. Null when there is no search.
  final DateTime? searchStartedAt;

  /// True while the current ride is still looking for a driver (nobody assigned, not ended).
  bool get isSearching =>
      rideId != null &&
      driverAssignment == null &&
      (rideStatus == null || RideStatuses.searchingForDriver.contains(rideStatus));

  /// True when the search ended because nobody accepted the ride (NO_DRIVER).
  bool get noDriverFound => rideStatus == RideStatuses.noDriver;

  final PlaceSuggestion? pickup;
  final PlaceSuggestion? drop;
  final RoutePlan? route;
  final List<NearbyVehicle> nearbyVehicles;
  final Map<String, double> fares;
  final Map<String, FareBreakdown> fareBreakdowns;

  /// The vehicle types listed for this trip, in display order (Config catalogue minus the types Pricing has no fare
  /// for); empty until fares are loaded, the screen then lists the built-in types.
  final List<VehicleTypeInfo> offeredVehicleTypes;
  final String? vehicleType;
  final double tipAmount;
  /// 'Cash' | 'UPI' | 'Card' | 'Wallet'
  final String paymentMethod;
  final String? promoCode;
  final double discountAmount;
  final String? promoMessage;
  /// null means "ride now"; non-null means scheduled for that time
  final DateTime? scheduledTime;
  /// Optional note from customer to driver
  final String? notes;
  /// Preferences selected by customer e.g. ['AC', 'Quiet ride']
  final List<String> ridePreferences;
  final String? rideId;
  final int? notifiedDriverCount;
  final DriverAssignment? driverAssignment;
  final DriverLocation? driverLocation;
  final String? rideStatus;
  final String? rideMessage;
  final double? finalAmount;
  final bool isLoading;
  final String? error;

  /// Set when the ride service refused the last booking for a service-area
  /// reason (HTTP 422 code); cleared when pickup or drop changes.
  final ServiceAreaIssue? bookingRefusal;

  /// With a `RIDE_AREA_NOT_SERVED` refusal: the place the customer can ask
  /// for service in ("Ask for service here"); cleared with [bookingRefusal].
  final AreaServiceRequest? areaServiceRequest;

  /// Long-pickup fee the ride service added to the current ride's fare
  /// (from RideResponse.longPickupFee); null when none or not known yet.
  final double? longPickupFee;

  /// RideResponse.paymentStatus of the current ride (e.g. PENDING, COMPLETED); null when not known yet.
  final String? paymentStatus;

  /// The driver's pending early-drop request while [rideStatus] is
  /// EARLY_DROP_REQUESTED; null otherwise.
  final EarlyDropRequest? earlyDrop;

  /// The driver asked to end the trip here and waits for the customer's answer.
  bool get awaitingEarlyDropAnswer => rideStatus == RideStatuses.earlyDropRequested;

  /// The current ride's fare has been settled: the ride moved past payment
  /// (PAYMENT_COMPLETED, CLOSED), or its payment status says COMPLETED.
  bool get isRidePaid =>
      RideStatuses.paid.contains(rideStatus) ||
      paymentStatus?.toUpperCase() == RidePaymentStatuses.completed;

  /// Service-area verdict of the current fare estimates (null = fine or
  /// unknown).
  ServiceAreaIssue? get estimateAreaIssue =>
      serviceAreaIssueFromEstimates(fareBreakdowns.values);

  /// What to tell the customer about the service area: a refusal from the
  /// ride service wins over the estimate's own verdict.
  ServiceAreaIssue? get serviceAreaIssue => bookingRefusal ?? estimateAreaIssue;

  /// False while a service-area issue stands; booking stays disabled until
  /// the customer moves the pickup or drop.
  bool get canBook => serviceAreaIssue == null;

  /// Fare estimate of the selected vehicle type, if any.
  FareBreakdown? get selectedBreakdown =>
      vehicleType == null ? null : fareBreakdowns[vehicleType!];

  double? get selectedFare =>
      vehicleType == null ? null : fares[vehicleType!];

  double? get selectedTotal =>
      selectedFare == null ? null : selectedFare! + tipAmount - discountAmount;

  String? get selectedQuoteToken =>
      vehicleType == null ? null : fareBreakdowns[vehicleType!]?.quoteToken;

  BookingFlowState copyWith({
    PlaceSuggestion? pickup,
    PlaceSuggestion? drop,
    RoutePlan? route,
    List<NearbyVehicle>? nearbyVehicles,
    Map<String, double>? fares,
    Map<String, FareBreakdown>? fareBreakdowns,
    List<VehicleTypeInfo>? offeredVehicleTypes,
    String? vehicleType,
    double? tipAmount,
    String? paymentMethod,
    String? promoCode,
    double? discountAmount,
    String? promoMessage,
    DateTime? scheduledTime,
    String? notes,
    List<String>? ridePreferences,
    String? rideId,
    int? notifiedDriverCount,
    DriverAssignment? driverAssignment,
    DriverLocation? driverLocation,
    String? rideStatus,
    String? rideMessage,
    double? finalAmount,
    bool? isLoading,
    String? error,
    ServiceAreaIssue? bookingRefusal,
    AreaServiceRequest? areaServiceRequest,
    double? longPickupFee,
    String? paymentStatus,
    EarlyDropRequest? earlyDrop,
    RideWaiting? waiting,
    double? waitingCharge,
    int? driverNearbyMeters,
    RideDispute? dispute,
    DateTime? searchStartedAt,
    bool clearEarlyDrop = false,
    bool clearError = false,
    bool clearBookingRefusal = false,
    bool clearPromo = false,
    bool clearRide = false,
    bool clearScheduledTime = false,
    bool clearNotes = false,
    bool clearDrop = false,
    bool clearTrip = false,
  }) {
    return BookingFlowState(
      pickup: pickup ?? this.pickup,
      drop: clearDrop ? null : (drop ?? this.drop),
      route: clearTrip ? null : (route ?? this.route),
      nearbyVehicles: clearTrip ? const [] : (nearbyVehicles ?? this.nearbyVehicles),
      fares: clearTrip ? const {} : (fares ?? this.fares),
      fareBreakdowns: clearTrip ? const {} : (fareBreakdowns ?? this.fareBreakdowns),
      offeredVehicleTypes: clearTrip ? const [] : (offeredVehicleTypes ?? this.offeredVehicleTypes),
      vehicleType: vehicleType ?? this.vehicleType,
      tipAmount: tipAmount ?? this.tipAmount,
      paymentMethod: paymentMethod ?? this.paymentMethod,
      promoCode: clearPromo ? null : (promoCode ?? this.promoCode),
      discountAmount: clearPromo ? 0 : (discountAmount ?? this.discountAmount),
      promoMessage: clearPromo ? null : (promoMessage ?? this.promoMessage),
      scheduledTime: clearScheduledTime ? null : (scheduledTime ?? this.scheduledTime),
      notes: clearNotes ? null : (notes ?? this.notes),
      ridePreferences: ridePreferences ?? this.ridePreferences,
      rideId: clearRide ? null : (rideId ?? this.rideId),
      notifiedDriverCount:
          clearRide ? null : (notifiedDriverCount ?? this.notifiedDriverCount),
      driverAssignment:
          clearRide ? null : (driverAssignment ?? this.driverAssignment),
      driverLocation: clearRide ? null : (driverLocation ?? this.driverLocation),
      rideStatus: clearRide ? null : (rideStatus ?? this.rideStatus),
      rideMessage: clearRide ? null : (rideMessage ?? this.rideMessage),
      finalAmount: clearRide ? null : (finalAmount ?? this.finalAmount),
      isLoading: isLoading ?? this.isLoading,
      error: clearError ? null : error ?? this.error,
      bookingRefusal: clearBookingRefusal
          ? null
          : (bookingRefusal ?? this.bookingRefusal),
      areaServiceRequest: clearBookingRefusal
          ? null
          : (areaServiceRequest ?? this.areaServiceRequest),
      longPickupFee: clearRide ? null : (longPickupFee ?? this.longPickupFee),
      paymentStatus: clearRide ? null : (paymentStatus ?? this.paymentStatus),
      earlyDrop: clearRide || clearEarlyDrop ? null : (earlyDrop ?? this.earlyDrop),
      waiting: clearRide ? null : (waiting ?? this.waiting),
      waitingCharge: clearRide ? null : (waitingCharge ?? this.waitingCharge),
      driverNearbyMeters: clearRide ? null : (driverNearbyMeters ?? this.driverNearbyMeters),
      dispute: clearRide ? null : (dispute ?? this.dispute),
      searchStartedAt: clearRide ? null : (searchStartedAt ?? this.searchStartedAt),
    );
  }
}

class BookingFlowNotifier extends StateNotifier<BookingFlowState> {
  BookingFlowNotifier(this._repository, {DateTime Function()? now, Future<LatLng> Function()? locate})
      : _now = now ?? DateTime.now,
        _locate = locate ?? currentDeviceLocation,
        super(const BookingFlowState());

  final BookingRepository _repository;

  /// Wall clock of the search start (replaceable in tests).
  final DateTime Function() _now;

  /// The device position (replaceable in tests); throws [LocationUnavailable] with a message to show.
  final Future<LatLng> Function() _locate;

  Future<List<PlaceSuggestion>> search(String query) {
    return _repository.searchPlaces(query, near: state.pickup?.point);
  }

  /// Starts a fresh trip (contract 9.14): the drop, route, fares, promo and notes of an earlier trip are forgotten so
  /// nothing stale is shown; the pickup and the last chosen vehicle type (only a pre-selection) are kept. Does nothing
  /// while a ride is in flight.
  void startNewTrip() {
    if (state.rideId != null) return;
    state = state.copyWith(
      clearDrop: true,
      clearTrip: true,
      clearPromo: true,
      clearNotes: true,
      clearScheduledTime: true,
      clearError: true,
      clearBookingRefusal: true,
      isLoading: false,
    );
  }

  /// Sign-out: everything of this user's booking is forgotten.
  void resetSession() {
    state = const BookingFlowState();
  }

  Future<void> setPickup(PlaceSuggestion place) async {
    state = state.copyWith(
        pickup: place, clearTrip: true, clearError: true, clearBookingRefusal: true);
    await _refreshRoute();
    await _refreshNearbyVehicles();
  }

  /// Pickup = where the device is, named by reverse geocoding (never raw coordinates: when no name can be had the
  /// place is "Current location" / "Near lat, lng").
  Future<void> useCurrentLocationAsPickup() async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final point = await _locate();
      PlaceSuggestion place;
      try {
        place = await _repository.reverseGeocode(point);
      } catch (_) {
        place = PlaceSuggestion(
          name: HomeBookingStrings.currentLocationName,
          label: nearLabel(point),
          point: point,
        );
      }
      state = state.copyWith(
          isLoading: false,
          pickup: place,
          clearTrip: true,
          clearError: true,
          clearBookingRefusal: true);
      await _refreshRoute();
      await _refreshNearbyVehicles();
    } on LocationUnavailable catch (error) {
      state = state.copyWith(isLoading: false, error: error.message);
    } catch (error) {
      state = state.copyWith(isLoading: false, error: error.toString());
    }
  }

  Future<void> setDrop(PlaceSuggestion place) async {
    state = state.copyWith(
        drop: place, clearTrip: true, clearError: true, clearBookingRefusal: true);
    await _refreshRoute();
  }

  /// The trip planner's swap button: the pickup becomes the drop and the other way round. Needs both ends.
  Future<void> swapPickupAndDrop() async {
    final pickup = state.pickup;
    final drop = state.drop;
    if (pickup == null || drop == null) return;
    state = state.copyWith(
        pickup: drop, drop: pickup, clearTrip: true, clearError: true, clearBookingRefusal: true);
    await _refreshRoute();
    await _refreshNearbyVehicles();
  }

  /// Asks Location and Pricing again for the current pickup and drop (the vehicle screen's retry).
  Future<void> refreshFares() => _refreshRoute();

  void selectVehicle(String vehicleType) {
    state = state.copyWith(vehicleType: vehicleType, clearError: true);
    _refreshNearbyVehicles();
  }

  void selectTip(double tipAmount) {
    state = state.copyWith(tipAmount: tipAmount < 0 ? 0 : tipAmount, clearError: true);
  }

  void setPaymentMethod(String method) {
    state = state.copyWith(paymentMethod: method, clearError: true);
  }

  void setScheduledTime(DateTime? time) {
    if (time == null) {
      state = state.copyWith(clearScheduledTime: true, clearError: true);
    } else {
      state = state.copyWith(scheduledTime: time, clearError: true);
    }
  }

  void setNotes(String? notes) {
    if (notes == null || notes.trim().isEmpty) {
      state = state.copyWith(clearNotes: true, clearError: true);
    } else {
      state = state.copyWith(notes: notes.trim(), clearError: true);
    }
  }

  void toggleRidePreference(String pref) {
    final updated = List<String>.from(state.ridePreferences);
    if (updated.contains(pref)) {
      updated.remove(pref);
    } else {
      updated.add(pref);
    }
    state = state.copyWith(ridePreferences: updated, clearError: true);
  }

  /// Returns an error message string on failure, or null on success.
  Future<String?> applyPromo({
    required String code,
    required String userId,
  }) async {
    final vehicleType = state.vehicleType;
    final fare = state.selectedFare;
    if (vehicleType == null || fare == null) {
      return 'Please select a vehicle first.';
    }

    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final PromoValidationResult result = await _repository.validatePromo(
        code: code,
        userId: userId,
        vehicleType: vehicleType,
        fareAmount: fare,
        currency: state.selectedBreakdown?.total.code ?? MoneyConstants.defaultCurrency,
      );
      if (result.valid) {
        state = state.copyWith(
          isLoading: false,
          promoCode: result.promoCode,
          discountAmount: result.discountAmount?.doubleValue ?? 0,
          promoMessage: result.message,
          clearError: true,
        );
        return null;
      } else {
        state = state.copyWith(isLoading: false, clearError: true);
        return result.message;
      }
    } catch (error) {
      state = state.copyWith(isLoading: false, error: error.toString());
      return error.toString();
    }
  }

  void removePromo() {
    state = state.copyWith(clearPromo: true, clearError: true);
  }

  void updateDriverLocation(DriverLocation location) {
    final previous = state.driverLocation?.timestamp;
    if (previous != null && location.timestamp != null && !location.timestamp!.isAfter(previous)) return;
    if (state.rideId == null || location.rideId == state.rideId) {
      state = state.copyWith(driverLocation: location);
    }
  }

  void assignDriver(DriverAssignment assignment) {
    final driverPoint = assignment.driverLocation;
    state = state.copyWith(
      rideId: assignment.rideId.isEmpty ? state.rideId : assignment.rideId,
      driverAssignment: assignment,
      rideStatus: RideStatuses.driverAssigned,
      rideMessage: 'Driver assigned',
      driverLocation: driverPoint == null
          ? state.driverLocation
          : DriverLocation(rideId: assignment.rideId, point: driverPoint),
    );
  }

  /// Ranks Rider_RideService's real RideStatus progression (see
  /// RideStatuses' doc comment) so reconcileRideStatus never regresses state
  /// on an out-of-order or duplicate update. [RideStatuses.localPending] is
  /// this app's own pre-first-fetch placeholder, not a backend value.
  static const Map<String, int> _rideStatusRank = {
    RideStatuses.localPending: 0,
    RideStatuses.scheduled: 0,
    RideStatuses.created: 0,
    RideStatuses.searching: 0,
    RideStatuses.driverAssigned: 1,
    RideStatuses.driverAccepted: 2,
    RideStatuses.driverArriving: 3,
    RideStatuses.driverAtPickup: 4,
    RideStatuses.rideStarted: 5,
    // Between RIDE_STARTED and RIDE_COMPLETED. The one allowed step back is EARLY_DROP_REQUESTED -> RIDE_STARTED
    // (declined, or timed out with action REJECT): see [canMoveRideStatus].
    RideStatuses.earlyDropRequested: 6,
    RideStatuses.rideCompleted: 7,
    RideStatuses.paymentPending: 8,
    // Below PAYMENT_COMPLETED so a retried payment can still move the ride on.
    RideStatuses.paymentFailed: 9,
    RideStatuses.paymentCompleted: 10,
    // Terminal statuses: nothing follows them.
    RideStatuses.closed: 11,
    RideStatuses.cancelled: 11,
    RideStatuses.expired: 11,
    RideStatuses.noDriver: 11,
  };

  /// Whether the ride may move from [current] to [incoming]: forward (or
  /// sideways) by rank, plus the early-drop decline going back from
  /// EARLY_DROP_REQUESTED to RIDE_STARTED, which the forward-only rule would
  /// otherwise block for good.
  static bool canMoveRideStatus(String? current, String? incoming) {
    if (current == RideStatuses.earlyDropRequested && incoming == RideStatuses.rideStarted) return true;
    return (_rideStatusRank[incoming] ?? -1) >= (_rideStatusRank[current] ?? -1);
  }

  /// Early-drop details for a ride in [status]: the known request merged with
  /// what [booking] says, or null when the ride is not waiting for an answer.
  EarlyDropRequest? _earlyDropFor(String status, BookingDetails booking) {
    if (status != RideStatuses.earlyDropRequested) return null;
    final lat = booking.actualDropLat;
    final lng = booking.actualDropLng;
    final fromRide = EarlyDropRequest(
      expiresAt: booking.earlyDropExpiresAt,
      point: lat == null || lng == null ? null : LatLng(lat, lng),
      // Decision 0.1: an early drop charges the original estimate.
      fare: booking.fareAmount ?? booking.totalAmount,
    );
    return state.earlyDrop == null ? fromRide : state.earlyDrop!.mergedWith(fromRide);
  }

  /// Reconciliation for socket reconnect: the WebSocket push for a status
  /// change (driver_assigned, otp_verified, ride_completed, ...) is
  /// fire-and-forget — a customer whose socket was down when it was sent
  /// (backgrounded app, connectivity blip) never gets it, and nothing
  /// resends it later. Called right after every socket (re)connect with the
  /// server's current view of the active ride so a missed push can't leave
  /// the app stuck showing stale state indefinitely.
  void reconcileRideStatus(BookingDetails booking) {
    if (state.rideId != null && booking.rideId != state.rideId) return;

    if (!canMoveRideStatus(state.rideStatus, booking.status)) return;
    final statusChanged = booking.status != state.rideStatus;

    if (booking.longPickupFee != null) {
      state = state.copyWith(longPickupFee: booking.longPickupFee!.doubleValue);
    }
    final rideMethod = PaymentMethods.normalize(booking.paymentMethod);
    if (rideMethod != null && rideMethod != state.paymentMethod) {
      state = state.copyWith(paymentMethod: rideMethod);
    }
    final earlyDrop = _earlyDropFor(booking.status, booking);
    state = earlyDrop == null
        ? state.copyWith(clearEarlyDrop: true)
        : state.copyWith(earlyDrop: earlyDrop);
    _applyRideFacts(booking);

    // A driver is on the ride from DRIVER_ASSIGNED onwards. If this app missed the assignment push and the ride is
    // already further along (accepted, arriving, ...), it must still switch from "finding a driver" to the driver.
    final driverOnRide = RideStatuses.driverOnRide.contains(booking.status);
    if (driverOnRide &&
        (booking.status == RideStatuses.driverAssigned ||
            state.driverAssignment == null ||
            state.driverAssignment!.rideId != booking.rideId) &&
        booking.driverId != null &&
        booking.driverId!.isNotEmpty) {
      assignDriver(DriverAssignment(
        rideId: booking.rideId,
        driverId: booking.driverId!,
        driverName: booking.driverName,
        vehicleType: booking.vehicleType,
        vehicleNumber: booking.vehicleNumber,
        otp: booking.otp,
        driverRating: booking.driverRating,
        driverPhone: booking.driverPhone,
      ));
      if (booking.status != RideStatuses.driverAssigned) {
        state = state.copyWith(rideStatus: booking.status);
      }
      return;
    }

    if (statusChanged) {
      state = state.copyWith(
        rideId: booking.rideId,
        rideStatus: booking.status,
        finalAmount: booking.totalAmount?.doubleValue,
        paymentStatus: booking.paymentStatus,
        clearError: true,
      );
    } else if (booking.paymentStatus != null && booking.paymentStatus != state.paymentStatus) {
      // Same status, newer payment facts (e.g. the payment completed a moment before the ride closes).
      state = state.copyWith(paymentStatus: booking.paymentStatus);
    }
  }

  /// Waiting and dispute facts of a ride read (only what it knows; a frame's newer facts are kept otherwise).
  void _applyRideFacts(BookingDetails booking) {
    final dispute = booking.dispute == null
        ? null
        : RideDispute(
            status: booking.dispute!.status,
            reason: booking.dispute!.reason ?? state.dispute?.reason,
            finalFare: booking.totalAmount,
          );
    state = state.copyWith(
      waiting: booking.waiting == null
          ? null
          : booking.waiting!.withRate(booking.waiting!.ratePerMin ?? state.waiting?.ratePerMin),
      waitingCharge: booking.waitingCharge?.doubleValue,
      dispute: dispute,
    );
  }

  /// Re-reads the current ride from the ride service and reconciles it, for
  /// screens that must not depend on the socket alone (e.g. a cash ride waiting
  /// for the driver's confirmation). Errors are left to the caller.
  Future<void> refreshRideStatus() async {
    final rideId = state.rideId;
    if (rideId == null || rideId.isEmpty) return;
    final booking = await _repository.fetchRideStatus(rideId);
    reconcileRideStatus(booking);
  }

  /// Applies what a Rider_RideService lifecycle frame (/topic/rides/{id},
  /// RideEventMessage) or the matching push says on its own, before the ride
  /// re-read that follows every frame: the early-drop request and its outcome,
  /// and the payment result (PAYMENT_COMPLETED / PAYMENT_FAILED carry
  /// `paymentStatus`). Other events are left to the re-read. Event names are
  /// matched case-insensitively; a frame for another ride is ignored.
  void applyLifecycleFrame(Map<String, dynamic> frame) {
    final event = frame['event']?.toString().trim().toUpperCase();
    if (event == null || event.isEmpty) return;
    final rideId = frame['rideId']?.toString();
    if (state.rideId != null && rideId != null && rideId.isNotEmpty && rideId != state.rideId) return;
    final nextRideId = rideId == null || rideId.isEmpty ? state.rideId : rideId;

    if (event == RideLifecycleEvents.earlyDropRequested) {
      if (!canMoveRideStatus(state.rideStatus, RideStatuses.earlyDropRequested)) return;
      final request = EarlyDropRequest.fromFrame(frame);
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: RideStatuses.earlyDropRequested,
        earlyDrop: state.earlyDrop == null ? request : request.mergedWith(state.earlyDrop!),
        clearError: true,
      );
    } else if (RideLifecycleEvents.earlyDropCompleted.contains(event)) {
      if (!canMoveRideStatus(state.rideStatus, RideStatuses.rideCompleted)) return;
      final fare = readAmount(frame['finalFare']);
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: RideStatuses.rideCompleted,
        finalAmount: fare ?? state.earlyDrop?.fare?.doubleValue ?? state.finalAmount,
        clearEarlyDrop: true,
        clearError: true,
      );
    } else if (RideLifecycleEvents.earlyDropRejected.contains(event)) {
      // Only an open request can be declined; a late frame must not pull a completed ride back.
      if (state.rideStatus != RideStatuses.earlyDropRequested) return;
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: RideStatuses.rideStarted,
        clearEarlyDrop: true,
        clearError: true,
      );
    } else if (event == RideLifecycleEvents.paymentCompleted || event == RideLifecycleEvents.paymentFailed) {
      final paymentStatus = frame['paymentStatus']?.toString();
      final status = event == RideLifecycleEvents.paymentCompleted
          ? RideStatuses.paymentCompleted
          : RideStatuses.paymentFailed;
      final move = canMoveRideStatus(state.rideStatus, status);
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: move ? status : state.rideStatus,
        paymentStatus: paymentStatus == null || paymentStatus.isEmpty ? null : paymentStatus,
        finalAmount: move ? readAmount(frame['finalFare']) : null,
        clearEarlyDrop: move,
      );
    } else if (event == RideLifecycleEvents.noDriver || event == RideLifecycleEvents.noDriverFound) {
      // Nobody accepted in time: the search is over (the screen offers to book again).
      // Only a ride still searching can end this way; a late frame never undoes an assigned driver.
      if (state.rideStatus != null && !RideStatuses.searchingForDriver.contains(state.rideStatus)) return;
      state = state.copyWith(rideId: nextRideId, rideStatus: RideStatuses.noDriver, clearError: true);
    } else if (event == RideLifecycleEvents.driverNearby) {
      state = state.copyWith(
        rideId: nextRideId,
        driverNearbyMeters: _frameNumber(frame['distanceMeters'])?.round() ?? state.driverNearbyMeters ?? 0,
      );
    } else if (event == RideLifecycleEvents.driverArrived || event == RideLifecycleEvents.driverAtPickup) {
      final waiting = RideWaiting.fromMap(frame);
      final move = canMoveRideStatus(state.rideStatus, RideStatuses.driverAtPickup);
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: move ? RideStatuses.driverAtPickup : state.rideStatus,
        waiting: waiting,
      );
    } else if (event == RideLifecycleEvents.waitingChargeStarted) {
      final rate = readAmount(frame['waitingChargePerMin']);
      final current = state.waiting;
      state = state.copyWith(rideId: nextRideId, waiting: current?.withRate(rate));
    } else if (event == RideLifecycleEvents.rideStarted) {
      final move = canMoveRideStatus(state.rideStatus, RideStatuses.rideStarted);
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: move ? RideStatuses.rideStarted : state.rideStatus,
        waitingCharge: readAmount(frame['waitingCharge']),
      );
    } else if (event == RideLifecycleEvents.rideCompleted ||
        event == RideLifecycleEvents.paymentPending ||
        event == RideLifecycleEvents.rideClosed) {
      final status = switch (event) {
        RideLifecycleEvents.rideCompleted => RideStatuses.rideCompleted,
        RideLifecycleEvents.paymentPending => RideStatuses.paymentPending,
        _ => RideStatuses.closed,
      };
      if (!canMoveRideStatus(state.rideStatus, status)) return;
      final method = PaymentMethods.normalize(readString(frame['paymentMethod']));
      state = state.copyWith(
        rideId: nextRideId,
        rideStatus: status,
        finalAmount: readAmount(frame['finalFare']),
        waitingCharge: readAmount(frame['waitingCharge']),
        paymentMethod: method,
        clearEarlyDrop: true,
        clearError: true,
      );
    } else if (event == RideLifecycleEvents.disputeOpened) {
      state = state.copyWith(
        rideId: nextRideId,
        dispute: RideDispute(status: RideDisputeStatuses.open, reason: readString(frame['reason'])),
      );
    } else if (event == RideLifecycleEvents.disputeResolved) {
      final resolution = readString(frame['resolution'])?.toUpperCase();
      final fare = readMoney(frame['finalFare']);
      state = state.copyWith(
        rideId: nextRideId,
        dispute: RideDispute(
          status: RideDisputeStatuses.byResolution[resolution] ?? resolution ?? RideDisputeStatuses.resolvedAccepted,
          reason: state.dispute?.reason,
          finalFare: fare,
        ),
        finalAmount: fare?.doubleValue,
      );
    }
  }

  static double? _frameNumber(Object? value) =>
      value is num ? value.toDouble() : double.tryParse(value?.toString() ?? '');

  /// The customer agrees to end the trip at the driver's point (7.3).
  Future<EarlyDropAnswerResult> acceptEarlyDrop() => _answerEarlyDrop(accept: true);

  /// The customer wants to continue to the drop (7.3).
  Future<EarlyDropAnswerResult> declineEarlyDrop() => _answerEarlyDrop(accept: false);

  /// Sends the answer and applies the ride it returns. 409 RIDE_INVALID_STATE
  /// means the decision was already made (the other answer, or the timeout):
  /// the ride is re-read and [EarlyDropAnswerResult.alreadyDecided] returned.
  /// Any other failure is rethrown for the screen to show.
  Future<EarlyDropAnswerResult> _answerEarlyDrop({required bool accept}) async {
    final rideId = state.rideId;
    if (rideId == null || rideId.isEmpty) return EarlyDropAnswerResult.alreadyDecided;
    try {
      final ride = accept
          ? await _repository.acceptEarlyDrop(rideId)
          : await _repository.declineEarlyDrop(rideId);
      if (ride != null && ride.rideId.isNotEmpty) {
        reconcileRideStatus(ride);
      }
      // The answer is known even when the response carried no ride: apply it locally (the re-reads confirm it).
      if (state.rideStatus == RideStatuses.earlyDropRequested) {
        applyLifecycleFrame({
          'event': accept ? RideLifecycleEvents.earlyDropAccepted : RideLifecycleEvents.earlyDropDeclined,
          'rideId': rideId,
        });
      }
      return EarlyDropAnswerResult.done;
    } catch (error) {
      if (!ApiError.matches(error, RideErrorCodes.invalidStateHttpStatus, RideErrorCodes.invalidState)) rethrow;
      try {
        await refreshRideStatus();
      } catch (_) {
        // The screen's own re-read every few seconds catches up.
      }
      return EarlyDropAnswerResult.alreadyDecided;
    }
  }

  void handleRideEvent(Map<String, dynamic> event) {
    final eventName = event['event']?.toString();
    if (eventName == null) return;

    final rideId = event['rideId']?.toString();
    if (state.rideId != null && rideId != null && rideId != state.rideId) {
      return;
    }

    // Maps the monolith socket's lowercase event names to RideStatuses' real
    // vocabulary (not the old monolith status strings) so this and
    // reconcileRideStatus always agree on what state.rideStatus can contain.
    final status = switch (eventName) {
      'driver_en_route' => RideStatuses.driverArriving,
      'driver_arrived' => RideStatuses.driverAtPickup,
      'otp_verified' => RideStatuses.rideStarted,
      'ride_completed' => RideStatuses.rideCompleted,
      'ride_cancelled_by_driver' => RideStatuses.cancelled,
      'no_driver_found' => RideStatuses.noDriver,
      _ => state.rideStatus,
    };
    // A late push (e.g. ride_completed after the ride already closed) must not move the ride backwards.
    final keepCurrent = (_rideStatusRank[status] ?? -1) < (_rideStatusRank[state.rideStatus] ?? -1);

    state = state.copyWith(
      rideId: rideId == null || rideId.isEmpty ? state.rideId : rideId,
      rideStatus: keepCurrent ? state.rideStatus : status,
      rideMessage: event['message']?.toString() ?? eventName.replaceAll('_', ' '),
      finalAmount: readAmount(event['finalAmount']),
      clearError: true,
    );
  }

  void restoreBooking(BookingDetails booking) {
    // Another ride's driver, waiting, dispute and nearby facts must not carry over.
    if (state.rideId != null && state.rideId != booking.rideId) {
      state = state.copyWith(clearRide: true);
    }
    final pickupPoint = booking.pickupLat == null || booking.pickupLng == null
        ? null
        : LatLng(booking.pickupLat!, booking.pickupLng!);
    final dropPoint = booking.dropLat == null || booking.dropLng == null
        ? null
        : LatLng(booking.dropLat!, booking.dropLng!);
    state = state.copyWith(
      pickup: pickupPoint == null
          ? state.pickup
          : PlaceSuggestion(
              name: booking.pickupLocation ?? 'Pickup',
              label: booking.pickupLocation ?? 'Pickup',
              point: pickupPoint,
            ),
      drop: dropPoint == null
          ? state.drop
          : PlaceSuggestion(
              name: booking.dropLocation ?? 'Drop',
              label: booking.dropLocation ?? 'Drop',
              point: dropPoint,
            ),
      route: pickupPoint == null || dropPoint == null
          ? state.route
          : RoutePlan(
              distanceKm: booking.distanceKm ?? 0,
              durationMinutes: 0,
              geometry: [pickupPoint, dropPoint],
            ),
      fares: booking.vehicleType == null || booking.fareAmount == null
          ? state.fares
          : {booking.vehicleType!: booking.fareAmount!.doubleValue},
      vehicleType: booking.vehicleType ?? state.vehicleType,
      tipAmount: booking.tipAmount?.doubleValue ?? state.tipAmount,
      rideId: booking.rideId,
      rideStatus: booking.status,
      finalAmount: booking.totalAmount?.doubleValue,
      longPickupFee: booking.longPickupFee?.doubleValue,
      paymentStatus: booking.paymentStatus,
      // A resumed ride pays the way it was booked (e.g. a UPI ride must not show the cash card).
      paymentMethod: PaymentMethods.normalize(booking.paymentMethod),
      earlyDrop: _earlyDropFor(booking.status, booking),
      clearEarlyDrop: booking.status != RideStatuses.earlyDropRequested,
      // A restored search keeps counting from the booking, not from the app's restart.
      searchStartedAt: RideStatuses.searchingForDriver.contains(booking.status) ? booking.createdAt : null,
      clearError: true,
    );
    _applyRideFacts(booking);
  }

  Future<void> repeatBooking(BookingDetails booking) async {
    final pickupPoint = booking.pickupLat == null || booking.pickupLng == null
        ? null
        : LatLng(booking.pickupLat!, booking.pickupLng!);
    final dropPoint = booking.dropLat == null || booking.dropLng == null
        ? null
        : LatLng(booking.dropLat!, booking.dropLng!);

    state = state.copyWith(
      pickup: pickupPoint == null
          ? state.pickup
          : PlaceSuggestion(
              name: booking.pickupLocation ?? 'Pickup',
              label: booking.pickupLocation ?? 'Pickup',
              point: pickupPoint,
            ),
      drop: dropPoint == null
          ? state.drop
          : PlaceSuggestion(
              name: booking.dropLocation ?? 'Drop',
              label: booking.dropLocation ?? 'Drop',
              point: dropPoint,
            ),
      // The old trip's straight line, 0-min duration and single fare are not reused: the route and every vehicle
      // type's fare are fetched fresh below (contract 9.6), the old vehicle type is only pre-selected.
      clearTrip: true,
      vehicleType: booking.vehicleType ?? state.vehicleType,
      tipAmount: booking.tipAmount?.doubleValue ?? 0,
      paymentMethod: 'Cash',
      clearPromo: true,
      clearRide: true,
      clearNotes: true,
      ridePreferences: const [],
      clearError: true,
      clearBookingRefusal: true,
    );
    await _refreshRoute();
    await _refreshNearbyVehicles();
  }

  Future<String> requestRide(String userId) async {
    final pickup = state.pickup;
    final drop = state.drop;
    final route = state.route;
    final vehicleType = state.vehicleType;
    final fare = state.selectedFare;
    if (pickup == null || drop == null || route == null || vehicleType == null || fare == null) {
      throw StateError('Pickup, drop, vehicle, route and fare are required.');
    }
    final areaIssue = state.serviceAreaIssue;
    if (areaIssue != null) {
      // The screen disables booking already; this keeps a stray call from
      // sending a request the ride service would refuse anyway.
      throw StateError('Booking blocked: ${areaIssue.name}');
    }

    // A new ride starts with no ride state: the previous ride's driver, OTP, status and location must not carry over
    // (the screen would show the old driver and the old OTP as if they belonged to this ride).
    state = state.copyWith(clearRide: true, isLoading: true, clearError: true);
    try {
      final result = await _repository.requestRide(
        userId: userId,
        vehicleType: vehicleType,
        pickupLabel: pickup.label,
        dropLabel: drop.label,
        pickup: pickup.point,
        drop: drop.point,
        distanceKm: route.distanceKm,
        totalAmount: state.selectedTotal ?? fare,
        tipAmount: state.tipAmount,
        paymentMethod: state.paymentMethod,
        promoCode: state.promoCode,
        discountAmount: state.discountAmount,
        scheduledAt: state.scheduledTime,
        notes: state.notes,
        ridePreferences: state.ridePreferences,
        quoteToken: state.selectedQuoteToken,
      );
      state = state.copyWith(
        isLoading: false,
        rideId: result.rideId,
        notifiedDriverCount: result.notifiedCount,
        rideStatus: RideStatuses.localPending,
        searchStartedAt: _now(),
      );
      return result.rideId;
    } catch (error) {
      final refusal = serviceAreaIssueFromError(error);
      if (refusal != null) {
        // Shown as the service-area notice, not as a raw error banner.
        // Cleared first so a refusal without a place drops an earlier one's place.
        state = state.copyWith(clearBookingRefusal: true).copyWith(
            isLoading: false,
            bookingRefusal: refusal,
            areaServiceRequest: areaServiceRequestFromError(error),
            clearError: true);
      } else {
        state = state.copyWith(isLoading: false, error: error.toString());
      }
      rethrow;
    }
  }

  /// Books the same trip again (pickup, drop, vehicle, payment method, preferences) after nobody accepted it. A search
  /// the app gave up on while the server still lists it as searching is cancelled first, so the customer never holds
  /// two rides; a failed cancel is ignored (the server ends that search on its own). Errors of the new booking are
  /// rethrown, like [requestRide].
  Future<String> retryBooking(String userId) async {
    final previousRideId = state.rideId;
    if (previousRideId != null && previousRideId.isNotEmpty && !RideStatuses.ended.contains(state.rideStatus)) {
      try {
        await _repository.cancelRide(
          rideId: previousRideId,
          userId: userId,
          reason: SearchingStrings.giveUpCancelReason,
        );
      } catch (_) {
        // The server's own no-driver timeout ends it.
      }
    }
    return requestRide(userId);
  }

  /// Leaves a search that ended without a driver: the ride is forgotten, the trip (pickup, drop, vehicle) is kept.
  void clearEndedSearch() {
    state = state.copyWith(clearRide: true, clearError: true);
  }

  Future<void> _refreshRoute() async {
    final pickup = state.pickup;
    final drop = state.drop;
    if (pickup == null || drop == null) return;

    bool stillCurrent() => state.pickup?.point == pickup.point && state.drop?.point == drop.point;

    state = state.copyWith(isLoading: true);
    try {
      final route = await _repository.route(pickup.point, drop.point);
      final fareResult = await _repository.calculateFares(
        route,
        pickup: pickup.point,
        drop: drop.point,
      );
      // A newer pickup or drop was chosen meanwhile: its own refresh owns the state.
      if (!stillCurrent()) return;
      state = state.copyWith(
        isLoading: false,
        route: route,
        fares: fareResult.fares,
        fareBreakdowns: fareResult.breakdowns,
        offeredVehicleTypes: fareResult.offered,
      );
      await _refreshNearbyVehicles();
    } catch (error) {
      if (!stillCurrent()) return;
      // Never leave an older trip's route or fares on screen as if they belonged to this one.
      state = state.copyWith(isLoading: false, clearTrip: true, error: error.toString());
    }
  }

  Future<void> _refreshNearbyVehicles() async {
    final pickup = state.pickup;
    if (pickup == null) return;

    try {
      final vehicles = await _repository.fetchNearbyVehicles(
        pickup.point,
        vehicleType: state.vehicleType,
      );
      state = state.copyWith(nearbyVehicles: vehicles, clearError: true);
    } catch (error) {
      state = state.copyWith(error: error.toString());
    }
  }
}
