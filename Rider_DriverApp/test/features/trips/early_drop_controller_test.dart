import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/trips/domain/ride_snapshot.dart';
import 'package:rider_driverapp/features/trips/presentation/early_drop_controller.dart';
import 'package:rider_driverapp/features/trips/presentation/trip_action_strings.dart';
import 'package:rider_driverapp/features/trips/presentation/widgets/early_drop_waiting_sheet.dart';

/// A clock the test moves forward together with tester.pump.
class _Clock {
  _Clock(this.now);
  DateTime now;
  DateTime call() => now;
}

RideSnapshot _ride(String status, {DateTime? expiresAt}) =>
    RideSnapshot(rideId: 'r1', status: status, earlyDropExpiresAt: expiresAt, paymentMethod: 'CASH');

void main() {
  final start = DateTime.utc(2026, 11, 4, 10);
  late _Clock clock;
  late List<RideSnapshot?> answers;
  late int fetches;
  late StreamController<Map<String, dynamic>> events;

  final created = <EarlyDropController>[];

  /// Disposes every controller of the test: the binding checks for pending
  /// timers when the test body ends, before tearDown runs.
  void disposeAll() {
    for (final c in created) {
      if (c.mounted) c.dispose();
    }
    created.clear();
  }

  EarlyDropController track(EarlyDropController c) {
    created.add(c);
    return c;
  }

  EarlyDropController controller({Duration timeout = const Duration(seconds: 60)}) => track(EarlyDropController(
        rideId: 'r1',
        fetchRide: () async {
          fetches++;
          return answers.isEmpty ? _ride('EARLY_DROP_REQUESTED', expiresAt: start.add(timeout)) : answers.removeAt(0);
        },
        events: events.stream,
        expiresAt: start.add(timeout),
        now: clock.call,
      ));

  setUp(() {
    clock = _Clock(start);
    answers = [];
    fetches = 0;
    events = StreamController<Map<String, dynamic>>.broadcast();
  });

  tearDown(() => events.close());

  /// Advances the clock and the fake timers by [seconds], one second at a time.
  Future<void> elapse(WidgetTester tester, int seconds) async {
    for (var i = 0; i < seconds; i++) {
      clock.now = clock.now.add(const Duration(seconds: 1));
      await tester.pump(const Duration(seconds: 1));
    }
  }

  testWidgets('re-reads the ride every 3 s and counts down', (tester) async {
    final c = controller();
    expect(c.current.remaining, const Duration(seconds: 60));

    await elapse(tester, 3);
    expect(fetches, 1);
    expect(c.current.phase, EarlyDropPhase.waiting);
    expect(c.current.remaining, const Duration(seconds: 57));

    await elapse(tester, 6);
    expect(fetches, 3);
    disposeAll();
  });

  testWidgets('accept seen by polling: accepted with the ride answer', (tester) async {
    answers = [_ride('EARLY_DROP_REQUESTED'), _ride('PAYMENT_PENDING')];
    final c = controller();

    await elapse(tester, 6);
    expect(c.current.phase, EarlyDropPhase.accepted);
    expect(c.current.byTimeout, isFalse);
    expect(c.current.snapshot!.paymentMethod, 'CASH');

    // Stopped: no more reads after the decision.
    await elapse(tester, 6);
    expect(fetches, 2);
    disposeAll();
  });

  testWidgets('decline seen by polling: back to RIDE_STARTED', (tester) async {
    answers = [_ride('RIDE_STARTED')];
    final c = controller();
    await elapse(tester, 3);
    expect(c.current.phase, EarlyDropPhase.declined);
    disposeAll();
  });

  testWidgets('WebSocket events decide without waiting for a poll', (tester) async {
    final accepted = controller();
    events.add({'event': 'EARLY_DROP_ACCEPTED', 'rideId': 'r1'});
    await tester.pump();
    expect(accepted.current.phase, EarlyDropPhase.accepted);
    expect(fetches, 0);
    disposeAll();
  });

  testWidgets('events of another ride are ignored; decline and cancel events', (tester) async {
    final c = controller();
    events.add({'event': 'EARLY_DROP_DECLINED', 'rideId': 'other'});
    await tester.pump();
    expect(c.current.phase, EarlyDropPhase.waiting);

    events.add({'event': 'EARLY_DROP_AUTO_DECLINED', 'rideId': 'r1'});
    await tester.pump();
    expect(c.current.phase, EarlyDropPhase.declined);
    expect(c.current.byTimeout, isTrue);

    final cancelled = controller();
    events.add({'event': 'RIDE_CANCELLED', 'rideId': 'r1'});
    await tester.pump();
    expect(cancelled.current.phase, EarlyDropPhase.cancelled);
    disposeAll();
  });

  testWidgets('timeout: keeps polling after the deadline until the server decides (auto-accept)', (tester) async {
    final c = controller(timeout: const Duration(seconds: 5));

    await elapse(tester, 6);
    expect(c.current.timeIsUp, isTrue);
    expect(c.current.phase, EarlyDropPhase.waiting);

    answers = [_ride('RIDE_COMPLETED')];
    await elapse(tester, 3);
    expect(c.current.phase, EarlyDropPhase.accepted);
    expect(c.current.byTimeout, isTrue);
    disposeAll();
  });

  testWidgets('timeout: auto-decline found by polling', (tester) async {
    final c = controller(timeout: const Duration(seconds: 2));
    await elapse(tester, 3); // first poll still EARLY_DROP_REQUESTED... deadline passed
    answers = [_ride('RIDE_STARTED')];
    await elapse(tester, 3);
    expect(c.current.phase, EarlyDropPhase.declined);
    expect(c.current.byTimeout, isTrue);
    disposeAll();
  });

  testWidgets('a failed read keeps waiting', (tester) async {
    var calls = 0;
    final c = track(EarlyDropController(
      rideId: 'r1',
      fetchRide: () async {
        calls++;
        if (calls == 1) throw Exception('offline');
        return _ride('RIDE_STARTED');
      },
      now: clock.call,
    ));
    await elapse(tester, 3);
    expect(c.current.phase, EarlyDropPhase.waiting);
    await elapse(tester, 3);
    expect(c.current.phase, EarlyDropPhase.declined);
    disposeAll();
  });

  testWidgets('waiting sheet shows the countdown and closes with the decision', (tester) async {
    final c = controller();
    EarlyDropState? result;
    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(
        body: Builder(
          builder: (context) => ElevatedButton(
            onPressed: () async => result = await showEarlyDropWaitingSheet(context, c),
            child: const Text('wait'),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('wait'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.text(TripActionStrings.earlyDropWaitingTitle), findsOneWidget);
    expect(find.text(TripActionStrings.earlyDropCountdown(60)), findsOneWidget);

    await elapse(tester, 2);
    expect(find.text(TripActionStrings.earlyDropCountdown(58)), findsOneWidget);

    events.add({'event': 'EARLY_DROP_ACCEPTED', 'rideId': 'r1'});
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.text(TripActionStrings.earlyDropWaitingTitle), findsNothing);
    expect(result!.phase, EarlyDropPhase.accepted);
    disposeAll();
  });

  group('escalation (ESCALATE timeout action, F3)', () {
    testWidgets('the longer 180 s customer window counts down in minutes', (tester) async {
      final c = controller(timeout: const Duration(seconds: 180));
      expect(c.current.remaining, const Duration(seconds: 180));
      expect(TripActionStrings.earlyDropCountdown(165), 'Time left: 2:45');
      expect(TripActionStrings.earlyDropCountdown(42), 'Time left: 42s');
      disposeAll();
    });

    testWidgets('a completed ride with an OPEN dispute found by polling is escalated, not accepted', (tester) async {
      final c = controller(timeout: const Duration(seconds: 2));
      await elapse(tester, 3);
      answers = [
        const RideSnapshot(rideId: 'r1', status: 'PAYMENT_PENDING', disputeStatus: 'OPEN', paymentMethod: 'CASH'),
      ];
      await elapse(tester, 3);
      expect(c.current.phase, EarlyDropPhase.escalated);
      expect(c.current.byTimeout, isTrue);
      expect(c.current.snapshot!.hasOpenDispute, isTrue);
      disposeAll();
    });

    testWidgets('RIDE_DISPUTE_OPENED escalates at once', (tester) async {
      final c = controller();
      events.add({'event': 'RIDE_DISPUTE_OPENED', 'rideId': 'r1', 'reason': 'EARLY_DROP_DISPUTED_BY_CALL'});
      await tester.pump();
      expect(c.current.phase, EarlyDropPhase.escalated);
      disposeAll();
    });

    testWidgets('a RIDE_COMPLETED frame carrying an OPEN dispute is escalated; without one it is accepted',
        (tester) async {
      final escalated = controller();
      events.add({'event': 'RIDE_COMPLETED', 'rideId': 'r1', 'disputeStatus': 'OPEN'});
      await tester.pump();
      expect(escalated.current.phase, EarlyDropPhase.escalated);

      final accepted = controller();
      events.add({'event': 'RIDE_COMPLETED', 'rideId': 'r1'});
      await tester.pump();
      expect(accepted.current.phase, EarlyDropPhase.accepted);
      disposeAll();
    });

    test('the escalation text the driver sees', () {
      expect(TripActionStrings.earlyDropEscalated, 'Trip completed. Support will review the fare.');
    });
  });
}
