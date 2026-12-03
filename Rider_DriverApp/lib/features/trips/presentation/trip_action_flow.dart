import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:latlong2/latlong.dart';

import '../../../core/widgets/app_confirmation_dialog.dart';
import '../../dashboard/data/dashboard_repository.dart';
import '../data/device_location_service.dart';
import '../domain/location_fix.dart';
import '../domain/ride_action_error.dart';
import '../domain/ride_snapshot.dart';
import '../domain/trip_action_constants.dart';
import 'trip_action_strings.dart';
import 'widgets/location_reason_picker.dart';

final tripActionFlowProvider = Provider<TripActionFlow>((ref) {
  return TripActionFlow(
    repository: ref.watch(dashboardRepositoryProvider),
    location: ref.watch(deviceLocationServiceProvider),
  );
});

enum TripActionKind { done, cancelled, failed, earlyDropRequested }

/// What a trip action ended with. [message] is set for [TripActionKind.failed];
/// [snapshot] is the ride the server answered with, when it sent one.
class TripActionOutcome {
  const TripActionOutcome._(this.kind, {this.message, this.snapshot});

  const TripActionOutcome.done([RideSnapshot? snapshot]) : this._(TripActionKind.done, snapshot: snapshot);
  const TripActionOutcome.cancelled() : this._(TripActionKind.cancelled);
  const TripActionOutcome.failed(String message) : this._(TripActionKind.failed, message: message);
  const TripActionOutcome.earlyDropRequested(RideSnapshot? snapshot)
      : this._(TripActionKind.earlyDropRequested, snapshot: snapshot);

  final TripActionKind kind;
  final String? message;
  final RideSnapshot? snapshot;
}

/// The message to show for a failed ride call that has no dedicated handling.
String messageForRideError(RideActionError error) {
  switch (error.code) {
    case RideErrorCodes.overrideNotAllowed:
      return TripActionStrings.overrideNotAllowed;
    case RideErrorCodes.notAssignedDriver:
      return TripActionStrings.notAssignedDriver;
    case RideErrorCodes.invalidState:
      return TripActionStrings.invalidState;
    case RideErrorCodes.locationRequired:
      return TripActionStrings.locationStillRequired;
  }
  if (error.isNetwork) return TripActionStrings.network;
  final server = error.serverMessage;
  // A bare code is not a sentence; anything else is the server's own explanation.
  if (server != null && server.isNotEmpty && !RideErrorCodes.all.contains(server)) return server;
  final status = error.httpStatus;
  return status != null ? TripActionStrings.failedWithStatus(status) : TripActionStrings.failed;
}

/// Arrive, complete and early-drop as the driver experiences them: read the
/// GPS, ask for a reason when there is none, send the location fix, and turn
/// the ride service's answers (section 7.2 / 7.3) into a next step. The radius
/// shown on screen is only a hint ([TripActionConfig.displayRadiusMeters]);
/// the server decides, so a far-away driver is asked to confirm rather than
/// blocked.
class TripActionFlow {
  TripActionFlow({
    required this.repository,
    required this.location,
    DateTime Function()? now,
  }) : _now = now ?? DateTime.now;

  final DashboardRepository repository;
  final DeviceLocationService location;
  final DateTime Function() _now;
  final Distance _distance = const Distance();

  /// Distance in metres from [fix] to [target], when both are known.
  double? distanceTo(LocationFix? fix, LatLng? target) {
    final point = fix?.point;
    if (point == null || target == null) return null;
    return _distance.as(LengthUnit.Meter, point, target);
  }

  /// "Heading to the pickup", with the device position when it has one. A
  /// progress signal only: callers fire it without waiting, and no reason is
  /// asked when GPS is off.
  Future<void> markEnRoute({required String rideId, required String driverId}) async {
    LocationFix? fix;
    try {
      fix = (await location.currentFix()).fix;
    } catch (_) {
      fix = null;
    }
    await repository.markEnRoute(rideId: rideId, driverId: driverId, fix: fix);
  }

