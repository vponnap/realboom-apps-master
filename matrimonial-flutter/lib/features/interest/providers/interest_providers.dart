import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../engagement/providers/engagement_providers.dart';
import '../../messaging/providers/conversation_providers.dart';
import '../../wallet_credits/providers/wallet_credits_providers.dart';
import '../data/interest_repository.dart';
import '../domain/interest.dart';

part 'interest_providers.g.dart';

@riverpod
Future<List<Interest>> receivedInterests(Ref ref, InterestStatus? status) {
  return ref
      .watch(interestRepositoryProvider)
      .received(status: status)
      .then((p) => p.items);
}

@riverpod
Future<List<Interest>> sentInterests(Ref ref, InterestStatus? status) {
  return ref
      .watch(interestRepositoryProvider)
      .sent(status: status)
      .then((p) => p.items);
}

@riverpod
Future<Interest?> interestWith(Ref ref, String profileId) {
  return ref.watch(interestRepositoryProvider).interestWith(profileId);
}

/// Backs interest actions (send/accept/decline/withdraw) from anywhere in
/// the UI — a profile card, the received/sent lists. Invalidates every
/// list + the with/{profileId} lookup for the affected profile on success
/// so screens refresh without a manual pull-to-refresh.
@riverpod
class InterestActionController extends _$InterestActionController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  void _invalidateAll(String otherProfileId) {
    ref
      ..invalidate(receivedInterestsProvider)
      ..invalidate(sentInterestsProvider)
      ..invalidate(interestWithProvider(otherProfileId))
      // Agent-led mode: sending an interest creates an agent request.
      ..invalidate(agentRequestsProvider)
      ..invalidate(agentRequestWithProvider(otherProfileId))
      // accept() (and a mutual-auto-accept on send()) create a
      // Conversation server-side — without this, the cached empty
      // conversations list makes "Message" open with a stale
      // "not ready yet" snack even though the chat already exists.
      ..invalidate(conversationsProvider);
  }

  Future<Interest?> send(String receiverProfileId) async {
    state = const AsyncLoading();
    try {
      final interest = await ref
          .read(interestRepositoryProvider)
          .sendInterest(receiverProfileId);
      _invalidateAll(receiverProfileId);
      // An interest beyond the free quota is paid from the RealBoom wallet,
      // so refresh the balance shown on Home and the credits screen.
      ref.invalidate(walletSummaryProvider);
      state = const AsyncData(null);
      return interest;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return null;
    }
  }

  Future<bool> accept(Interest interest) async {
    state = const AsyncLoading();
    try {
      await ref.read(interestRepositoryProvider).accept(interest.id);
      _invalidateAll(interest.senderProfileId);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> decline(Interest interest) async {
    state = const AsyncLoading();
    try {
      await ref.read(interestRepositoryProvider).decline(interest.id);
      _invalidateAll(interest.senderProfileId);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> withdraw(Interest interest) =>
      withdrawById(interest.id, interest.receiverProfileId);

  /// Withdraws by id for callers that hold an agent request rather than an
  /// [Interest] (an agent request shares its id with the interest behind it).
  Future<bool> withdrawById(String interestId, String receiverProfileId) async {
    state = const AsyncLoading();
    try {
      await ref.read(interestRepositoryProvider).withdraw(interestId);
      _invalidateAll(receiverProfileId);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
