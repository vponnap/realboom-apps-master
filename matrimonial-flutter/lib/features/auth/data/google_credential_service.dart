import 'package:firebase_auth/firebase_auth.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/foundation.dart' show debugPrint, kIsWeb;
import 'package:flutter/services.dart' show PlatformException;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../core/config/app_config.dart';
import '../domain/auth_models.dart';

final googleCredentialServiceProvider = Provider<GoogleCredentialService>(
  (ref) => FirebaseGoogleCredentialService(),
);

/// Produces the token Rider_UAM's Google login verifies: a **Firebase** ID
/// token for a Google account. (UAM runs `FirebaseAuth.verifyIdToken`, so a
/// bare Google ID token would be refused.) An interface so the controller can
/// be tested without Firebase or a platform channel.
abstract class GoogleCredentialService {
  /// Shows the Google account chooser and returns a fresh Firebase ID token.
  /// Throws [GoogleSignInException] — never a platform exception.
  Future<String> obtainFirebaseIdToken();

  /// Drops the Google/Firebase sign-in held on this device. UAM owns the
  /// session; this only stops the next sign-in from silently reusing the
  /// previous Google account.
  Future<void> signOut();
}

/// Same chain as Rider_CustomerApp's login screen: google_sign_in -> Firebase
/// credential -> Firebase user ID token (web uses the Firebase popup).
class FirebaseGoogleCredentialService implements GoogleCredentialService {
  @override
  Future<String> obtainFirebaseIdToken() async {
    try {
      if (Firebase.apps.isEmpty) {
        // main() swallows a failed Firebase.initializeApp, so this is the
        // "no Firebase project / missing config for this build" case.
        throw const GoogleSignInException(GoogleSignInFailure.notConfigured);
      }

      UserCredential credential;
      if (kIsWeb) {
        final provider = GoogleAuthProvider()
          ..setCustomParameters(const {'prompt': 'select_account'});
        credential = await FirebaseAuth.instance.signInWithPopup(provider);
      } else {
        final googleSignIn = GoogleSignIn(
          serverClientId: AppConfig.googleWebClientId.isEmpty
              ? null
              : AppConfig.googleWebClientId,
        );
        // Clear the cached Google session so the account chooser is shown.
        await googleSignIn.signOut();
        final googleUser = await googleSignIn.signIn();
        if (googleUser == null) {
          throw const GoogleSignInException(GoogleSignInFailure.cancelled);
        }
        final googleAuth = await googleUser.authentication;
        credential = await FirebaseAuth.instance.signInWithCredential(
          GoogleAuthProvider.credential(
            accessToken: googleAuth.accessToken,
            idToken: googleAuth.idToken,
          ),
        );
      }

      final idToken = await credential.user?.getIdToken(true);
      if (idToken == null || credential.user?.email == null) {
        throw const GoogleSignInException(GoogleSignInFailure.failed);
      }
      return idToken;
    } on GoogleSignInException {
      rethrow;
    } on FirebaseAuthException catch (e) {
      debugPrint('Google sign-in: Firebase error ${e.code}: ${e.message}');
      throw GoogleSignInException(_fromFirebaseCode(e.code));
    } on PlatformException catch (e) {
      debugPrint('Google sign-in: platform error ${e.code}: ${e.message}');
      throw GoogleSignInException(_fromPlatformException(e));
    }
  }

  @override
  Future<void> signOut() async {
    try {
      if (!kIsWeb) await GoogleSignIn().signOut();
      if (Firebase.apps.isNotEmpty) await FirebaseAuth.instance.signOut();
    } catch (_) {
      // Best effort: the app sign-out must complete even if Google is unreachable.
    }
  }

  static GoogleSignInFailure _fromFirebaseCode(String code) => switch (code) {
    'popup-closed-by-user' ||
    'cancelled-popup-request' ||
    'web-context-canceled' => GoogleSignInFailure.cancelled,
    'network-request-failed' => GoogleSignInFailure.network,
    _ => GoogleSignInFailure.failed,
  };

  static GoogleSignInFailure _fromPlatformException(PlatformException e) {
    switch (e.code) {
      case 'sign_in_canceled':
        return GoogleSignInFailure.cancelled;
      case 'network_error':
        return GoogleSignInFailure.network;
      case 'sign_in_failed':
        // "10:" is Google's DEVELOPER_ERROR: the build's package name / SHA-1
        // is not registered for this OAuth client (the customer app maps the
        // same case to a configuration message).
        return e.message?.contains('10:') == true
            ? GoogleSignInFailure.notConfigured
            : GoogleSignInFailure.failed;
      default:
        return GoogleSignInFailure.failed;
    }
  }
}
