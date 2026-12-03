import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_endpoints.dart';
import '../../core/network/dio_client.dart';
import '../../core/network/token_refresh_service.dart';
import '../../core/storage/secure_storage.dart';

/// Who this app is on the call's signalling socket.
class CallCredentials {
  const CallCredentials({required this.userId, required this.token});

  final String userId;
  final String token;
}

/// The ride service's call endpoints (answer, decline, end) and the session
/// the signalling socket authenticates with. The caller's role is taken from
/// the token server-side, so no body is sent.
class CallSignalApi {
  CallSignalApi(this._ref);

  final Ref _ref;

  Future<void> answer(String rideId) => _post(RideServiceEndpoints.callAnswer(rideId));

  Future<void> decline(String rideId) => _post(RideServiceEndpoints.callDecline(rideId));

  Future<void> end(String rideId) => _post(RideServiceEndpoints.callEnd(rideId));

  /// The signed-in id and a fresh access token, or null when signed out.
  Future<CallCredentials?> credentials() async {
    final userId = await _ref.read(secureStorageProvider).getDriverId();
    // Signalling authenticates with this token: refresh it first when it is about to expire.
    final token = await _ref.read(tokenRefreshServiceProvider).getValidAccessToken();
    if (userId == null || token == null) return null;
    return CallCredentials(userId: userId, token: token);
  }

  Future<void> _post(String path) async {
    await _ref.read(rideServiceDioProvider).post<dynamic>(path);
  }
}

final callSignalApiProvider = Provider<CallSignalApi>((ref) => CallSignalApi(ref));
