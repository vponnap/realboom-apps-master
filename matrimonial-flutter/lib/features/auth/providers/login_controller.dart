import 'dart:async';

import 'package:flutter/foundation.dart' show debugPrint;
import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/notifications/fcm_token_service.dart';
import '../../../core/storage/secure_storage.dart';
import '../../../core/timezone/session_timezone.dart';
import '../data/auth_repository.dart';
import '../data/google_credential_service.dart';
import '../domain/auth_models.dart';
import 'auth_session_provider.dart';

part 'login_controller.g.dart';

class LoginFormState {
  const LoginFormState({
    this.loading = false,
    this.needsTotp = false,
    this.errorMessage,
    this.maskedDestination,
    this.googleLoading = false,
    this.googleFailure,
    this.googleMfaPending = false,
  });

  final bool loading;

  /// Set when UAM answers an MFA challenge: the OTP was right, but the account
  /// has an authenticator enrolled — the screen reveals a code field and
  /// resubmits the same OTP together with it.
  final bool needsTotp;
  final String? errorMessage;
  final String? maskedDestination;

  /// A Google sign-in is in flight (Google chooser, Firebase or UAM).
  final bool googleLoading;

  /// Why the last Google sign-in failed; the screen turns it into a localized
  /// message. Null while nothing has failed.
  final GoogleSignInFailure? googleFailure;

  /// Google sign-in reached UAM's MFA challenge: the screen asks for the
  /// authenticator code and calls [LoginController.submitGoogleTotp].
  final bool googleMfaPending;

  LoginFormState copyWith({
    bool? loading,
    bool? needsTotp,
    String? errorMessage,
    String? maskedDestination,
    bool? googleLoading,
    GoogleSignInFailure? googleFailure,
    bool? googleMfaPending,
    bool clearError = false,
    bool clearGoogleFailure = false,
  }) {
    return LoginFormState(
      loading: loading ?? this.loading,
      needsTotp: needsTotp ?? this.needsTotp,
      errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
      maskedDestination: maskedDestination ?? this.maskedDestination,
      googleLoading: googleLoading ?? this.googleLoading,
      googleFailure: clearGoogleFailure
          ? null
          : (googleFailure ?? this.googleFailure),
      googleMfaPending: googleMfaPending ?? this.googleMfaPending,
    );
  }
}

/// One-time-code sign-in over a mobile number (10-digit Indian number) or an
/// email address, and Google sign-in. All of them end the same way: UAM's
/// access + refresh tokens are saved and the session provider flips.
@riverpod
class LoginController extends _$LoginController {
  /// The Firebase ID token held while the authenticator code is collected, so
  /// the MFA resubmit reuses it instead of showing the Google chooser again.
  /// (Firebase ID tokens live an hour.)
  String? _pendingGoogleIdToken;

  @override
  LoginFormState build() => const LoginFormState();

  /// Returns true when the code was sent.
  Future<bool> sendOtp(SignInChannel channel, String destination) async {
    state = state.copyWith(loading: true, clearError: true);
    try {
      final sent = await ref
          .read(authRepositoryProvider)
          .sendOtp(channel, destination);
      if (ref.mounted) {
        state = state.copyWith(
          loading: false,
          maskedDestination: sent.maskedDestination,
        );
      }
      return true;
    } on ApiException catch (e) {
      if (ref.mounted) {
        state = state.copyWith(loading: false, errorMessage: e.message);
      }
      return false;
    }
  }

