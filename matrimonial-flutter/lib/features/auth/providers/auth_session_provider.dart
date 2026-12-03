import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/network/dio_client.dart';
import '../../../core/notifications/fcm_token_service.dart';
import '../../../core/storage/secure_storage.dart';
import '../data/auth_repository.dart';
import '../data/google_credential_service.dart';
import '../../../core/timezone/app_date_time.dart';
import '../../../core/timezone/session_timezone.dart';

part 'auth_session_provider.g.dart';

/// Drives the router's auth redirect guard. Kept deliberately minimal
/// (just "do we have a token") — form-level concerns (MFA prompts, field
/// errors) live in their own screen controllers, not here.
@riverpod
class AuthSession extends _$AuthSession {
  @override
  FutureOr<bool> build() async {
    ref.listen(unauthorizedEventProvider, (previous, next) {
      if (previous != next) state = const AsyncData(false);
    });
    final storage = ref.read(secureStorageProvider);
    final signedIn = await storage.hasToken();
    if (signedIn) {
      await SessionTimezone.restore(read: storage.getTimezone);
    }
    return signedIn;
  }

  void markAuthenticated() {
    state = const AsyncData(true);
  }

  Future<void> logoutLocally() async {
    final storage = ref.read(secureStorageProvider);
    // Best-effort while the JWT is still valid — the unregister call needs
    // Authorization, so this must happen before clearing storage below.
    await ref.read(fcmTokenServiceProvider).unregisterToken();

    // Also best-effort: revoke the session server-side (UAM), so the refresh
    // token this device was holding can't be redeemed after sign-out. UAM
    // identifies the user by the Bearer access token. A failure here must not
    // block the local sign-out the user asked for.
    final accessToken = await storage.getToken();
    if (accessToken != null) {
      try {
        await ref.read(authRepositoryProvider).logout(accessToken);
      } catch (_) {
        // Offline sign-out is still a sign-out.
      }
    }

    // Forget the Google/Firebase sign-in too, so the next Google sign-in shows
    // the account chooser instead of silently reusing this account.
    await ref.read(googleCredentialServiceProvider).signOut();

    // Not clearAll: the saved language is a device preference, not part of
    // the session, and losing it reset the app to English on every logout.
    await storage.clearSession();
    AppTimezone.instance.reset(); // display timezone belongs to the signed-in user
    state = const AsyncData(false);
  }
}