  /// Marks the driver arrived at the pickup.
  Future<TripActionOutcome> arrive(
    BuildContext context, {
    required String rideId,
    required String driverId,
    LatLng? pickup,
    LocationFix? latest,
  }) async {
    final fix = await _resolveFix(context, TripTarget.pickup, latest);
    if (fix == null || !context.mounted) return const TripActionOutcome.cancelled();
    final distance = distanceTo(fix, pickup);
    if (distance != null && distance > TripActionConfig.displayRadiusMeters) {
      final go = await showAppConfirmationDialog(
        context: context,
        title: TripActionStrings.arriveFarTitle,
        message: TripActionStrings.arriveFarMessage(distance),
        confirmLabel: TripActionStrings.arriveAnyway,
        cancelLabel: TripActionStrings.notYet,
        icon: Icons.place_rounded,
      );
      if (!go || !context.mounted) return const TripActionOutcome.cancelled();
    }
    return _send(
      context,
      rideId: rideId,
      target: TripTarget.pickup,
      fix: fix,
      localDistance: distance,
      call: (f) async {
        await repository.markArrived(rideId: rideId, driverId: driverId, fix: f);
        return null;
      },
    );
  }

  /// Completes the trip; far from the drop the server asks for the early-drop
  /// confirmation and the driver is offered to request it.
  Future<TripActionOutcome> complete(
    BuildContext context, {
    required String rideId,
    required String driverId,
    LatLng? drop,
    LocationFix? latest,
  }) async {
    final fix = await _resolveFix(context, TripTarget.drop, latest);
    if (fix == null || !context.mounted) return const TripActionOutcome.cancelled();
    final distance = distanceTo(fix, drop);
    final far = distance != null && distance > TripActionConfig.displayRadiusMeters;
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: TripActionStrings.completeTitle,
      message: far ? TripActionStrings.completeFarMessage(distance) : TripActionStrings.completeMessage,
      confirmLabel: TripActionStrings.completeConfirm,
      cancelLabel: TripActionStrings.notYet,
      icon: Icons.flag_rounded,
      confirmIcon: Icons.flag_rounded,
    );
    if (!confirmed || !context.mounted) return const TripActionOutcome.cancelled();

    LocationFix? earlyDropFix;
    double? earlyDropDistance;
    final outcome = await _send(
      context,
      rideId: rideId,
      target: TripTarget.drop,
      fix: fix,
      localDistance: distance,
      onEarlyDropRequired: (f, serverDistance) {
        earlyDropFix = f;
        earlyDropDistance = serverDistance ?? distance;
      },
      call: (f) async {
        await repository.endRide(rideId: rideId, driverId: driverId, fix: f);
        return null;
      },
    );
    if (earlyDropFix == null || !context.mounted) return outcome;

