// Ending an in-app ride call must close only the call UI, exactly once, and
// land on the ride screen underneath. The old call screen popped once from its
// own end handler and once more from the end callback fired when hangUp closed
// the signalling socket (or from the echoed call_ended frame): the second pop
// removed the ride screen, leaving an empty navigator — the blank screen.
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/router/app_router.dart';
import 'package:rider_customerapp/features/call/call_constants.dart';
import 'package:rider_customerapp/features/call/call_service.dart';
import 'package:rider_customerapp/features/call/call_signal_api.dart';
import 'package:rider_customerapp/features/call/call_state.dart';
import 'package:rider_customerapp/features/call/incoming_call_overlay.dart';

const _rideId = 'ride-1';
const _rideScreen = 'ride screen';

/// WebRTC-free call service. Like the real socket, closing the call fires the
/// end callback once more after a hang-up (the old double-pop trigger).
class _FakeCallService extends CallService {
  _FakeCallService() : super.forTesting();

  int hangUps = 0;
  int starts = 0;

  @override
  Future<void> startCall({required String rideId, required String userId, required String token}) async {
    starts++;
    await hangUp();
    openSession();
  }

  @override
  Future<void> hangUp() async {
    hangUps++;
    await super.hangUp();
    // The signalling socket's onDone after the local close.
    notifyEnded();
  }

  /// The peer's `hangup` / `peer_disconnected` frame or a failed connection.
  void signallingEnd() => notifyEnded();
}

class _FakeApi implements CallSignalApi {
  int ends = 0;
  int declines = 0;
  int answers = 0;

  @override
  Future<void> answer(String rideId) async => answers++;

  @override
  Future<void> decline(String rideId) async => declines++;

  @override
  Future<void> end(String rideId) async => ends++;

  @override
  Future<CallCredentials?> credentials() async => const CallCredentials(userId: 'u1', token: 't');
}

