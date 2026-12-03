import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/analytics/screen_keys.dart';
import 'package:rider_driverapp/core/models/money.dart';
import 'package:rider_driverapp/core/notifications/fcm_message_type.dart';
import 'package:rider_driverapp/core/theme/app_theme.dart';
import 'package:rider_driverapp/features/dashboard/domain/dashboard_models.dart';
import 'package:rider_driverapp/features/subscription/data/subscription_repository.dart';
import 'package:rider_driverapp/features/subscription/domain/subscription_models.dart';
import 'package:rider_driverapp/features/subscription/presentation/screens/my_subscription_screen.dart';
import 'package:rider_driverapp/features/subscription/presentation/widgets/go_online_refusal_banner.dart';
import 'package:rider_driverapp/features/subscription/presentation/widgets/plan_picker.dart';
import 'package:rider_driverapp/features/subscription/providers/subscription_provider.dart';
import 'package:rider_driverapp/features/subscription/subscription_constants.dart';

import '../../support/fake_http.dart';

Map<String, Object?> _plan(String id, String period, num price, {String? franchiseId}) => {
      'id': id,
      'franchiseId': franchiseId,
      'name': '$period plan',
      'period': period,
      'price': {'code': 'INR', 'value': price},
      'cashbackPercent': 50,
      'active': true,
      'effectiveFrom': '2026-11-01',
      'effectiveTo': null,
      'version': 1,
    };

Map<String, Object?> _charge(String id, {String cashback = 'PENDING'}) => {
      'id': id,
      'periodStart': '2026-11-10',
      'periodEnd': '2026-11-11',
      'amount': {'code': 'INR', 'value': 100},
      'cashbackAmount': {'code': 'INR', 'value': 50},
      'status': 'CHARGED',
      'cashbackDueOn': '2026-11-11',
      'cashbackStatus': cashback,
      'cashbackCreditedAt': null,
      'chargedAt': '2026-11-10T04:00:00Z',
    };

Map<String, Object?> _me({String status = 'ACTIVE', bool active = true, String? reason, bool withSubscription = true}) => {
      'required': true,
      'active': active,
      'validUntil': active ? '2026-11-10T18:30:00Z' : null,
      'blockedReason': reason,
      'subscription': withSubscription
          ? {
              'id': 'sub-1',
              'driverUserId': 'driver-1',
              'franchiseId': 'fr-1',
              'planId': 'p-daily',
              'planName': 'DAILY plan',
              'nextPlanId': null,
              'period': 'DAILY',
              'price': {'code': 'INR', 'value': 100},
              'status': status,
              'autoRenew': true,
              'currentPeriodStart': '2026-11-10',
              'currentPeriodEnd': '2026-11-11',
              'validUntil': '2026-11-10T18:30:00Z',
              'blockedReason': reason,
              'updatedAt': '2026-11-10T04:00:00Z',
            }
          : null,
      'plan': withSubscription ? _plan('p-daily', 'DAILY', 100) : null,
      'nextPlan': null,
      'lastCharge': withSubscription ? _charge('c-1') : null,
    };

Map<String, Object?> _envelope(Object? body) => {'success': true, 'responseObject': body};

/// A fake Franchise API: [me] answers the overview, the subscribe and the auto-renew calls.
FakeHttpAdapter _api({Map<String, Object?>? me, Map<String, Object?>? afterSubscribe, int total = 1, bool fail = false}) {
  return FakeHttpAdapter((o) async {
    if (fail) return (500, {'success': false});
    if (o.path == SubscriptionApi.plansPath) {
      return (200, _envelope([_plan('p-monthly', 'MONTHLY', 2500), _plan('p-daily', 'DAILY', 100), {'name': 'no id'}]));
    }
    if (o.path == SubscriptionApi.historyPath) {
      final page = o.queryParameters['page'] as int;
      return (200, _envelope({'items': [_charge('c-${page + 1}')], 'page': page, 'size': 20, 'total': total}));
    }
    if (o.path == SubscriptionApi.autoRenewPath) {
      final autoRenew = (o.data as Map)['requestObject']['autoRenew'] as bool;
      final body = _me();
      (body['subscription'] as Map)['autoRenew'] = autoRenew;
      return (200, _envelope(body));
    }
    if (o.method == 'POST') return (200, _envelope(afterSubscribe ?? _me()));
    return (200, _envelope(me ?? _me()));
  });
}

