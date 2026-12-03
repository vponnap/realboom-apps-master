import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../trips/data/device_location_service.dart';
import '../data/demand_repository.dart';
import '../demand_constants.dart';
import '../domain/demand_place.dart';

/// Where the "I want to drive here" card stands. [hidden]: nothing to ask
/// (no location, no place, a franchise covers it, or the lookup failed).
enum DrivePromptStatus { hidden, ready, sending, sent, failed }

/// The card's state: its status and the place it is about.
class DrivePromptState {
  const DrivePromptState(this.status, [this.place]);

  const DrivePromptState.hidden() : this(DrivePromptStatus.hidden);

  final DrivePromptStatus status;
  final DemandPlace? place;
}

final drivePromptProvider = StateNotifierProvider<DrivePromptNotifier, DrivePromptState>(
    (ref) => DrivePromptNotifier(ref.watch(demandRepositoryProvider), ref.watch(deviceLocationServiceProvider)));

/// Shows the card on the dashboard only when the driver's current location is
/// in a place no franchise runs rides in. Never asks for a location permission
/// the driver has not given, never blocks the dashboard, and stays hidden on
/// any failure of the lookup: it is a planning signal, not a feature the driver
/// depends on.
class DrivePromptNotifier extends StateNotifier<DrivePromptState> {
  DrivePromptNotifier(this._repository, this._location) : super(const DrivePromptState.hidden());

  final DemandRepository _repository;
  final DeviceLocationService _location;
  bool _checked = false;

  /// Looks the driver's place up once per app session.
  Future<void> check() async {
    if (_checked) {
      return;
    }
    _checked = true;
    try {
      // The dashboard already needs the location (the driver's map and going online); without it the fix is
      // "unavailable" and the card stays hidden.
      final fix = await _location.currentFix();
      final position = fix.fix;
      if (!fix.hasFix || position == null || position.lat == null || position.lng == null) {
        return;
      }
      final place = await _repository.placeAt(position.lat!, position.lng!);
      if (place.worthAsking && mounted) {
        state = DrivePromptState(DrivePromptStatus.ready, place);
      }
    } catch (_) {
      // Stay hidden: the card is optional.
    }
  }

  Future<void> askToDrive() async {
    final place = state.place;
    if (place == null || (state.status != DrivePromptStatus.ready && state.status != DrivePromptStatus.failed)) {
      return;
    }
    state = DrivePromptState(DrivePromptStatus.sending, place);
    try {
      await _repository.askToDrive(place.locationId!);
      state = DrivePromptState(DrivePromptStatus.sent, place);
    } on DioException catch (error) {
      // A refusal (the place or the application is not offered, or the driver may not vote) will not change on a
      // retry: withdraw the card. No answer, a timeout, a rate limit or a server error may be tried again.
      final status = error.response?.statusCode;
      final refused = status != null && status >= 400 && status < 500 && !DemandApi.retryableClientStatuses.contains(status);
      state = refused ? const DrivePromptState.hidden() : DrivePromptState(DrivePromptStatus.failed, place);
    } catch (_) {
      state = DrivePromptState(DrivePromptStatus.failed, place);
    }
  }
}