void main() {
  late _FakeCallService service;
  late _FakeApi api;
  late GlobalKey<NavigatorState> navigatorKey;
  late ProviderContainer container;

  setUp(() {
    service = _FakeCallService();
    CallService.instance = service;
    api = _FakeApi();
    navigatorKey = GlobalKey<NavigatorState>();
  });

  /// The ride screen is the navigator's only route (as after `context.go`),
  /// so one pop too many empties the navigator.
  Future<void> pumpRide(WidgetTester tester) async {
    container = ProviderContainer(overrides: [
      callSignalApiProvider.overrideWithValue(api),
      appNavigatorKeyProvider.overrideWithValue(navigatorKey),
    ]);
    addTearDown(container.dispose);
    await tester.pumpWidget(UncontrolledProviderScope(
      container: container,
      child: MaterialApp(
        navigatorKey: navigatorKey,
        home: const Scaffold(body: Text(_rideScreen)),
        builder: (context, child) => Consumer(
          builder: (context, ref, _) {
            final invite = ref.watch(callInviteProvider);
            return Stack(children: [child!, if (invite != null) IncomingCallOverlay(invite: invite)]);
          },
        ),
      ),
    ));
  }

  /// Starts an outgoing call and opens the call screen, as startRideCall does.
  Future<void> openCall(WidgetTester tester, {bool isCallee = false}) async {
    await service.startCall(rideId: _rideId, userId: 'u1', token: 't');
    navigatorKey.currentState!.push(MaterialPageRoute<void>(
      builder: (_) => CallScreenWrapper(rideId: _rideId, isCallee: isCallee),
      fullscreenDialog: true,
    ));
    await tester.pumpAndSettle();
    expect(find.byType(CallScreenWrapper), findsOneWidget);
  }

  void expectBackOnRide() {
    expect(find.byType(CallScreenWrapper), findsNothing);
    expect(find.text(_rideScreen), findsOneWidget, reason: 'the ride screen must still be there (no blank screen)');
    expect(navigatorKey.currentState!.canPop(), isFalse);
    expect(service.hasEnded, isTrue);
  }

  testWidgets('local hang-up closes only the call screen and tells the server once', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    await tester.tap(find.byKey(const Key('call-hang-up')));
    await tester.pumpAndSettle();
    expectBackOnRide();
    expect(api.ends, 1);
    expect(service.hangUps, greaterThanOrEqualTo(2)); // startCall's reset + the hang-up
  });

  testWidgets('remote end (hangup frame then call_ended) returns to the ride once', (tester) async {
    await pumpRide(tester);
    await openCall(tester, isCallee: true);
    service.signallingEnd();
    service.notifyRemoteEnd();
    await tester.pumpAndSettle();
    expectBackOnRide();
    expect(api.ends, 0, reason: 'the other side ended it');
  });

  testWidgets('callee declines: the ringing caller returns to the ride', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    service.notifyRemoteEnd(); // call_declined
    await tester.pumpAndSettle();
    expectBackOnRide();
  });

  testWidgets('no answer within the ring timeout ends the call as missed', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    await tester.pump(CallTimings.ringTimeout);
    await tester.pumpAndSettle();
    expectBackOnRide();
    expect(api.ends, 1);
  });

  testWidgets('a failed connection returns to the ride', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    service.signallingEnd(); // peer connection failed / socket error
    await tester.pumpAndSettle();
    expectBackOnRide();
  });

  testWidgets('every end signal at once (tap, back, frames) is handled once', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    await tester.tap(find.byKey(const Key('call-hang-up')));
    service.signallingEnd();
    service.notifyRemoteEnd();
    await navigatorKey.currentState!.maybePop();
    service.notifyRemoteEnd();
    await tester.pumpAndSettle();
    expectBackOnRide();
    expect(api.ends, 1);
  });

  testWidgets('system back ends the call and returns to the ride', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    await navigatorKey.currentState!.maybePop();
    await tester.pumpAndSettle();
    expectBackOnRide();
    expect(api.ends, 1);
  });

  testWidgets('a call ended while the app was in the background shows the ride on resume', (tester) async {
    await pumpRide(tester);
    await openCall(tester, isCallee: true);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
    service.notifyRemoteEnd();
    service.signallingEnd();
    await tester.pump();
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expectBackOnRide();
  });

  testWidgets('a route opened above the call stays; only the call route goes', (tester) async {
    await pumpRide(tester);
    await openCall(tester);
    navigatorKey.currentState!.push(MaterialPageRoute<void>(builder: (_) => const Text('above')));
    await tester.pumpAndSettle();
    service.notifyRemoteEnd();
    await tester.pumpAndSettle();
    expect(find.text('above'), findsOneWidget);
    navigatorKey.currentState!.pop();
    await tester.pumpAndSettle();
    expectBackOnRide();
  });

  testWidgets('a call that ended before its screen opened closes at once', (tester) async {
    await pumpRide(tester);
    await service.startCall(rideId: _rideId, userId: 'u1', token: 't');
    service.notifyRemoteEnd(); // caller gave up while the callee was joining
    navigatorKey.currentState!.push(MaterialPageRoute<void>(
      builder: (_) => const CallScreenWrapper(rideId: _rideId, isCallee: true),
    ));
    await tester.pumpAndSettle();
    expectBackOnRide();
  });

  group('incoming call overlay', () {
    Future<void> showInvite(WidgetTester tester) async {
      container.read(callInviteProvider.notifier).state = const CallInvite(rideId: _rideId, callerRole: 'DRIVER');
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(find.byType(IncomingCallOverlay), findsOneWidget);
    }

    testWidgets('decline removes only the overlay, once', (tester) async {
      await pumpRide(tester);
      await showInvite(tester);
      await tester.tap(find.byIcon(Icons.call_end_rounded));
      await tester.tap(find.byIcon(Icons.call_end_rounded), warnIfMissed: false);
      await tester.pumpAndSettle();
      expect(find.byType(IncomingCallOverlay), findsNothing);
      expect(find.text(_rideScreen), findsOneWidget);
      expect(navigatorKey.currentState!.canPop(), isFalse);
      expect(api.declines, 1);
    });

    testWidgets('caller gives up (call_ended) while ringing: overlay goes, ride stays', (tester) async {
      await pumpRide(tester);
      await showInvite(tester);
      container.read(callInviteProvider.notifier).state = null;
      service.notifyRemoteEnd();
      await tester.pumpAndSettle();
      expect(find.byType(IncomingCallOverlay), findsNothing);
      expect(find.text(_rideScreen), findsOneWidget);
      expect(navigatorKey.currentState!.canPop(), isFalse);
    });

    testWidgets('accept (tapped twice) opens one call screen; ending it returns to the ride', (tester) async {
      await pumpRide(tester);
      await showInvite(tester);
      await tester.tap(find.byIcon(Icons.call_rounded));
      await tester.tap(find.byIcon(Icons.call_rounded), warnIfMissed: false);
      await tester.pumpAndSettle();
      expect(find.byType(IncomingCallOverlay), findsNothing);
      expect(find.byType(CallScreenWrapper), findsOneWidget);
      expect(service.starts, 1);
      expect(api.answers, 1);
      service.signallingEnd();
      service.notifyRemoteEnd();
      await tester.pumpAndSettle();
      expectBackOnRide();
    });
  });

  tearDown(() => CallService.instance = _FakeCallService());
}
