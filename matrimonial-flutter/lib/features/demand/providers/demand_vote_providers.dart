import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_exception.dart';
import '../data/demand_vote_repository.dart';
import '../demand_constants.dart';
import '../domain/demand_place.dart';

/// The place of a profile city. Never fails: any error reads as
/// [DemandPlace.none], so the card simply stays hidden. It is a planning
/// signal, not something the member depends on.
final demandPlaceProvider = FutureProvider.autoDispose
    .family<DemandPlace, DemandPlaceQuery>((ref, query) async {
      try {
        return await ref.watch(demandVoteRepositoryProvider).placeOf(query);
      } catch (_) {
        return DemandPlace.none;
      }
    });

final demandVoteProvider =
    NotifierProvider<DemandVoteNotifier, Map<DemandVoteKey, DemandVoteStatus>>(
      DemandVoteNotifier.new,
    );

/// The member's "Ask for service here" votes for this app session. A vote
/// already sent (or being sent, or refused) is not sent again; a failure
/// never throws to the caller.
class DemandVoteNotifier
    extends Notifier<Map<DemandVoteKey, DemandVoteStatus>> {
  @override
  Map<DemandVoteKey, DemandVoteStatus> build() => const {};

  DemandVoteStatus statusOf(DemandVoteKey key) =>
      state[key] ?? DemandVoteStatus.idle;

  Future<void> ask(DemandVoteKey key) async {
    final current = statusOf(key);
    if (current == DemandVoteStatus.sending ||
        current == DemandVoteStatus.sent ||
        current == DemandVoteStatus.unavailable) {
      return;
    }
    _set(key, DemandVoteStatus.sending);
    try {
      await ref
          .read(demandVoteRepositoryProvider)
          .askForService(key.locationId);
      _set(key, DemandVoteStatus.sent);
    } on ApiException catch (error) {
      final status = error.status;
      final refused =
          status >= 400 &&
          status < 500 &&
          !DemandVoteApi.retryableClientStatuses.contains(status);
      _set(
        key,
        refused ? DemandVoteStatus.unavailable : DemandVoteStatus.failed,
      );
    } catch (_) {
      _set(key, DemandVoteStatus.failed);
    }
  }

  void _set(DemandVoteKey key, DemandVoteStatus status) {
    state = {...state, key: status};
  }
}
