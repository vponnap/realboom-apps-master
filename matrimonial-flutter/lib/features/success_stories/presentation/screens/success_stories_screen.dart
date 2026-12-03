import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../profile/domain/profile_enums.dart';
import '../../providers/success_story_controller.dart';

class SuccessStoriesScreen extends ConsumerWidget {
  const SuccessStoriesScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final asyncState = ref.watch(successStoryListProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.successStoriesTitle,
        showBackButton: true,
        actions: [
          IconButton(
            icon: const Icon(PhosphorIconsBold.plus),
            onPressed: () => context.push('/success-stories/submit'),
          ),
        ],
      ),
      body: Column(
        children: [
          const _MySubmissionsBar(),
          Expanded(
            child: asyncState.when(
              loading: () => const AppLoading(),
              error: (e, _) => AppErrorState(
                message: friendlyErrorMessage(e),
                onRetry: () => ref.invalidate(successStoryListProvider),
              ),
              data: (state) {
                if (state.stories.isEmpty) {
                  return AppEmptyState(
                    icon: PhosphorIconsBold.heart,
                    title: l10n.successStoriesEmptyTitle,
                    subtitle: l10n.successStoriesEmptySubtitle,
                    action: FilledButton(
                      onPressed: () => context.push('/success-stories/submit'),
                      child: Text(l10n.successStoriesShareYourStory),
                    ),
                  );
                }
                return ListView.separated(
                  padding: const EdgeInsets.all(16),
                  itemCount: state.stories.length + (state.canLoadMore ? 1 : 0),
                  separatorBuilder: (_, _) => const SizedBox(height: 12),
                  itemBuilder: (context, index) {
                    if (index >= state.stories.length) {
                      return Center(
                        child: state.loadingMore
                            ? const Padding(
                                padding: EdgeInsets.all(16),
                                child: CircularProgressIndicator(),
                              )
                            : TextButton(
                                onPressed: () => ref
                                    .read(successStoryListProvider.notifier)
                                    .loadMore(),
                                child: Text(l10n.successStoriesLoadMore),
                              ),
                      );
                    }
                    final story = state.stories[index];
                    return Container(
                      padding: const EdgeInsets.all(18),
                      decoration: BoxDecoration(
                        color: palette.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(color: palette.border),
                        boxShadow: AppElevation.card(palette.textPrimary),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Container(
                                width: 36,
                                height: 36,
                                decoration: const BoxDecoration(
                                  gradient: LinearGradient(
                                    colors: [
                                      AppColors.pasupu,
                                      AppColors.kumkum,
                                    ],
                                  ),
                                  shape: BoxShape.circle,
                                ),
                                alignment: Alignment.center,
                                child: const Icon(
                                  PhosphorIconsBold.heart,
                                  color: Colors.white,
                                  size: 18,
                                ),
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: Text(
                                  '${story.submitterFullName} & ${story.partnerFullName}',
                                  style: TextStyle(
                                    color: palette.kumkum,
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 14),
                          Text(
                            story.title,
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                          const SizedBox(height: 8),
                          Text(story.story, style: AppTypography.relaxed(null)),
                        ],
                      ),
                    );
                  },
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}

/// Horizontal strip of the caller's own submissions with status chips —
/// separate from the main (APPROVED-only) wall list above, since a pending
/// or rejected submission never appears there.
class _MySubmissionsBar extends ConsumerWidget {
  const _MySubmissionsBar();

  Color _statusColor(AppPalette palette, ReviewStatus status) =>
      switch (status) {
        ReviewStatus.approved => palette.success,
        ReviewStatus.rejected => palette.error,
        ReviewStatus.pendingReview => palette.kumkum,
      };

  String _statusLabel(AppLocalizations l10n, ReviewStatus status) =>
      switch (status) {
        ReviewStatus.approved => l10n.reviewStatusApproved,
        ReviewStatus.rejected => l10n.reviewStatusRejected,
        ReviewStatus.pendingReview => l10n.reviewStatusPendingReview,
      };

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final mineAsync = ref.watch(mySuccessStoriesProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final mine = mineAsync.value ?? const [];
    if (mine.isEmpty) return const SizedBox.shrink();

    return Container(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.successStoriesMySubmissions,
            style: Theme.of(context).textTheme.titleSmall,
          ),
          const SizedBox(height: 8),
          SizedBox(
            height: 36,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: mine.length,
              separatorBuilder: (_, _) => const SizedBox(width: 8),
              itemBuilder: (context, index) {
                final story = mine[index];
                final color = _statusColor(palette, story.status);
                return Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 6,
                  ),
                  decoration: BoxDecoration(
                    color: color.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  alignment: Alignment.center,
                  child: Text(
                    '${story.title} · ${_statusLabel(l10n, story.status)}',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      color: color,
                    ),
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
