import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:food_delivery_customer/core/api/app_providers.dart';
import 'package:food_delivery_customer/core/network/api_client.dart';
import 'package:food_delivery_customer/core/storage/token_storage.dart';
import 'package:food_delivery_customer/features/auth/data/auth_repository.dart';
import 'package:food_delivery_customer/features/profile/presentation/profile_screen.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('logout clears local credentials when the server is unreachable', () async {
    FlutterSecureStorage.setMockInitialValues({});
    final tokens = TokenStorage();
    final api = ApiClient(tokens);
    api.dio.interceptors.add(InterceptorsWrapper(
      onRequest: (request, handler) => handler.reject(DioException(
        requestOptions: request,
        type: DioExceptionType.connectionError,
      )),
    ));
    await tokens.save('access', 'refresh', customerId: 'customer');
    await AuthRepository(api, tokens).logout();
    expect(await tokens.readAccessToken(), isNull);
    expect(await tokens.readRefreshToken(), isNull);
    expect(await tokens.readCustomerId(), isNull);
    api.dio.close();
    tokens.dispose();
  });

  testWidgets('profile failure keeps logout and retry accessible', (tester) async {
    await tester.pumpWidget(ProviderScope(
      overrides: [
        profileProvider.overrideWith((ref) => Future.error(Exception('offline'))),
      ],
      child: const MaterialApp(home: ProfileScreen()),
    ));
    await tester.pumpAndSettle();
    expect(find.text('Logout'), findsOneWidget);
    expect(find.text('Try again'), findsOneWidget);
    await tester.tap(find.text('Logout'));
    await tester.pumpAndSettle();
    expect(find.text('Logout?'), findsOneWidget);
  });
}
