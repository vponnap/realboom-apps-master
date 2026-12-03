import 'package:firebase_core/firebase_core.dart' show FirebaseOptions;
import 'package:flutter/foundation.dart'
    show defaultTargetPlatform, kIsWeb, TargetPlatform;

class DefaultFirebaseOptions {
  static FirebaseOptions get currentPlatform {
    if (kIsWeb) return web;
    return switch (defaultTargetPlatform) {
      TargetPlatform.android => android,
      TargetPlatform.iOS => throw UnsupportedError(
          'iOS not configured — add GoogleService-Info.plist and run flutterfire configure',
        ),
      _ => throw UnsupportedError('Unsupported platform'),
    };
  }

  static const FirebaseOptions web = FirebaseOptions(
    apiKey: 'AIzaSyBwOLyYBoJi56Bs5DLGDCEfHvAZT1A0g7g',
    appId: '1:60866980833:web:6edbec16107824d62680a0',
    messagingSenderId: '60866980833',
    projectId: 'gateway-2a04c',
    authDomain: 'gateway-2a04c.firebaseapp.com',
    storageBucket: 'gateway-2a04c.firebasestorage.app',
    measurementId: 'G-DT4WKF54NP',
  );

  static const FirebaseOptions android = FirebaseOptions(
    apiKey: 'AIzaSyAJXQQGFJoT_T6gbo-jlCyIJdwH5lXQASk',
    appId: '1:60866980833:android:c35ce1fe846ef3012680a0',
    messagingSenderId: '60866980833',
    projectId: 'gateway-2a04c',
    storageBucket: 'gateway-2a04c.firebasestorage.app',
  );
}
