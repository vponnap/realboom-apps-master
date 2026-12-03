import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../core/network/token_refresh_service.dart';
import '../../../core/socket/socket_service.dart';
import '../../../core/storage/secure_storage.dart';
import '../../../core/storage/session_reset.dart';
import '../data/auth_repository.dart';
import '../domain/auth_model.dart';
import '../../../core/timezone/app_date_time.dart';
import '../../../core/timezone/session_timezone.dart';

final authStateProvider =
    StateNotifierProvider<AuthNotifier, AuthState>((ref) {
  final authRepository = ref.watch(authRepositoryProvider);
  final secureStorage = ref.watch(secureStorageProvider);
  final socketService = ref.watch(socketServiceProvider);
  return AuthNotifier(
    authRepository,
    secureStorage,
    socketService,
    sessionExpired: ref.watch(tokenRefreshServiceProvider).sessionExpired,
  );
});

class AuthNotifier extends StateNotifier<AuthState> {
  final AuthRepository _authRepository;
  final SecureStorageService _secureStorage;
  final SocketService _socketService;
  StreamSubscription<void>? _sessionExpiredSub;

  AuthNotifier(
    this._authRepository,
    this._secureStorage,
    this._socketService, {
    Stream<void>? sessionExpired,
  }) : super(const AuthState.initial()) {
    _sessionExpiredSub = sessionExpired?.listen((_) => onSessionExpired());
    checkAuthStatus();
  }

  /// The refresh token was refused (the stored session is already cleared):
  /// drop to the logged-out state so the router sends the user to sign in.
  void onSessionExpired() {
    if (!mounted) return;
    _socketService.disconnect();
    AppTimezone.instance.reset();
    state = const AuthState.initial();
  }

  @override
  void dispose() {
    _sessionExpiredSub?.cancel();
    super.dispose();
  }

  String _errorMessage(Object error) {
    return error.toString().replaceFirst(RegExp(r'^Exception: '), '');
  }

  Future<void> checkAuthStatus() async {
    final token = await _secureStorage.getToken();
    if (token != null) {
      state = state.copyWith(isAuthenticated: true);
      await SessionTimezone.restore(read: _secureStorage.getTimezone);
    }

    final userId = await _secureStorage.getUserId();
    if (userId != null) {
      unawaited(_socketService.connect(userId));
    }
  }

  Future<void> sendOtp(String phone) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final maskedEmail = await _authRepository.sendOtp(phone);
      state = state.copyWith(isLoading: false, maskedEmail: maskedEmail);
    } catch (e) {
      state = state.copyWith(isLoading: false, error: _errorMessage(e));
      rethrow;
    }
  }

  Future<void> verifyOtp(String phone, String otp) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _authRepository.verifyOtp(phone, otp);
      await SessionTimezone.record(response, save: _secureStorage.saveTimezone);

      final token = response['token'] as String?;
      final refreshToken = response['refreshToken'] as String?;
      final userId = response['userId'] as String?;

      if (token != null) {
        await _secureStorage.saveToken(token);
      }
      if (refreshToken != null) {
        await _secureStorage.saveRefreshToken(refreshToken);
      }
      if (userId != null) {
        await _secureStorage.saveUserId(userId);
        unawaited(_socketService.connect(userId));
      }
      await _secureStorage.savePhone(phone);

      state = state.copyWith(isAuthenticated: true, isLoading: false);
    } catch (e) {
      state = state.copyWith(isLoading: false, error: _errorMessage(e));
      rethrow;
    }
  }

  Future<void> sendEmailOtp(String email) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final maskedEmail = await _authRepository.sendEmailOtp(email);
      state = state.copyWith(isLoading: false, maskedEmail: maskedEmail);
    } catch (e) {
      state = state.copyWith(isLoading: false, error: _errorMessage(e));
      rethrow;
    }
  }

  Future<void> verifyEmailOtp(String email, String otp) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response = await _authRepository.verifyEmailOtp(email, otp);
      await SessionTimezone.record(response, save: _secureStorage.saveTimezone);
      final token = response['token'] as String?;
      final refreshToken = response['refreshToken'] as String?;
      final userId = response['userId'] as String?;
      if (token == null || userId == null) {
        throw Exception('Email login response is incomplete.');
      }
      await _secureStorage.saveToken(token);
      if (refreshToken != null) {
        await _secureStorage.saveRefreshToken(refreshToken);
      }
      await _secureStorage.saveUserId(userId);
      await _secureStorage.savePhone('');
      unawaited(_socketService.connect(userId));
      state = state.copyWith(isAuthenticated: true, isLoading: false);
    } catch (e) {
      state = state.copyWith(isLoading: false, error: _errorMessage(e));
      rethrow;
    }
  }

  Future<void> completeGoogleSignIn({
    required String firebaseIdToken,
    required String email,
  }) async {
    state = state.copyWith(isLoading: true, clearError: true);
    try {
      final response =
          await _authRepository.signInWithGoogle(firebaseIdToken);
      await SessionTimezone.record(response, save: _secureStorage.saveTimezone);
      final token = response['token'] as String?;
      final refreshToken = response['refreshToken'] as String?;
      final userId = response['userId'] as String?;

      if (token == null || userId == null) {
        throw Exception('Google login response is incomplete.');
      }

      await _secureStorage.saveToken(token);
      if (refreshToken != null) {
        await _secureStorage.saveRefreshToken(refreshToken);
      }
      await _secureStorage.saveUserId(userId);
      await _secureStorage.savePhone('');
      unawaited(_socketService.connect(userId));
      state = state.copyWith(isAuthenticated: true, isLoading: false);
    } catch (e) {
      state = state.copyWith(isLoading: false, error: _errorMessage(e));
      rethrow;
    }
  }

  Future<void> logout() async {
    _socketService.disconnect();
    try {
      await GoogleSignIn().signOut();
    } catch (_) {
      // Complete app logout even when the Google service is unavailable.
    }
    await FirebaseAuth.instance.signOut();
    await _secureStorage.clearAll();
    AppTimezone.instance.reset(); // display timezone belongs to the signed-in user
    await SessionResetHooks.runAll(); // booking draft, recent and saved places (contract 9.14)
    state = const AuthState.initial();
  }
}
