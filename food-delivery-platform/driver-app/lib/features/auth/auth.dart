import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/network/api_client.dart';

class DriverSession {
  const DriverSession(this.driverId, this.name);
  final String driverId, name;
}

final authProvider =
    StateNotifierProvider<AuthController, AsyncValue<DriverSession?>>(
      (ref) => AuthController(ref.read(apiClientProvider)),
    );

class AuthController extends StateNotifier<AsyncValue<DriverSession?>> {
  AuthController(this.api) : super(const AsyncLoading()) {
    _expirySubscription = api.sessionExpired.stream.listen((_) {
      state = const AsyncData(null);
    });
    restore();
  }
  final ApiClient api;
  late final StreamSubscription<void> _expirySubscription;
  Future<void> restore() async {
    final id = await api.storage.driverId();
    state = AsyncData(id == null ? null : DriverSession(id, 'Driver'));
  }

  Future<void> login(String mobile, String password) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(() async {
      final response = await api.dio.post<Map<String, dynamic>>(
        '/api/v1/auth/driver/login',
        data: {'mobile': mobile, 'password': password},
      );
      final data = response.data!['data'] as Map<String, dynamic>;
      await api.storage.save(data);
      return DriverSession(data['driverId'] as String, data['name'] as String);
    });
  }

  Future<void> logout() async {
    await api.storage.clear();
    state = const AsyncData(null);
  }

  @override
  void dispose() {
    _expirySubscription.cancel();
    super.dispose();
  }
}