DioException _dioError(int status, Object? body) {
  final options = RequestOptions(path: '/v1/dispatch/drivers/d1/status');
  return DioException(requestOptions: options, response: Response(requestOptions: options, statusCode: status, data: body));
}

Widget _app(Widget child, {List<Override> overrides = const []}) => ProviderScope(
      overrides: overrides,
      child: MaterialApp(theme: AppTheme.light(), home: child),
    );

void main() {
  group('models', () {
    test('read the overview with subscription, plan and last charge', () {
      final overview = SubscriptionOverview.fromJson(_me());

      expect(overview.required, isTrue);
      expect(overview.active, isTrue);
      expect(overview.subscription!.isActive, isTrue);
      expect(overview.subscription!.price!.value, 100);
      expect(overview.subscription!.autoRenew, isTrue);
      expect(overview.plan!.cashbackPercent, 50);
      expect(overview.plan!.franchiseId, isNull);
      expect(overview.lastCharge!.cashbackAmount!.value, 50);
      expect(overview.lastCharge!.cashbackStatus, SubscriptionCodes.pending);
      expect(overview.nextPlan, isNull);
    });

    test('tolerate missing or broken parts', () {
      expect(SubscriptionOverview.fromJson(null).required, isFalse);
      expect(SubscriptionOverview.fromJson('x').subscription, isNull);
      expect(SubscriptionPlan.fromJson({'name': 'no id'}), isNull);
      expect(SubscriptionCharge.fromJson(null), isNull);
      expect(DriverSubscription.fromJson({'status': 'ACTIVE'}), isNull);
      final plan = SubscriptionPlan.fromJson({'id': 'p', 'period': 'WEEKLY', 'cashbackPercent': '12.5', 'active': false})!;
      expect(plan.name, 'Weekly');
      expect(plan.cashbackPercent, 12.5);
      expect(plan.price.value, 0);
      expect(plan.active, isFalse);
      final page = SubscriptionHistoryPage.fromJson({'items': [_charge('a'), 'junk']});
      expect(page.items.map((c) => c.id), ['a']);
      expect(page.total, 1);
      expect(SubscriptionHistoryPage.fromJson(null).items, isEmpty);
    });
  });

  group('GoOnlineRefusal', () {
    test('reads the Dispatch refusal codes', () {
      expect(GoOnlineRefusal.fromError(_dioError(409, {'status': false, 'errorCode': 'SUBSCRIPTION_REQUIRED'})),
          GoOnlineRefusal.subscriptionRequired);
      expect(GoOnlineRefusal.fromError(_dioError(409, {'errorCode': 'SUBSCRIPTION_BLOCKED_DUES'})),
          GoOnlineRefusal.duesOverLimit);
      expect(GoOnlineRefusal.fromError(_dioError(503, {'errorCode': 'SUBSCRIPTION_CHECK_UNAVAILABLE'})),
          GoOnlineRefusal.checkUnavailable);
    });

    test('anything else is not a subscription refusal', () {
      expect(GoOnlineRefusal.fromError(_dioError(409, {'errorCode': 'OTHER'})), isNull);
      expect(GoOnlineRefusal.fromError(_dioError(500, 'text')), isNull);
      expect(GoOnlineRefusal.fromError(StateError('x')), isNull);
    });

    test('says what to do and only the failed check is retryable', () {
      expect(GoOnlineRefusal.subscriptionRequired.message, SubscriptionStrings.refusalRequired);
      expect(GoOnlineRefusal.duesOverLimit.message, SubscriptionStrings.refusalDues);
      expect(GoOnlineRefusal.checkUnavailable.message, SubscriptionStrings.refusalUnavailable);
      expect(GoOnlineRefusal.checkUnavailable.retryable, isTrue);
      expect(GoOnlineRefusal.subscriptionRequired.retryable, isFalse);
    });

    test('the dashboard state keeps and clears the refusal', () {
      const state = DashboardState();
      final refused = state.copyWith(subscriptionRefusal: GoOnlineRefusal.duesOverLimit);
      expect(refused.subscriptionRefusal, GoOnlineRefusal.duesOverLimit);
      expect(refused.copyWith(error: 'x').subscriptionRefusal, GoOnlineRefusal.duesOverLimit);
      expect(refused.copyWith(clearSubscriptionRefusal: true).subscriptionRefusal, isNull);
    });
  });

  group('SubscriptionRepository', () {
    test('calls the self-service paths with the wrapped bodies', () async {
      final adapter = _api();
      final repository = SubscriptionRepository(fakeDio(adapter));

      final overview = await repository.overview();
      final plans = await repository.plans();
      await repository.subscribe('p-monthly');
      final renewed = await repository.setAutoRenew(false);
      final history = await repository.history(page: 2);

      expect(overview.active, isTrue);
      expect(plans.map((p) => p.id), ['p-monthly', 'p-daily']);
      expect(adapter.requests[0].path, SubscriptionApi.mePath);
      expect(adapter.requests[2].method, 'POST');
      expect(adapter.requests[2].data, {
        'requestObject': {'planId': 'p-monthly'},
      });
      expect(adapter.requests[3].method, 'PUT');
      expect(adapter.requests[3].data, {
        'requestObject': {'autoRenew': false},
      });
      expect(renewed.subscription!.autoRenew, isFalse);
      expect(adapter.requests[4].queryParameters, {'page': 2, 'size': SubscriptionApi.historyPageSize});
      expect(history.items.single.id, 'c-3');
    });

    test('an answer without a body is empty, not an error', () async {
      final repository = SubscriptionRepository(fakeDio(FakeHttpAdapter((o) async => (200, null))));
      expect((await repository.overview()).subscription, isNull);
      expect(await repository.plans(), isEmpty);
    });
  });

  group('SubscriptionNotifier', () {
    test('loads everything, subscribes, changes auto-renew and pages history', () async {
      final notifier = SubscriptionNotifier(SubscriptionRepository(fakeDio(_api(total: 2))));

      await notifier.load();
      expect(notifier.state.overview!.active, isTrue);
      expect(notifier.state.plans, hasLength(2));
      expect(notifier.state.hasMoreHistory, isTrue);

      await notifier.loadMoreHistory();
      expect(notifier.state.history.map((c) => c.id), ['c-1', 'c-2']);
      expect(notifier.state.hasMoreHistory, isFalse);
      await notifier.loadMoreHistory(); // nothing more: no call, no change
      expect(notifier.state.history, hasLength(2));

      await notifier.subscribe(notifier.state.plans.first);
      expect(notifier.state.notice, SubscriptionStrings.planChanged);

      await notifier.setAutoRenew(false);
      expect(notifier.state.overview!.subscription!.autoRenew, isFalse);
      expect(notifier.state.notice, isNull);
    });

    test('a first subscription says so; a dues block shows no success notice', () async {
      final fresh = SubscriptionNotifier(
          SubscriptionRepository(fakeDio(_api(me: _me(withSubscription: false, active: false, reason: 'NO_SUBSCRIPTION')))));
      await fresh.load();
      await fresh.subscribe(fresh.state.plans.first);
      expect(fresh.state.notice, SubscriptionStrings.subscribed);

      final blocked = SubscriptionNotifier(SubscriptionRepository(fakeDio(_api(
          me: _me(withSubscription: false, active: false),
          afterSubscribe: _me(status: 'BLOCKED_DUES', active: false, reason: 'DUES_LIMIT')))));
      await blocked.load();
      await blocked.subscribe(blocked.state.plans.first);
      expect(blocked.state.notice, isNull);
      expect(blocked.state.overview!.subscription!.status, SubscriptionCodes.blockedDues);
    });

    test('failures become a message', () async {
      final notifier = SubscriptionNotifier(SubscriptionRepository(fakeDio(_api(fail: true))));
      await notifier.load();
      expect(notifier.state.error, SubscriptionStrings.loadFailed);
      expect(notifier.state.loading, isFalse);

      const plan = SubscriptionPlan(id: 'p', name: 'p', period: 'DAILY', price: Money.zero(), cashbackPercent: 50);
      await notifier.subscribe(plan);
      expect(notifier.state.error, SubscriptionStrings.actionFailed);
      await notifier.setAutoRenew(true);
      expect(notifier.state.error, SubscriptionStrings.actionFailed);
    });

    test('a failed history page is a message', () async {
      var calls = 0;
      final adapter = FakeHttpAdapter((o) async {
        if (o.path == SubscriptionApi.historyPath && calls++ > 0) return (500, null);
        return _api(total: 5).handler(o);
      });
      final notifier = SubscriptionNotifier(SubscriptionRepository(fakeDio(adapter)));
      await notifier.load();
      await notifier.loadMoreHistory();
      expect(notifier.state.error, SubscriptionStrings.actionFailed);
    });
  });

  group('strings', () {
    test('label every code and fall back to the raw code', () {
      expect(SubscriptionStrings.period('WEEKLY'), 'Weekly');
      expect(SubscriptionStrings.period('YEARLY'), 'YEARLY');
      expect(SubscriptionStrings.perPeriod('MONTHLY'), 'per month');
      expect(SubscriptionStrings.perPeriod('X'), '');
      expect(SubscriptionStrings.statusLabel('EXPIRED'), 'Expired');
      expect(SubscriptionStrings.statusLabel('NEW'), 'NEW');
      for (final code in ['DUES_LIMIT', 'PAYMENT_REFUSED', 'PLAN_UNAVAILABLE', 'NO_SUBSCRIPTION', 'EXPIRED']) {
        expect(SubscriptionStrings.blockedReason(code), isNotEmpty);
      }
      expect(SubscriptionStrings.blockedReason(null), isEmpty);
      expect(SubscriptionStrings.chargeStatus('QUEUED'), 'Being paid');
      expect(SubscriptionStrings.chargeStatus('FAILED'), 'Failed');
      expect(SubscriptionStrings.cashbackStatus('CREDITED'), 'Credited');
      expect(SubscriptionStrings.cashbackStatus(null), 'None');
      expect(SubscriptionStrings.cashbackNextDay(50), '50% cashback next day');
      expect(SubscriptionStrings.cashbackNextDay(12.5), '12.5% cashback next day');
    });

    test('the screen is audited and the reminder push is understood', () {
      expect(screenKeyByRoute[SubscriptionRoutes.mySubscription], ScreenKeys.subscription);
      expect(FcmMessageType.fromString(SubscriptionCodes.reminderEvent), FcmMessageType.driverSubscriptionReminder);
    });
  });

  group('screens', () {
    testWidgets('My subscription shows the plan, cashback, history and subscribes after confirming', (tester) async {
      await tester.binding.setSurfaceSize(const Size(800, 2000));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final adapter = _api(me: _me(withSubscription: false, active: false, reason: 'NO_SUBSCRIPTION'));
      await tester.pumpWidget(_app(const MySubscriptionScreen(),
          overrides: [subscriptionRepositoryProvider.overrideWithValue(SubscriptionRepository(fakeDio(adapter)))]));
      await tester.pumpAndSettle();

      expect(find.text(SubscriptionStrings.noSubscription), findsWidgets);
      expect(find.text(SubscriptionStrings.choosePlan.toUpperCase()), findsOneWidget);
      expect(find.text('50% cashback next day'), findsNWidgets(2));

      await tester.tap(find.byKey(const ValueKey('plan-p-daily')));
      await tester.pumpAndSettle();
      expect(find.text(SubscriptionStrings.confirmTitle), findsOneWidget);
      await tester.tap(find.text(SubscriptionStrings.subscribe));
      await tester.pumpAndSettle();

      expect(adapter.requests.where((r) => r.method == 'POST').single.data, {
        'requestObject': {'planId': 'p-daily'},
      });
      expect(find.text(SubscriptionStrings.subscribed), findsOneWidget);
      expect(find.text(SubscriptionStrings.statusLabel('ACTIVE')), findsOneWidget);
      expect(find.byKey(const ValueKey('auto-renew')), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('auto-renew')));
      await tester.pumpAndSettle();
      expect(adapter.requests.last.path, SubscriptionApi.autoRenewPath);
    });

    testWidgets('a blocked subscription explains why and cancelling the confirmation sends nothing', (tester) async {
      await tester.binding.setSurfaceSize(const Size(800, 2000));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final adapter = _api(me: _me(status: 'BLOCKED_DUES', active: false, reason: 'DUES_LIMIT'), total: 3);
      await tester.pumpWidget(_app(const MySubscriptionScreen(),
          overrides: [subscriptionRepositoryProvider.overrideWithValue(SubscriptionRepository(fakeDio(adapter)))]));
      await tester.pumpAndSettle();

      expect(find.text(SubscriptionStrings.blockedReason('DUES_LIMIT')), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('plan-p-monthly')));
      await tester.pumpAndSettle();
      await tester.tap(find.text(SubscriptionStrings.cancel));
      await tester.pumpAndSettle();
      expect(adapter.requests.where((r) => r.method == 'POST'), isEmpty);

      await tester.tap(find.text(SubscriptionStrings.loadMore));
      await tester.pumpAndSettle();
      expect(adapter.requests.last.queryParameters['page'], 1);
    });

    testWidgets('an empty plan list says so', (tester) async {
      await tester.pumpWidget(_app(Scaffold(body: PlanPicker(plans: const [], onChosen: (_) {}))));
      expect(find.text(SubscriptionStrings.noPlans), findsOneWidget);
    });

    testWidgets('a plan change at renewal is confirmed as a change', (tester) async {
      SubscriptionPlan? chosen;
      final plan = SubscriptionPlan.fromJson(_plan('p-weekly', 'WEEKLY', 600))!;
      await tester.pumpWidget(_app(Scaffold(
          body: PlanPicker(plans: [plan], changesAtRenewal: true, currentPlanId: 'p-daily', onChosen: (p) => chosen = p))));
      await tester.tap(find.byKey(const ValueKey('plan-p-weekly')));
      await tester.pumpAndSettle();
      expect(find.text(SubscriptionStrings.changeAtRenewal), findsOneWidget);
      await tester.tap(find.widgetWithText(FilledButton, SubscriptionStrings.changePlan));
      await tester.pumpAndSettle();
      expect(chosen?.id, 'p-weekly');
    });

    testWidgets('the refusal banner opens the subscription or retries', (tester) async {
      var opened = 0;
      var retried = 0;
      Widget banner(GoOnlineRefusal refusal) => _app(Scaffold(
          body: GoOnlineRefusalBanner(refusal: refusal, onOpenSubscription: () => opened++, onRetry: () => retried++)));

      await tester.pumpWidget(banner(GoOnlineRefusal.subscriptionRequired));
      expect(find.text(SubscriptionStrings.refusalRequired), findsOneWidget);
      await tester.tap(find.text(SubscriptionStrings.openSubscription));
      expect(opened, 1);

      await tester.pumpWidget(banner(GoOnlineRefusal.checkUnavailable));
      expect(find.text(SubscriptionStrings.refusalUnavailable), findsOneWidget);
      await tester.tap(find.text(SubscriptionStrings.retry));
      expect(retried, 1);
    });
  });
}

