import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/network/dio_client.dart';
import 'package:rider_customerapp/core/socket/socket_service.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/screens/chat_screen.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../wallet_credits/fake_http_adapter.dart';

/// No socket in tests: the chat topic subscription is a no-op.
class _SilentSocket extends SocketService {
  _SilentSocket(super.ref);

  @override
  StompUnsubscribe subscribeToRideChat(String rideId, void Function(Map<String, dynamic>) onMessage) =>
      ({Map<String, String>? unsubscribeHeaders}) {};
}

void main() {
  Future<FakeHttpAdapter> pumpChat(WidgetTester tester, FakeReply Function(String method) reply) async {
    final adapter = FakeHttpAdapter((o) => reply(o.method));
    await tester.pumpWidget(ProviderScope(
      overrides: [
        rideServiceDioProvider.overrideWithValue(fakeDio(adapter)),
        socketServiceProvider.overrideWith((ref) => _SilentSocket(ref)),
      ],
      child: MaterialApp(
        theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]),
        home: const ChatScreen(rideId: 'r1', currentUserId: 'u1', otherPartyName: 'Ravi'),
      ),
    ));
    await tester.pumpAndSettle();
    return adapter;
  }

  Future<void> unmount(WidgetTester tester) async {
    await tester.pumpWidget(const SizedBox());
    await tester.pump();
  }

  testWidgets('a failed message read is shown as a banner, and cleared once a read works', (tester) async {
    var fail = true;
    await pumpChat(tester, (_) => fail ? const FakeReply(500, {'status': false}) : const FakeReply(200, {'object': []}));
    expect(find.text(RideChatStrings.loadFailed), findsOneWidget);

    fail = false;
    await tester.pump(const Duration(seconds: 2));
    await tester.pumpAndSettle();
    expect(find.text(RideChatStrings.loadFailed), findsNothing);
    await unmount(tester);
  });

  testWidgets('a failed send is shown', (tester) async {
    await pumpChat(
      tester,
      (method) => method == 'POST' ? const FakeReply(500, {'status': false}) : const FakeReply(200, {'object': []}),
    );
    await tester.enterText(find.byType(TextField), 'Where are you?');
    await tester.testTextInput.receiveAction(TextInputAction.send);
    await tester.pumpAndSettle();
    expect(find.text(RideChatStrings.sendFailed), findsOneWidget);
    await unmount(tester);
  });

  testWidgets('a refused call shows why instead of doing nothing', (tester) async {
    await pumpChat(
      tester,
      (method) => method == 'POST' ? const FakeReply(409, {'status': false}) : const FakeReply(200, {'object': []}),
    );
    await tester.tap(find.byTooltip('Voice call'));
    await tester.pumpAndSettle();
    expect(find.text(RideChatStrings.callNotAllowed), findsOneWidget);
    await unmount(tester);
  });
}
