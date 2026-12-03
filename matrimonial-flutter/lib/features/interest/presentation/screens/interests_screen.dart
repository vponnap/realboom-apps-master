import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/router/route_names.dart';
import '../../../engagement/domain/engagement_policy.dart';
import '../../../engagement/presentation/agent_request_withdraw.dart';
import '../../../engagement/providers/engagement_providers.dart';
import '../../../matches/domain/mutual_match.dart';
import '../../../matches/providers/matches_providers.dart';
import '../../../profile/presentation/widgets/profile_photo.dart';
import '../../domain/interest.dart';
import '../../providers/interest_providers.dart';

class InterestsScreen extends ConsumerWidget {
  const InterestsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final agentLed = ref.watch(currentEngagementPolicyProvider).isAgentLed;
    return DefaultTabController(
      length: 3,
      child: Scaffold(
        backgroundColor: palette.background,
        appBar: GradientAppBar(
          title: l10n.interestsTitle,
          actions: [
            if (agentLed)
              IconButton(
                tooltip: l10n.agentRequestsTitle,
                icon: const Icon(
                  PhosphorIconsBold.userCircleCheck,
                  color: Colors.white,
                ),
                onPressed: () => context.push(RouteNames.agentRequests),
              ),
          ],
          bottom: PreferredSize(
            // Must match what this actually renders, or the app bar overflows:
            // TabBar's own 48px text-tab height + the pill container's 4+4
            // padding + the 12px bottom padding below it.
            preferredSize: const Size.fromHeight(68),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 12),
              child: Container(
                padding: const EdgeInsets.all(4),
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.16),
                  borderRadius: BorderRadius.circular(999),
                ),
                child: TabBar(
                  indicator: const BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.all(Radius.circular(999)),
                  ),
                  indicatorSize: TabBarIndicatorSize.tab,
                  dividerColor: Colors.transparent,
                  labelColor: AppColors.kumkumDark,
                  unselectedLabelColor: Colors.white,
                  labelStyle: const TextStyle(
                    fontWeight: FontWeight.w700,
                    fontSize: 13,
                  ),
                  unselectedLabelStyle: const TextStyle(
                    fontWeight: FontWeight.w600,
                    fontSize: 13,
                  ),
                  tabs: [
                    Tab(text: l10n.interestsTabReceived),
                    Tab(text: l10n.interestsTabSent),
                    Tab(text: l10n.interestsTabMatches),
                  ],
                ),
              ),
            ),
          ),
        ),
        body: const TabBarView(
          children: [
            _InterestList(direction: _Direction.received),
            _InterestList(direction: _Direction.sent),
            _MatchList(),
          ],
        ),
      ),
    );
  }
}

/// Mutual matches — distinct from the Received/Sent Interest lists above:
/// a match only exists once both sides' Interest reached ACCEPTED.
class _MatchList extends ConsumerWidget {
  const _MatchList();

