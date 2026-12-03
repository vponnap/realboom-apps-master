import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../auth/providers/auth_session_provider.dart';
import '../data/engagement_repository.dart';
import '../domain/agent_request.dart';
import '../domain/engagement_policy.dart';

/// Loads `GET /engagement-policy` once per session (re-runs when the sign-in
/// state changes). Any failure degrades to [EngagementPolicy.selfService] so
/// an unreachable endpoint never takes features away.
final engagementPolicyProvider = FutureProvider<EngagementPolicy>((ref) async {
  final authed = ref.watch(authSessionProvider).value ?? false;
  if (!authed) return EngagementPolicy.selfService;
  try {
    return await ref.watch(engagementRepositoryProvider).policy();
  } catch (_) {
    return EngagementPolicy.selfService;
  }
});

/// Synchronous view of the policy: self-service until the real one arrives.
final currentEngagementPolicyProvider = Provider<EngagementPolicy>((ref) {
  return ref.watch(engagementPolicyProvider).value ??
      EngagementPolicy.selfService;
});

/// The member's agent requests, newest first as served.
final agentRequestsProvider = FutureProvider<List<AgentRequest>>((ref) {
  return ref.watch(engagementRepositoryProvider).list();
});

/// The agent request between the member and a profile, or null.
final agentRequestWithProvider = FutureProvider.family<AgentRequest?, String>((
  ref,
  profileId,
) {
  return ref.watch(engagementRepositoryProvider).withProfile(profileId);
});
