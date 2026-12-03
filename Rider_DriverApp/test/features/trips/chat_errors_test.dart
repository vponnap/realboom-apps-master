import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/dio_client.dart';
import 'package:rider_driverapp/core/storage/secure_storage.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/trips/presentation/screens/chat_screen.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_strings.dart';

/// GET chat answers an empty list; every POST answers [postStatus].
class _ChatAdapter implements HttpClientAdapter {
  _ChatAdapter({this.postStatus = 200});

  final int postStatus;
  final List<String> posts = [];

  @override
  Future<ResponseBody> fetch(RequestOptions options, Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    if (options.method == 'POST') {
      posts.add(options.path);
      return ResponseBody.fromString(jsonEncode({'status': false}), postStatus, headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      });
    }
    return ResponseBody.fromString(jsonEncode([]), 200, headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    });
  }

  @override
  void close({bool force = false}) {}
}

class _FakeStorage extends Fake implements SecureStorageService {
  _FakeStorage({this.driverId, this.token});

  final String? driverId;
  final String? token;

  @override
  Future<String?> getDriverId() async => driverId;

  @override
  Future<String?> getToken() async => token;
}

Future<_ChatAdapter> _pump(WidgetTester tester, {String? driverId, int postStatus = 200}) async {
  final adapter = _ChatAdapter(postStatus: postStatus);
  final dio = Dio(BaseOptions(baseUrl: 'https://gateway.example/api'))..httpClientAdapter = adapter;
  await tester.pumpWidget(ProviderScope(
    overrides: [
      rideServiceDioProvider.overrideWithValue(dio),
      secureStorageProvider.overrideWithValue(_FakeStorage(driverId: driverId, token: 't')),
    ],
    child: MaterialApp(theme: AppTheme.light(), home: const ChatScreen(rideId: 'r1', customerName: 'Asha')),
  ));
  await tester.pump();
  await tester.pump();
  return adapter;
}

void main() {
  testWidgets('send without a driver id says the session expired instead of doing nothing', (tester) async {
    final adapter = await _pump(tester);

    await tester.enterText(find.byType(TextField), 'On my way');
    await tester.tap(find.byIcon(Icons.send_rounded));
    await tester.pump();
    await tester.pump();

    expect(find.text(TripActionStrings.chatSessionMissing), findsOneWidget);
    expect(adapter.posts, isEmpty);
    await tester.pumpWidget(const SizedBox()); // stop the chat poll timer
  });

  testWidgets('a failed call start is shown, not swallowed', (tester) async {
    final adapter = await _pump(tester, driverId: 'd1', postStatus: 503);

    await tester.tap(find.byIcon(Icons.call_rounded));
    for (var i = 0; i < 5; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }

    expect(adapter.posts.single, '/v1/ride/rides/r1/call/initiate');
    expect(find.text(TripActionStrings.callFailed), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
  });
}