  Future<void> _confirmUnmatch(
    BuildContext context,
    WidgetRef ref,
    MutualMatch match,
  ) async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: PhosphorIconsBold.heartBreak,
      title: l10n.interestsUnmatchTitle(match.otherProfileFullName),
      message: l10n.interestsUnmatchMessage,
      confirmLabel: l10n.interestsUnmatch,
      destructive: true,
    );
    if (confirmed != true) return;
    await ref.read(matchActionControllerProvider.notifier).unmatch(match.id);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final matchesAsync = ref.watch(mutualMatchesProvider);
    final busy = ref.watch(matchActionControllerProvider).isLoading;
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final chatAllowed = ref.watch(currentEngagementPolicyProvider).chatAllowed;

    return matchesAsync.when(
      loading: () => const AppSkeletonList(avatarSize: 52),
      error: (e, _) => AppErrorState(
        message: friendlyErrorMessage(e),
        onRetry: () => ref.invalidate(mutualMatchesProvider),
      ),
      data: (matches) {
        final active = matches
            .where((m) => m.status == MutualMatchStatus.active)
            .toList();
        if (active.isEmpty) {
          return AppEmptyState(
            icon: PhosphorIconsBold.heart,
            title: l10n.interestsNoMutualMatches,
            subtitle: l10n.interestsMutualMatchesSubtitle,
          );
        }
        return ListView.separated(
          padding: const EdgeInsets.all(16),
          itemCount: active.length,
          separatorBuilder: (_, _) => const SizedBox(height: 10),
          itemBuilder: (context, index) {
            final match = active[index];
            return Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
                boxShadow: AppElevation.card(palette.textPrimary),
              ),
              child: Row(
                children: [
                  Container(
                    padding: const EdgeInsets.all(2),
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      gradient: LinearGradient(
                        colors: [palette.kumkum, palette.pasupu],
                      ),
                    ),
                    child: ProfilePhoto(
                      profileId: match.otherProfileId,
                      photoId: match.otherProfilePrimaryPhotoId,
                      size: 52,
                      borderRadius: BorderRadius.circular(26),
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: GestureDetector(
                      onTap: () =>
                          context.push('/profile/${match.otherProfileId}'),
                      child: Text(
                        match.otherProfileFullName,
                        style: Theme.of(context).textTheme.titleSmall
                            ?.copyWith(fontWeight: FontWeight.w700),
                      ),
                    ),
                  ),
                  if (chatAllowed)
                  AppTapScale(
                    onTap: () => context.push(
                      '/chat/${match.otherProfileId}',
                      extra: {'otherProfileName': match.otherProfileFullName},
                    ),
                    child: Container(
                      width: 40,
                      height: 40,
                      decoration: BoxDecoration(
                        color: palette.pasupuSoft,
                        shape: BoxShape.circle,
                      ),
                      alignment: Alignment.center,
                      child: Icon(
                        PhosphorIconsBold.chatCircle,
                        color: palette.kumkum,
                      ),
                    ),
                  ),
                  if (chatAllowed) const SizedBox(width: 6),
                  AppTapScale(
                    onTap: busy
                        ? null
                        : () => _confirmUnmatch(context, ref, match),
                    child: Container(
                      width: 40,
                      height: 40,
                      alignment: Alignment.center,
                      child: Icon(
                        PhosphorIconsBold.heartBreak,
                        color: palette.textMuted,
                      ),
                    ),
                  ),
                ],
              ),
            );
          },
        );
      },
    );
  }
}

enum _Direction { received, sent }

class _InterestList extends ConsumerWidget {
  const _InterestList({required this.direction});

  final _Direction direction;

