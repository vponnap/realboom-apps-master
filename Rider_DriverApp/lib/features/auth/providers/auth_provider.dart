import 'dart:async';
import 'dart:typed_data';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../core/config/app_config.dart';
import '../../../core/location/driver_foreground_service.dart';
import '../../../core/network/token_refresh_service.dart';
import '../../../core/overlay/ride_status_overlay_service.dart';
import '../../../core/socket/driver_socket_service.dart';
import '../../../core/storage/secure_storage.dart';
import '../../../core/utils/single_flight.dart';
import '../data/auth_repository.dart';
import '../domain/auth_state.dart';
import '../../../core/timezone/app_date_time.dart';
import '../../../core/timezone/session_timezone.dart';

final authStateProvider = StateNotifierProvider<AuthNotifier, AuthState>((ref) {
  return AuthNotifier(
    ref.watch(authRepositoryProvider),
    ref.watch(secureStorageProvider),
    ref.watch(driverSocketProvider.notifier),
    ref.watch(driverForegroundServiceProvider),
    ref.watch(rideStatusOverlayServiceProvider),
    tokenRefreshService: ref.watch(tokenRefreshServiceProvider),
  );
});

class AuthNotifier extends StateNotifier<AuthState> {
  AuthNotifier(
    this._repository,
    this._storage,
    this._socket,
    this._foregroundService,
    this._overlayService, {
    TokenRefreshService? tokenRefreshService,
  }) : super(const AuthState.initial()) {
    _ready = checkAuthStatus();
    if (tokenRefreshService != null) {
      _sessionSubs.add(tokenRefreshService.sessionExpired.listen((_) => unawaited(handleSessionExpired())));
      _sessionSubs.add(tokenRefreshService.tokenRefreshed.listen(_onTokenRefreshed));
    }
  }

  final List<StreamSubscription<Object?>> _sessionSubs = [];

  /// Keeps the cached token (used by [hasApiSession]) in step with refreshes done anywhere in the app.
  void _onTokenRefreshed(String token) {
    if (mounted && state.isAuthenticated) state = state.copyWith(token: token);
  }

  /// The session could not be refreshed (refresh token expired or revoked): sign out locally, which also stops the
  /// background location service, so the router sends the driver to the login screen.
  Future<void> handleSessionExpired() async {
    if (!mounted || !state.isAuthenticated) return;
    await logout();
  }

  @override
  void dispose() {
    for (final sub in _sessionSubs) {
      sub.cancel();
    }
    super.dispose();
  }

  final AuthRepository _repository;
  final SecureStorageService _storage;
  final DriverSocketNotifier _socket;
  final DriverForegroundService _foregroundService;
  final RideStatusOverlayService _overlayService;

  /// Resolves once the initial secure-storage read in [checkAuthStatus] has
  /// settled `state.isAuthenticated` one way or the other. The router's
  /// redirect reads that flag synchronously (`ref.read`, not `watch`), so
  /// anything that navigates before this resolves — like a tapped
  /// notification's deep link — races the check and gets bounced to
  /// /login even though the driver has a valid saved session.
  late final Future<void> _ready;
  Future<void> get ready => _ready;

  Future<void> checkAuthStatus() async {
    final token = await _storage.getToken();
    final driverId = await _storage.getDriverId();
    final phone = await _storage.getPhone();
    if (token != null && driverId != null) {
      await SessionTimezone.restore(read: _storage.getTimezone);
      state = state.copyWith(
        isAuthenticated: true,
        driverId: driverId,
        phone: phone,
        token: token,
      );
      unawaited(_socket.connect(driverId));
      await loadProfile();
    }
  }

  Future<void> sendOtp(String mobile) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final result = await _repository.sendOtp(mobile);
      await _storage.savePhone(mobile);
      state = state.copyWith(
        isLoading: false,
        phone: mobile,
        maskedEmail: result.maskedEmail,
        otpFromServer: result.otp,
      );
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  /// The verify call in flight, shared by every caller until it settles: the OTP is single-use, so a second request
  /// for the same code would be refused even though the first one signed the driver in.
  final SingleFlight _verifyInFlight = SingleFlight();

  Future<void> verifyOtp(String mobile, String otp) =>
      _verifyInFlight.run(() => _verifyOtp(mobile, otp));

