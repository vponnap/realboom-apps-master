import 'dart:async';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import '../../core/config/app_config.dart';
import 'driver_models.dart';
import 'driver_repository.dart';

class DriverState {
  const DriverState({
    this.online = false,
    this.busy = false,
    this.available = const [],
    this.current,
    this.error,
  });
  final bool online, busy;
  final List<DeliveryAssignment> available;
  final DeliveryAssignment? current;
  final String? error;
  DriverState copyWith({
    bool? online,
    bool? busy,
    List<DeliveryAssignment>? available,
    DeliveryAssignment? current,
    bool clearCurrent = false,
    String? error,
  }) => DriverState(
    online: online ?? this.online,
    busy: busy ?? this.busy,
    available: available ?? this.available,
    current: clearCurrent ? null : (current ?? this.current),
    error: error,
  );
}

final driverProvider = StateNotifierProvider<DriverController, DriverState>(
  (ref) => DriverController(ref.read(driverRepositoryProvider))..load(),
);

class DriverController extends StateNotifier<DriverState> {
  DriverController(this.repo) : super(const DriverState());
  final DriverRepository repo;
  Timer? _timer;
  Future<void> load() async {
    try {
      final p = await repo.profile();
      final current = await repo.current();
      final online =
          p['availability'] == 'AVAILABLE' || p['availability'] == 'BUSY';
      state = state.copyWith(online: online, current: current, busy: false);
      if (online) {
        await refreshRequests();
        _startLocation();
      }
    } catch (e) {
      state = state.copyWith(error: '$e');
    }
  }

  Future<void> toggle(bool online) async {
    state = state.copyWith(busy: true);
    try {
      await repo.status(online ? 'AVAILABLE' : 'OFFLINE');
      state = state.copyWith(
        online: online,
        busy: false,
        available: online ? state.available : [],
      );
      if (online) {
        await refreshRequests();
        _startLocation();
      } else {
        _timer?.cancel();
      }
    } catch (e) {
      state = state.copyWith(busy: false, error: '$e');
    }
  }

  Future<void> refreshRequests() async {
    if (!state.online) return;
    try {
      state = state.copyWith(available: await repo.available());
    } catch (e) {
      state = state.copyWith(error: '$e');
    }
  }

  Future<void> act(
    DeliveryAssignment a,
    String action, {
    Map<String, dynamic>? body,
  }) async {
    state = state.copyWith(busy: true);
    try {
      final updated = await repo.action(a.id, action, body: body);
      final done =
          updated.status == 'DELIVERED' ||
          updated.status == 'CANCELLED' ||
          updated.status == 'REJECTED';
      state = state.copyWith(
        busy: false,
        current: done ? null : updated,
        clearCurrent: done,
        available: state.available.where((x) => x.id != a.id).toList(),
      );
    } catch (e) {
      state = state.copyWith(busy: false, error: '$e');
      await load();
    }
  }

  Future<void> _location() async {
    if (!state.online) return;
    if (!await Geolocator.isLocationServiceEnabled()) return;
    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied ||
        permission == LocationPermission.deniedForever) {
      return;
    }
    final p = await Geolocator.getCurrentPosition();
    await repo.location(p.latitude, p.longitude, p.heading, p.speed);
  }

  void _startLocation() {
    _timer?.cancel();
    _location();
    _timer = Timer.periodic(AppConfig.locationInterval, (_) => _location());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }
}