  /// Returns true once signed in. A false return with [LoginFormState.needsTotp]
  /// set is not a failure: the screen should ask for the authenticator code.
  Future<bool> verifyOtp({
    required SignInChannel channel,
    required String destination,
    required String otp,
    String? totpCode,
  }) async {
    state = state.copyWith(loading: true, clearError: true);
    try {
      final result = await ref
          .read(authRepositoryProvider)
          .verifyOtp(
            channel: channel,
            destination: destination,
            otp: otp,
            totpCode: totpCode,
          );
      final UamSession? session = result.session;
      if (result.mfaRequired || session == null) {
        if (ref.mounted) {
          state = state.copyWith(loading: false, needsTotp: true);
        }
        return false;
      }
      await _completeSession(session);
      return true;
    } on ApiException catch (e) {
      if (ref.mounted) {
        state = state.copyWith(loading: false, errorMessage: e.message);
      }
      return false;
    }
  }

  /// Google sign-in: Google account chooser -> Firebase ID token -> UAM.
  /// Returns true once signed in. A false return is either a failure
  /// ([LoginFormState.googleFailure] is set) or UAM's MFA challenge
  /// ([LoginFormState.googleMfaPending] is set).
  Future<bool> signInWithGoogle() async {
    state = state.copyWith(
      googleLoading: true,
      googleMfaPending: false,
      clearGoogleFailure: true,
      clearError: true,
    );
    try {
      final idToken = await ref
          .read(googleCredentialServiceProvider)
          .obtainFirebaseIdToken();
      return await _exchangeGoogleToken(idToken, totpCode: null);
    } on GoogleSignInException catch (e) {
      _failGoogle(e.failure);
      return false;
    }
  }

  /// Completes a Google sign-in that stopped at UAM's MFA challenge.
  Future<bool> submitGoogleTotp(String totpCode) async {
    final idToken = _pendingGoogleIdToken;
    if (idToken == null) {
      _failGoogle(GoogleSignInFailure.failed);
      return false;
    }
    state = state.copyWith(googleLoading: true, clearGoogleFailure: true);
    return _exchangeGoogleToken(idToken, totpCode: totpCode);
  }

  Future<bool> _exchangeGoogleToken(
    String idToken, {
    required String? totpCode,
  }) async {
    try {
      final result = await ref
          .read(authRepositoryProvider)
          .signInWithGoogle(idToken: idToken, totpCode: totpCode);
      final session = result.session;
      if (result.mfaRequired || session == null) {
        _pendingGoogleIdToken = idToken;
        if (ref.mounted) {
          state = state.copyWith(googleLoading: false, googleMfaPending: true);
        }
        return false;
      }
      _pendingGoogleIdToken = null;
      await _completeSession(session);
      return true;
    } on ApiException catch (e) {
      debugPrint('Google sign-in: UAM rejected token (${e.status}): ${e.message}');
      // A refused authenticator code is the person's to retry; anything else
      // ends this attempt.
      if (totpCode != null && e.status != 403) {
        if (ref.mounted) {
          state = state.copyWith(googleLoading: false, errorMessage: e.message);
        }
        return false;
      }
      _pendingGoogleIdToken = null;
      _failGoogle(
        e.isNetworkError
            ? GoogleSignInFailure.network
            : e.status == 403
            ? GoogleSignInFailure.noAccess
            : GoogleSignInFailure.failed,
      );
      return false;
    }
  }

  void _failGoogle(GoogleSignInFailure failure) {
    if (!ref.mounted) return;
    state = state.copyWith(
      googleLoading: false,
      googleMfaPending: false,
      googleFailure: failure,
    );
  }

  Future<void> _completeSession(UamSession session) async {
    final storage = ref.read(secureStorageProvider);
    await storage.saveSession(
      token: session.accessToken,
      refreshToken: session.refreshToken,
    );
    await SessionTimezone.record(
      <String, dynamic>{'timezone': session.timezone},
      save: storage.saveTimezone,
    );
    // The session now exists, so a leftover registration handle is moot.
    await storage.clearPendingSubmission();
    ref.read(authSessionProvider.notifier).markAuthenticated();
    unawaited(ref.read(fcmTokenServiceProvider).registerToken());
  }

  void reset() {
    _pendingGoogleIdToken = null;
    state = const LoginFormState();
  }
}