  Future<void> _verifyOtp(String mobile, String otp) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _repository.verifyOtp(mobile, otp);
      await SessionTimezone.record(response, save: _storage.saveTimezone);
      final token = (response['access_token'] ?? response['token'])?.toString();
      final refreshToken = response['refreshToken']?.toString();
      final driverId = _driverIdFrom(response);
      if (token != null) await _storage.saveToken(token);
      if (refreshToken != null) await _storage.saveRefreshToken(refreshToken);
      if (driverId != null) {
        await _storage.saveDriverId(driverId);
        unawaited(_socket.connect(driverId));
      }
      await _storage.savePhone(mobile);
      state = state.copyWith(
        isAuthenticated: true,
        isLoading: false,
        driverId: driverId,
        phone: mobile,
        token: token,
      );
      _seedUserFromSession(response, driverId);
      await loadProfile();
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  Future<void> sendEmailOtp(String email) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      await _repository.sendEmailOtp(email);
      state = state.copyWith(isLoading: false);
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  Future<void> verifyEmailOtp(String email, String otp) =>
      _verifyInFlight.run(() => _verifyEmailOtp(email, otp));

  Future<void> _verifyEmailOtp(String email, String otp) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _repository.verifyEmailOtp(email, otp);
      await SessionTimezone.record(response, save: _storage.saveTimezone);
      final token = (response['access_token'] ?? response['token'])?.toString();
      final refreshToken = response['refreshToken']?.toString();
      final driverId =
          _driverIdFrom(response);
      if (token != null) await _storage.saveToken(token);
      if (refreshToken != null) await _storage.saveRefreshToken(refreshToken);
      if (driverId != null) {
        await _storage.saveDriverId(driverId);
        unawaited(_socket.connect(driverId));
      }
      state = state.copyWith(
        isAuthenticated: true,
        isLoading: false,
        driverId: driverId,
        token: token,
      );
      _seedUserFromSession(response, driverId);
      await loadProfile();
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  Future<void> loginWithEmail(String email, String password) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _repository.signInWithEmail(email, password);
      await SessionTimezone.record(response, save: _storage.saveTimezone);
      final token = (response['access_token'] ?? response['token'])?.toString();
      final refreshToken = response['refreshToken']?.toString();
      final driverId =
          _driverIdFrom(response);
      if (token == null || driverId == null) {
        throw Exception('Email login response is incomplete.');
      }
      await _storage.saveToken(token);
      if (refreshToken != null) await _storage.saveRefreshToken(refreshToken);
      await _storage.saveDriverId(driverId);
      await _storage.savePhone('');
      unawaited(_socket.connect(driverId));
      state = state.copyWith(
        isAuthenticated: true,
        isLoading: false,
        driverId: driverId,
        phone: '',
        token: token,
      );
      _seedUserFromSession(response, driverId);
      await loadProfile();
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  Future<void> completeGoogleSignIn({
    required String firebaseIdToken,
    required String email,
  }) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _repository.signInWithGoogle(firebaseIdToken);
      await SessionTimezone.record(response, save: _storage.saveTimezone);
      final token = (response['access_token'] ?? response['token'])?.toString();
      final refreshToken = response['refreshToken']?.toString();
      final driverId =
          _driverIdFrom(response);
      if (token == null || driverId == null) {
        throw Exception('Google login response is incomplete.');
      }

      await _storage.saveToken(token);
      if (refreshToken != null) await _storage.saveRefreshToken(refreshToken);
      await _storage.saveDriverId(driverId);
      await _storage.savePhone('');
      unawaited(_socket.connect(driverId));
      state = state.copyWith(
        isAuthenticated: true,
        isLoading: false,
        driverId: driverId,
        phone: '',
        token: token,
      );
      _seedUserFromSession(response, driverId);
      await loadProfile();
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  /// The driver id of a sign-in response: the dispatch driver id, or else the account id (UAM uses the account id as the
  /// driver id, and leaves driver_id out when it does not classify the account as a driver).
  String? _driverIdFrom(Map<String, dynamic> response) {
    final id = (response['driver_id'] ?? response['driverId'] ?? response['userId'])?.toString().trim();
    return id == null || id.isEmpty ? null : id;
  }

  /// Shows what the sign-in itself returned (the name) at once, and keeps it if the profile lookup that follows fails or is
  /// empty, so the account section is never blank after a successful sign-in.
  void _seedUserFromSession(Map<String, dynamic> response, String? driverId) {
    final name = (response['fullName'] ?? response['name'] ?? response['username'])?.toString().trim();
    final hasName = name != null && name.isNotEmpty;
    if (driverId == null && !hasName) return;
    state = state.copyWith(
      user: DriverUser(id: driverId, name: hasName ? name : null, mobile: state.phone),
    );
  }