    final askCustomer = await showAppConfirmationDialog(
      context: context,
      title: TripActionStrings.earlyDropTitle,
      message: earlyDropDistance != null
          ? TripActionStrings.earlyDropFarMessage(earlyDropDistance!)
          : TripActionStrings.earlyDropMessage,
      confirmLabel: TripActionStrings.earlyDropConfirm,
      cancelLabel: TripActionStrings.notYet,
      icon: Icons.hail_rounded,
    );
    if (!askCustomer || !context.mounted) return const TripActionOutcome.cancelled();
    return _requestEarlyDrop(context, rideId: rideId, fix: earlyDropFix!);
  }

  /// "Customer wants to get down here": asks the customer to accept ending the trip.
  Future<TripActionOutcome> earlyDrop(
    BuildContext context, {
    required String rideId,
    LatLng? drop,
    LocationFix? latest,
  }) async {
    final fix = await _resolveFix(context, TripTarget.drop, latest);
    if (fix == null || !context.mounted) return const TripActionOutcome.cancelled();
    final distance = distanceTo(fix, drop);
    final confirmed = await showAppConfirmationDialog(
      context: context,
      title: TripActionStrings.earlyDropTitle,
      message: distance != null ? TripActionStrings.earlyDropFarMessage(distance) : TripActionStrings.earlyDropMessage,
      confirmLabel: TripActionStrings.earlyDropConfirm,
      cancelLabel: TripActionStrings.notYet,
      icon: Icons.hail_rounded,
    );
    if (!confirmed || !context.mounted) return const TripActionOutcome.cancelled();
    return _requestEarlyDrop(context, rideId: rideId, fix: fix);
  }

  Future<TripActionOutcome> _requestEarlyDrop(
    BuildContext context, {
    required String rideId,
    required LocationFix fix,
  }) async {
    final outcome = await _send(
      context,
      rideId: rideId,
      target: TripTarget.drop,
      fix: fix,
      call: (f) => repository.requestEarlyDrop(rideId: rideId, fix: f),
    );
    if (outcome.kind != TripActionKind.done) return outcome;
    return TripActionOutcome.earlyDropRequested(outcome.snapshot);
  }

  /// The fix to send: the screen's own recent fix, a fresh one, or (no GPS)
  /// an override reason the driver picks. Null when the driver cancelled.
  Future<LocationFix?> _resolveFix(BuildContext context, TripTarget target, LocationFix? latest) async {
    if (latest != null && latest.isFresh(_now(), TripActionConfig.reuseFixMaxAge)) return latest;
    final result = await location.currentFix();
    if (result.hasFix) return result.fix;
    if (!context.mounted) return null;
    final picked = await showLocationReasonPicker(context, target: target);
    if (picked == null) return null;
    return LocationFix(capturedAt: _now(), overrideReason: picked.reason, overrideNote: picked.note);
  }

  /// Sends [call] and handles the location answers. RIDE_LOCATION_REQUIRED
  /// opens the reason picker once and resends with the reason.
  Future<TripActionOutcome> _send(
    BuildContext context, {
    required String rideId,
    required TripTarget target,
    required LocationFix fix,
    required Future<RideSnapshot?> Function(LocationFix fix) call,
    double? localDistance,
    void Function(LocationFix fix, double? serverDistance)? onEarlyDropRequired,
  }) async {
    var current = fix;
    var askedReason = false;
    while (true) {
      try {
        return TripActionOutcome.done(await call(current));
      } catch (error) {
        final e = RideActionError.from(error);
        final distance = e.distanceMeters ?? localDistance;
        switch (e.code) {
          case RideErrorCodes.locationRequired:
            if (askedReason || !context.mounted) {
              return const TripActionOutcome.failed(TripActionStrings.locationStillRequired);
            }
            askedReason = true;
            final picked = await showLocationReasonPicker(context, target: target, serverAsked: true);
            if (picked == null) return const TripActionOutcome.cancelled();
            current = current.withOverride(picked.reason, note: picked.note);
            continue;
          case RideErrorCodes.notAtPickup:
            return TripActionOutcome.failed(
                distance != null ? TripActionStrings.fromPickup(distance) : messageForRideError(e));
          case RideErrorCodes.notAtDrop:
            return TripActionOutcome.failed(
                distance != null ? TripActionStrings.fromDrop(distance) : messageForRideError(e));
          case RideErrorCodes.earlyDropConfirmationRequired:
            if (onEarlyDropRequired != null) {
              onEarlyDropRequired(current, e.distanceMeters);
              return const TripActionOutcome.cancelled();
            }
            return TripActionOutcome.failed(messageForRideError(e));
          case RideErrorCodes.invalidState:
            if (target == TripTarget.pickup && await _alreadyAtPickup(rideId)) {
              return const TripActionOutcome.done();
            }
            return TripActionOutcome.failed(messageForRideError(e));
          default:
            return TripActionOutcome.failed(messageForRideError(e));
        }
      }
    }
  }

  /// A repeated "arrived" for a ride already at (or past) the pickup is not an error.
  Future<bool> _alreadyAtPickup(String rideId) async {
    try {
      return (await repository.fetchRide(rideId))?.isAtOrPastPickup ?? false;
    } catch (_) {
      return false;
    }
  }
}

/// The message for a failed in-ride call start (call/initiate or the call
/// session itself): the server's reason when it gave one, else a generic one.
String callErrorMessage(Object error) {
  final e = RideActionError.from(error);
  return e.code != null || e.isNetwork ? messageForRideError(e) : TripActionStrings.callFailed;
}
