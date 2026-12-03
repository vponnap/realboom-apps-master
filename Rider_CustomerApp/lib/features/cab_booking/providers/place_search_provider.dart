import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/storage/session_reset.dart';
import '../data/recent_places_store.dart';
import '../domain/map_models.dart';
import '../place_search_constants.dart';
import 'booking_flow_provider.dart';

final recentPlacesStoreProvider = Provider<RecentPlacesStore>((ref) => RecentPlacesStore());

/// Recent pickups and drops on this device (at most 3 of each, newest first; contract 9.2).
final recentPlacesProvider = StateNotifierProvider<RecentPlacesNotifier, List<RecentPlace>>((ref) {
  final notifier = RecentPlacesNotifier(ref.watch(recentPlacesStoreProvider));
  SessionResetHooks.register(BookingFlowConfig.recentsResetKey, notifier.clear);
  ref.onDispose(() => SessionResetHooks.unregister(BookingFlowConfig.recentsResetKey));
  return notifier;
});

class RecentPlacesNotifier extends StateNotifier<List<RecentPlace>> {
  RecentPlacesNotifier(this._store) : super(const []) {
    _load();
  }

  final RecentPlacesStore _store;

  Future<void> _load() async {
    final loaded = await _store.load();
    if (mounted) state = loaded;
  }

  List<PlaceSuggestion> forMode(PlaceMode mode) =>
      state.where((r) => r.mode == mode).map((r) => r.place).toList();

  Future<void> add(PlaceMode mode, PlaceSuggestion place) async {
    final updated = await _store.add(mode, place);
    if (mounted) state = updated;
  }

  Future<void> clear() async {
    await _store.clear();
    if (mounted) state = const [];
  }
}

enum PlaceSearchStatus { idle, loading, results, empty, error }

class PlaceSearchState {
  const PlaceSearchState({this.status = PlaceSearchStatus.idle, this.query = '', this.results = const []});

  final PlaceSearchStatus status;
  final String query;
  final List<PlaceSuggestion> results;
}

/// Search-as-you-type: waits [debounce] after the last keystroke, then asks Rider_LocationService; an answer for an
/// older query than the one now typed is dropped, and a failure is shown as an error (with retry), never as an empty
/// list.
class PlaceSearchController extends StateNotifier<PlaceSearchState> {
  PlaceSearchController(this._search, {Duration debounce = PlaceSearchConfig.debounce})
      : _debounce = debounce,
        super(const PlaceSearchState());

  final Future<List<PlaceSuggestion>> Function(String query) _search;
  final Duration _debounce;
  Timer? _timer;
  int _generation = 0;

  void onQueryChanged(String value) {
    _timer?.cancel();
    final query = value.trim();
    _generation++;
    if (query.length < PlaceSearchConfig.minQueryLength) {
      state = PlaceSearchState(query: query);
      return;
    }
    state = PlaceSearchState(status: PlaceSearchStatus.loading, query: query, results: state.results);
    if (_debounce == Duration.zero) {
      _run(query, _generation);
    } else {
      final generation = _generation;
      _timer = Timer(_debounce, () => _run(query, generation));
    }
  }

  /// Runs the current query again (the error state's retry).
  void retry() {
    if (state.query.length >= PlaceSearchConfig.minQueryLength) {
      _generation++;
      state = PlaceSearchState(status: PlaceSearchStatus.loading, query: state.query);
      _run(state.query, _generation);
    }
  }

  Future<void> _run(String query, int generation) async {
    try {
      final results = await _search(query);
      if (!mounted || generation != _generation) return;
      state = PlaceSearchState(
        status: results.isEmpty ? PlaceSearchStatus.empty : PlaceSearchStatus.results,
        query: query,
        results: results,
      );
    } catch (_) {
      if (!mounted || generation != _generation) return;
      state = PlaceSearchState(status: PlaceSearchStatus.error, query: query);
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }
}

/// One controller per open search page.
final placeSearchControllerProvider =
    StateNotifierProvider.autoDispose<PlaceSearchController, PlaceSearchState>((ref) {
  final flow = ref.read(bookingFlowProvider.notifier);
  return PlaceSearchController(flow.search);
});
