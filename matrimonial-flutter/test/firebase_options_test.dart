import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/firebase_options.dart';

void main() {
  test(
    'web and Android use the same Firebase project, so UAM accepts both',
    () {
      expect(DefaultFirebaseOptions.web.projectId, 'gateway-2a04c');
      expect(
        DefaultFirebaseOptions.web.projectId,
        DefaultFirebaseOptions.android.projectId,
      );
    },
  );

  test('the web config is complete enough for Firebase Auth popups', () {
    final web = DefaultFirebaseOptions.web;
    expect(web.apiKey, isNotEmpty);
    expect(web.appId, contains(':web:'));
    expect(web.authDomain, 'gateway-2a04c.firebaseapp.com');
  });
}