  Future<void> loadProfile() async {
    final driverId = state.driverId ?? await _storage.getDriverId();
    if (driverId == null) return;
    try {
      final data = await _repository.fetchProfile(driverId);
      final loaded = DriverUser.fromJson(data);
      final previous = state.user;
      final loadedName = loaded.name?.trim();
      state = state.copyWith(
        user: DriverUser(
          id: loaded.id ?? previous?.id,
          name: loadedName != null && loadedName.isNotEmpty ? loadedName : previous?.name,
          mobile: loaded.mobile ?? previous?.mobile,
          profileImageUrl: loaded.profileImageUrl ?? previous?.profileImageUrl,
          status: loaded.status,
          rejectionReason: loaded.rejectionReason,
          email: loaded.email ?? previous?.email,
          dateOfBirth: loaded.dateOfBirth ?? previous?.dateOfBirth,
        ),
      );
      // An email or Google sign-in knows no phone number: keep the profile's, so it shows and survives a restart.
      final mobile = loaded.mobile;
      if (mobile != null && (state.phone == null || state.phone!.trim().isEmpty)) {
        state = state.copyWith(phone: mobile);
        await _storage.savePhone(mobile);
      }
    } catch (_) {
      // Profile is useful but not required for auth; what the sign-in returned stays on screen.
    }
  }

  /// Re-fetches the driver profile so onboarding/KYC status reflects the
  /// latest admin decision. Used by the pending-approval screen's manual
  /// refresh and after an approval push notification arrives.
  Future<void> refreshOnboardingStatus() => loadProfile();

  Future<String?> uploadProfileImage({
    required Uint8List bytes,
    required String fileName,
  }) async {
    final driverId = state.driverId ?? await _storage.getDriverId();
    if (driverId == null) return null;
    final result = await _repository.uploadProfileImage(
      driverId: driverId,
      bytes: bytes,
      fileName: fileName,
    );
    final rawPath = (result['documentUrl'] ?? result['filePath'] ?? result['file_path'])?.toString();
    if (rawPath == null) return null;
    final url = rawPath.startsWith('http') ? rawPath : '${AppConfig.bookingOrigin}$rawPath';
    final prev = state.user;
    state = state.copyWith(
      user: (prev ?? const DriverUser()).copyWith(profileImageUrl: url),
    );
    return url;
  }

  Future<void> updateProfile({required String name, String? phone, String? dateOfBirth}) async {
    final driverId = state.driverId ?? await _storage.getDriverId();
    if (driverId == null) return;
    await _repository.updateProfile(driverId, {
      'name': name,
      if (phone != null) 'mobile': phone,
      if (dateOfBirth != null) 'dateOfBirth': dateOfBirth,
    });
    final prev = state.user ?? DriverUser(id: driverId);
    state = state.copyWith(
      user: prev.copyWith(id: prev.id ?? driverId, name: name, mobile: phone, dateOfBirth: dateOfBirth),
    );
  }

  /// Registration has no separate OTP-verification step. If the backend's
  /// registration response includes a real session token, this establishes
  /// the driver's session the same way [verifyOtp]/[verifyEmailOtp] do. It
  /// must NOT claim `isAuthenticated: true` on driverId alone — every other
  /// API call (document upload, profile fetch) requires a Bearer token via
  /// the dio interceptor, and marking the driver "logged in" without one
  /// just lets the router into protected screens that then 401 on every
  /// request. Without a token, the driver stays unauthenticated and reaches
  /// their pending application by logging in normally from `/login`.
  Future<Map<String, dynamic>> register(Map<String, dynamic> data) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _repository.registerDriver(data);
      final token = (response['access_token'] ?? response['token'])?.toString();
      final refreshToken = response['refreshToken']?.toString();
      final driverId = _driverIdFrom(response);
      if (driverId != null) await _storage.saveDriverId(driverId);
      if (token != null) {
        await _storage.saveToken(token);
        if (refreshToken != null) await _storage.saveRefreshToken(refreshToken);
        unawaited(_socket.connect(driverId ?? state.driverId ?? ''));
      }
      state = state.copyWith(
        isAuthenticated: token != null ? true : state.isAuthenticated,
        isLoading: false,
        driverId: driverId ?? state.driverId,
        token: token ?? state.token,
      );
      if (token != null) await loadProfile();
      return response;
    } catch (error) {
      state = state.copyWith(isLoading: false, error: _message(error));
      rethrow;
    }
  }

  /// Whether the current session has both a driverId and a real Bearer
  /// token — i.e. authenticated API calls (document upload, profile fetch)
  /// will actually succeed, not just local/router-level "isAuthenticated".
  bool get hasApiSession => state.driverId != null && state.token != null;

  Future<void> logout() async {
    _socket.disconnect();
    try {
      await _foregroundService.stop();
      await _overlayService.hide();
    } catch (_) {
      // Non-fatal — must not block clearing the session below.
    }
    try {
      await GoogleSignIn().signOut();
    } catch (_) {
      // Complete local logout if Google Play services are unavailable.
    }
    await FirebaseAuth.instance.signOut();
    await _storage.clearAll();
    AppTimezone.instance.reset(); // display timezone belongs to the signed-in user
    state = const AuthState.initial();
  }

  String _message(Object error) {
    final text = error.toString();
    if (text.startsWith('Exception: ')) {
      return text.substring('Exception: '.length);
    }
    return text.startsWith('DioException') ? 'Unable to reach rider server.' : text;
  }
}
