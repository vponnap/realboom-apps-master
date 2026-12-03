import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/api_exception.dart';
import 'package:pasupu_kunkuma_matrimony/core/network/dio_client.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/data/auth_repository.dart';
import 'package:pasupu_kunkuma_matrimony/features/auth/domain/auth_models.dart';

import 'support/fake_http.dart';

Map<String, Object?> _ok(Object? payload) => {
  'success': true,
  'message': 'Success',
  'responseObject': payload,
};

void main() {
  test('sendOtp posts the envelope with the CUSTOMER user type', () async {
    final adapter = FakeAdapter(
      (_) => (200, _ok({'maskedPhone': '******4321', 'expiresInMinutes': 5})),
    );
    final sent = await AuthRepository(fakeDio(adapter))
        .sendOtp(SignInChannel.phone, '9876543210');

    expect(sent.maskedDestination, '******4321');
    expect(sent.expiresInMinutes, 5);
    final request = adapter.requests.single;
    expect(request.path, '/identity/auth/phone/send-otp');
    expect(request.body, {
      'requestObject': {'phone': '9876543210', 'userType': 'CUSTOMER'},
    });
  });

  test('email OTP uses the email endpoints and field', () async {
    final adapter = FakeAdapter((request) {
      return request.path.endsWith('send-otp')
          ? (200, _ok({'maskedEmail': 'as***@example.com'}))
          : (200, _ok({'token': 'jwt', 'refreshToken': 'r'}));
    });
    final repository = AuthRepository(fakeDio(adapter));

    final sent = await repository.sendOtp(
      SignInChannel.email,
      'asha@example.com',
    );
    final result = await repository.verifyOtp(
      channel: SignInChannel.email,
      destination: 'asha@example.com',
      otp: '123456',
    );

    expect(sent.maskedDestination, 'as***@example.com');
    expect(result.session!.accessToken, 'jwt');
    expect(adapter.requests.map((r) => r.path), [
      '/identity/auth/email/send-otp',
      '/identity/auth/email/verify-otp',
    ]);
    expect(adapter.requests.first.body, {
      'requestObject': {'email': 'asha@example.com', 'userType': 'CUSTOMER'},
    });
  });

  test('verifyOtp returns the session, reading any token alias', () async {
    final adapter = FakeAdapter(
      (_) => (
        200,
        _ok({
          'access_token': 'jwt-1',
          'refreshToken': 'refresh-1',
          'userId': 'u1',
        }),
      ),
    );
    final result = await AuthRepository(fakeDio(adapter)).verifyOtp(
      channel: SignInChannel.phone,
      destination: '9876543210',
      otp: '123456',
    );

    expect(result.mfaRequired, isFalse);
    expect(result.session!.accessToken, 'jwt-1');
    expect(result.session!.refreshToken, 'refresh-1');
    final body = adapter.requests.single.body as Map;
    expect((body['requestObject'] as Map).containsKey('totpCode'), isFalse);
  });

  test('verifyOtp surfaces an MFA challenge and resubmits totpCode', () async {
    final adapter = FakeAdapter(
      (request) => (
        200,
        _ok(
          ((request.body as Map)['requestObject'] as Map).containsKey(
                'totpCode',
              )
              ? {'token': 'jwt', 'refreshToken': 'r'}
              : {'mfaRequired': true, 'mfaType': 'TOTP'},
        ),
      ),
    );
    final repository = AuthRepository(fakeDio(adapter));

    final challenge = await repository.verifyOtp(
      channel: SignInChannel.phone,
      destination: '9876543210',
      otp: '123456',
    );
    expect(challenge.mfaRequired, isTrue);
    expect(challenge.session, isNull);

    final signedIn = await repository.verifyOtp(
      channel: SignInChannel.phone,
      destination: '9876543210',
      otp: '123456',
      totpCode: ' 654321 ',
    );
    expect(signedIn.session!.accessToken, 'jwt');
    final body = adapter.requests.last.body as Map;
    expect((body['requestObject'] as Map)['totpCode'], '654321');
  });

  test('a 403 from UAM keeps its message and status for the screen', () async {
    final adapter = FakeAdapter(
      (_) => (
        403,
        {
          'success': false,
          'message': 'No access to this application',
          'errorCode': 'APPLICATION_ACCESS_DENIED',
        },
      ),
    );
    await expectLater(
      AuthRepository(fakeDio(adapter)).verifyOtp(
        channel: SignInChannel.phone,
        destination: '9876543210',
        otp: '123456',
      ),
      throwsA(
        isA<ApiException>()
            .having((e) => e.status, 'status', 403)
            .having(
              (e) => e.message,
              'message',
              'No access to this application',
            ),
      ),
    );
  });

  test('a success answer with no token is not treated as a session', () async {
    final adapter = FakeAdapter((_) => (200, _ok({'userId': 'u1'})));
    await expectLater(
      AuthRepository(fakeDio(adapter)).verifyOtp(
        channel: SignInChannel.phone,
        destination: '9876543210',
        otp: '123456',
      ),
      throwsA(isA<ApiException>()),
    );
  });

  test('logout sends the Bearer access token', () async {
    final adapter = FakeAdapter((_) => (200, _ok({})));
    await AuthRepository(fakeDio(adapter)).logout('jwt-1');

    final request = adapter.requests.single;
    expect(request.path, '/identity/auth/logout');
    expect(request.headers['Authorization'], 'Bearer jwt-1');
  });

  group('Google sign-in', () {
    test('posts the Firebase idToken to the unified login envelope', () async {
      final adapter = FakeAdapter(
        (_) => (200, _ok({'token': 'jwt-g', 'refreshToken': 'refresh-g'})),
      );
      final result = await AuthRepository(fakeDio(adapter))
          .signInWithGoogle(idToken: 'firebase-id-token');

      expect(result.session!.accessToken, 'jwt-g');
      final request = adapter.requests.single;
      expect(request.path, '/identity/auth/login');
      expect(request.body, {
        'requestObject': {
          'idToken': 'firebase-id-token',
          'userType': 'CUSTOMER',
        },
      });
    });

    test(
      'MFA challenge is returned, then the same token resubmits with totpCode',
      () async {
        final adapter = FakeAdapter(
          (request) => (
            200,
            _ok(
              ((request.body as Map)['requestObject'] as Map).containsKey(
                    'totpCode',
                  )
                  ? {'token': 'jwt-g', 'refreshToken': 'r'}
                  : {'mfaRequired': true},
            ),
          ),
        );
        final repository = AuthRepository(fakeDio(adapter));

        final challenge = await repository.signInWithGoogle(idToken: 't');
        expect(challenge.mfaRequired, isTrue);

        final signedIn = await repository.signInWithGoogle(
          idToken: 't',
          totpCode: ' 123456 ',
        );
        expect(signedIn.session!.accessToken, 'jwt-g');
        final body = adapter.requests.last.body as Map;
        expect((body['requestObject'] as Map)['totpCode'], '123456');
      },
    );

    test('a UAM 403 (no PASUPU_KUMKUMA_MATRIMONY_APP access) surfaces with its status', () async {
      final adapter = FakeAdapter(
        (_) => (
          403,
          {
            'success': false,
            'message': 'You do not have access to this application',
          },
        ),
      );
      await expectLater(
        AuthRepository(fakeDio(adapter)).signInWithGoogle(idToken: 't'),
        throwsA(isA<ApiException>().having((e) => e.status, 'status', 403)),
      );
    });

    test('every UAM call carries X-Application-Code: PASUPU_KUMKUMA_MATRIMONY_APP', () {
      expect(createUamDio().options.headers['X-Application-Code'], 'PASUPU_KUMKUMA_MATRIMONY_APP');
    });
  });
}
