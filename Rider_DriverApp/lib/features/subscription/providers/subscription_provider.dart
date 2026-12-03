import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../data/subscription_repository.dart';
import '../domain/subscription_models.dart';
import '../subscription_constants.dart';

/// What the subscription screen shows.
class SubscriptionState {
  const SubscriptionState({
    this.loading = false,
    this.busy = false,
    this.overview,
    this.plans = const [],
    this.history = const [],
    this.historyTotal = 0,
    this.historyPage = 0,
    this.error,
    this.notice,
  });

  /// The first load (or a pull to refresh) is running.
  final bool loading;

  /// A subscribe, auto-renew change or history page is running.
  final bool busy;
  final SubscriptionOverview? overview;
  final List<SubscriptionPlan> plans;
  final List<SubscriptionCharge> history;
  final int historyTotal;
  final int historyPage;
  final String? error;

  /// A one-time confirmation of what the last action did.
  final String? notice;

  bool get hasMoreHistory => history.length < historyTotal;

  SubscriptionState copyWith({
    bool? loading,
    bool? busy,
    SubscriptionOverview? overview,
    List<SubscriptionPlan>? plans,
    List<SubscriptionCharge>? history,
    int? historyTotal,
    int? historyPage,
    String? error,
    String? notice,
    bool clearMessages = false,
  }) {
    return SubscriptionState(
      loading: loading ?? this.loading,
      busy: busy ?? this.busy,
      overview: overview ?? this.overview,
      plans: plans ?? this.plans,
      history: history ?? this.history,
      historyTotal: historyTotal ?? this.historyTotal,
      historyPage: historyPage ?? this.historyPage,
      error: clearMessages ? null : error ?? this.error,
      notice: clearMessages ? null : notice ?? this.notice,
    );
  }
}

final subscriptionProvider = StateNotifierProvider.autoDispose<SubscriptionNotifier, SubscriptionState>(
    (ref) => SubscriptionNotifier(ref.watch(subscriptionRepositoryProvider)));

/// Loads the driver's subscription, plans and history, and runs the subscribe and auto-renew actions. Every failure
/// becomes a short message on the screen; nothing is retried behind the driver's back.
class SubscriptionNotifier extends StateNotifier<SubscriptionState> {
  SubscriptionNotifier(this._repository) : super(const SubscriptionState());

  final SubscriptionRepository _repository;

  Future<void> load() async {
    state = state.copyWith(loading: true, clearMessages: true);
    try {
      final results = await Future.wait<Object>([
        _repository.overview(),
        _repository.plans(),
        _repository.history(),
      ]);
      final page = results[2] as SubscriptionHistoryPage;
      if (!mounted) return;
      state = state.copyWith(
        loading: false,
        overview: results[0] as SubscriptionOverview,
        plans: results[1] as List<SubscriptionPlan>,
        history: page.items,
        historyTotal: page.total,
        historyPage: 0,
      );
    } catch (_) {
      if (!mounted) return;
      state = state.copyWith(loading: false, error: SubscriptionStrings.loadFailed);
    }
  }

  /// Subscribes to [plan] (or, with an active subscription, chooses it for the next renewal). A renewal blocked by
  /// dues is not an error: the answer says so and the screen shows it.
  Future<void> subscribe(SubscriptionPlan plan) async {
    if (state.busy) return;
    final hadActive = state.overview?.subscription?.isActive == true;
    state = state.copyWith(busy: true, clearMessages: true);
    try {
      final overview = await _repository.subscribe(plan.id);
      final page = await _repository.history();
      if (!mounted) return;
      final blocked = overview.subscription?.status == SubscriptionCodes.blockedDues;
      state = state.copyWith(
        busy: false,
        overview: overview,
        history: page.items,
        historyTotal: page.total,
        historyPage: 0,
        notice: blocked ? null : (hadActive ? SubscriptionStrings.planChanged : SubscriptionStrings.subscribed),
      );
    } catch (_) {
      if (!mounted) return;
      state = state.copyWith(busy: false, error: SubscriptionStrings.actionFailed);
    }
  }

  Future<void> setAutoRenew(bool autoRenew) async {
    if (state.busy) return;
    state = state.copyWith(busy: true, clearMessages: true);
    try {
      final overview = await _repository.setAutoRenew(autoRenew);
      if (!mounted) return;
      state = state.copyWith(busy: false, overview: overview);
    } catch (_) {
      if (!mounted) return;
      state = state.copyWith(busy: false, error: SubscriptionStrings.actionFailed);
    }
  }

  Future<void> loadMoreHistory() async {
    if (state.busy || !state.hasMoreHistory) return;
    state = state.copyWith(busy: true, clearMessages: true);
    try {
      final next = state.historyPage + 1;
      final page = await _repository.history(page: next);
      if (!mounted) return;
      state = state.copyWith(
        busy: false,
        history: [...state.history, ...page.items],
        historyTotal: page.total,
        historyPage: next,
      );
    } catch (_) {
      if (!mounted) return;
      state = state.copyWith(busy: false, error: SubscriptionStrings.actionFailed);
    }
  }
}