  void _openChat(
    BuildContext context,
    String otherProfileId,
    String otherName,
  ) {
    // No pre-existing conversation is required — matrimonial-api creates
    // one lazily on the first message either side sends.
    context.push(
      '/chat/$otherProfileId',
      extra: {'otherProfileName': otherName},
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final asyncList = direction == _Direction.received
        ? ref.watch(receivedInterestsProvider(null))
        : ref.watch(sentInterestsProvider(null));
    final actionState = ref.watch(interestActionControllerProvider);
    final policy = ref.watch(currentEngagementPolicyProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return asyncList.when(
      loading: () => const AppSkeletonList(avatarSize: 52),
      error: (e, _) => AppErrorState(
        message: friendlyErrorMessage(e),
        onRetry: () => direction == _Direction.received
            ? ref.invalidate(receivedInterestsProvider(null))
            : ref.invalidate(sentInterestsProvider(null)),
      ),
      data: (interests) {
        if (interests.isEmpty) {
          return AppEmptyState(
            icon: PhosphorIconsBold.heart,
            title: direction == _Direction.received
                ? l10n.interestsNoneReceived
                : l10n.interestsNoneSent,
            subtitle: direction == _Direction.received
                ? l10n.interestsReceivedSubtitle
                : l10n.interestsSentSubtitle,
          );
        }
        return ListView.separated(
          padding: const EdgeInsets.all(16),
          itemCount: interests.length,
          separatorBuilder: (_, _) => const SizedBox(height: 10),
          itemBuilder: (context, index) {
            final interest = interests[index];
            final otherProfileId = direction == _Direction.received
                ? interest.senderProfileId
                : interest.receiverProfileId;
            final otherName = direction == _Direction.received
                ? interest.senderFullName
                : interest.receiverFullName;
            final otherPhotoId = direction == _Direction.received
                ? interest.senderPrimaryPhotoId
                : interest.receiverPrimaryPhotoId;

            // An unmatched pair reads as "over", not as a live accepted
            // interest - so it takes the muted treatment declined rows get,
            // rather than the success green it kept until now.
            final statusColor = interest.isUnmatched
                ? palette.textMuted
                : switch (interest.status) {
                    InterestStatus.accepted => palette.success,
                    InterestStatus.declined => palette.textMuted,
                    InterestStatus.pending => palette.kumkum,
                  };
            // Agent-led sent items are agent requests in interest shape, so
            // they read with the agent wording rather than "interest" wording.
            final agentSent = policy.isAgentLed && direction == _Direction.sent;
            final statusLabel = interest.isUnmatched
                ? l10n.interestsUnmatched
                : agentSent
                ? switch (interest.status) {
                    InterestStatus.pending => l10n.agentStatusRequested,
                    InterestStatus.accepted => l10n.agentStatusMarried,
                    InterestStatus.declined => l10n.agentStatusClosed,
                  }
                : interest.status.label(l10n);

            return Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: palette.card,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
                boxShadow: AppElevation.card(palette.textPrimary),
              ),
              child: Row(
                children: [
                  Container(
                    padding: const EdgeInsets.all(2),
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      gradient: LinearGradient(
                        colors: statusColor == palette.success
                            ? [palette.kumkum, palette.pasupu]
                            : [statusColor.withValues(alpha: 0.6), statusColor],
                      ),
                    ),
                    child: ProfilePhoto(
                      profileId: otherProfileId,
                      photoId: otherPhotoId,
                      size: 52,
                      borderRadius: BorderRadius.circular(26),
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: GestureDetector(
                      onTap: () => context.push('/profile/$otherProfileId'),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            otherName,
                            style: Theme.of(context).textTheme.titleSmall
                                ?.copyWith(fontWeight: FontWeight.w700),
                          ),
                          const SizedBox(height: 4),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 3,
                            ),
                            decoration: BoxDecoration(
                              color: statusColor.withValues(alpha: 0.12),
                              borderRadius: BorderRadius.circular(8),
                            ),
                            child: Text(
                              statusLabel,
                              style: TextStyle(
                                color: statusColor,
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  _buildActions(
                    context,
                    ref,
                    interest,
                    otherProfileId,
                    otherName,
                    actionState.isLoading,
                    policy,
                  ),
                ],
              ),
            );
          },
        );
      },
    );
  }

  Widget _buildActions(
    BuildContext context,
    WidgetRef ref,
    Interest interest,
    String otherProfileId,
    String otherName,
    bool loading,
    EngagementPolicy policy,
  ) {
    final palette = context.palette;
    switch (interest.status) {
      case InterestStatus.accepted:
        // Unmatched since: the interest stays ACCEPTED, but messaging is gone.
        // Showing nothing rather than a disabled button — a greyed-out chat
        // icon invites tapping and explaining, and this row is history now.
        if (!interest.messagingAllowed || !policy.chatAllowed) {
          return const SizedBox.shrink();
        }
        return AppTapScale(
          onTap: () => _openChat(context, otherProfileId, otherName),
          child: Container(
            width: 40,
            height: 40,
            decoration: BoxDecoration(
              color: palette.pasupuSoft,
              shape: BoxShape.circle,
            ),
            alignment: Alignment.center,
            child: Icon(PhosphorIconsBold.chatCircle, color: palette.kumkum),
          ),
        );
      case InterestStatus.declined:
        return const SizedBox.shrink();
      case InterestStatus.pending:
        if (direction == _Direction.sent) {
          // Agent-led: this is an agent request; the server only lets it be
          // withdrawn while the agent has not started on it.
          return TextButton(
            onPressed: loading
                ? null
                : () => withdrawInterestOrAgentRequest(
                      context,
                      ref,
                      interestId: interest.id,
                      receiverProfileId: interest.receiverProfileId,
                      agentLed: policy.isAgentLed,
                    ),
            child: Text(AppLocalizations.of(context).interestsWithdraw),
          );
        }
        return Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            AppTapScale(
              onTap: loading
                  ? null
                  : () => ref
                        .read(interestActionControllerProvider.notifier)
                        .decline(interest),
              child: Container(
                width: 40,
                height: 40,
                decoration: BoxDecoration(
                  color: palette.background,
                  shape: BoxShape.circle,
                  border: Border.all(color: palette.border),
                ),
                alignment: Alignment.center,
                child: Icon(PhosphorIconsBold.x, color: palette.textSecondary),
              ),
            ),
            const SizedBox(width: 8),
            AppTapScale(
              onTap: loading
                  ? null
                  : () => ref
                        .read(interestActionControllerProvider.notifier)
                        .accept(interest),
              child: Container(
                width: 40,
                height: 40,
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    colors: [palette.kumkum, palette.pasupu],
                  ),
                  shape: BoxShape.circle,
                  boxShadow: [
                    BoxShadow(
                      color: palette.kumkum.withValues(alpha: 0.3),
                      blurRadius: 10,
                      offset: const Offset(0, 4),
                    ),
                  ],
                ),
                alignment: Alignment.center,
                child: const Icon(PhosphorIconsBold.check, color: Colors.white),
              ),
            ),
          ],
        );
    }
  }
}
