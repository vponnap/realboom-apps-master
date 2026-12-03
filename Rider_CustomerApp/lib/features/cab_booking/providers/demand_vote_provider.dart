import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../data/demand_vote_repository.dart';
import '../domain/service_area.dart';

/// Where an "Ask for service here" request stands: [failed] may be retried,
/// [unavailable] (refused: not allowed, place or application not offered)
/// may not.
enum DemandVoteStatus { idle, sending, sent, failed, unavailable }

/// Statuses worth retrying: no answer, a timeout, a rate limit, a server error.
const Set<int> _kRetryableStatuses = {408, 429};

final demandVoteProvider =
    StateNotifierProvider<DemandVoteNotifier, Map<AreaServiceRequest, DemandVoteStatus>>(
        (ref) => DemandVoteNotifier(ref.watch(demandVoteRepositoryProvider)));

/// The customer's requests for service, per place, for this app session. A
/// place already asked for (or being asked for) is not sent again.
class DemandVoteNotifier
    extends StateNotifier<Map<AreaServiceRequest, DemandVoteStatus>> {
  DemandVoteNotifier(this._repository) : super(const {});

  final DemandVoteRepository _repository;

  DemandVoteStatus statusOf(AreaServiceRequest request) =>
      state[request] ?? DemandVoteStatus.idle;

  Future<void> ask(AreaServiceRequest request) async {
    final current = statusOf(request);
    if (current == DemandVoteStatus.sending ||
        current == DemandVoteStatus.sent ||
        current == DemandVoteStatus.unavailable) {
      return;
    }
    state = {...state, request: DemandVoteStatus.sending};
    try {
      await _repository.askForService(request);
      state = {...state, request: DemandVoteStatus.sent};
    } on DioException catch (error) {
      final status = error.response?.statusCode;
      final refused = status != null &&
          status >= 400 &&
          status < 500 &&
          !_kRetryableStatuses.contains(status);
      state = {
        ...state,
        request: refused ? DemandVoteStatus.unavailable : DemandVoteStatus.failed,
      };
    } catch (_) {
      state = {...state, request: DemandVoteStatus.failed};
    }
  }
}
