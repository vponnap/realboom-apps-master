import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/domain/auth_models.dart';

void main() {
  const base = <String, dynamic>{'token': 'jwt', 'refreshToken': 'r', 'userId': 'u1'};

  test('UamSession carries the optional timezone of a UAM sign-in/refresh response', () {
    final session = UamSession.tryParse({...base, 'timezone': 'Asia/Kolkata', 'organizationTimeZone': 'UTC'});
    expect(session?.timezone, 'Asia/Kolkata');
    expect(session?.accessToken, 'jwt');
    expect(session?.userId, 'u1');
  });

  test('absent or null timezone parses as null and the rest of the session is unchanged', () {
    expect(UamSession.tryParse(base)?.timezone, isNull);
    final session = UamSession.tryParse({...base, 'timezone': null});
    expect(session?.timezone, isNull);
    expect(session?.refreshToken, 'r');
  });
}
