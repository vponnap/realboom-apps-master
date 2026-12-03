import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/util/relative_time.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/profile.dart';
import '../../providers/blocked_profiles_provider.dart';
import '../widgets/profile_photo.dart';

/// Who viewed your profile, newest first.
///
/// Grouped by day and timed in relative terms ("2 hours ago") rather than
/// stamped with a calendar date: on this kind of list recency is the whole
/// signal — someone who looked an hour ago is worth acting on, someone from
/// March is not — and "3 Sep 2026" makes the reader do that arithmetic.
class ViewersScreen extends ConsumerWidget {
  const ViewersScreen({super.key});

  /// Views inside this window are called out; long enough to still be there
  /// when someone opens the app the next morning.
  static const _newWindow = Duration(hours: 24);

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final viewersAsync = ref.watch(myViewersProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.viewersTitle,
        showBackButton: true,
      ),
      body: viewersAsync.when(
        loading: () => const AppSkeletonList(avatarSize: 52),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(myViewersProvider),
        ),
        data: (viewers) {
          if (viewers.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.eye,
              title: l10n.viewersEmptyTitle,
              subtitle: l10n.viewersEmptySubtitle,
            );
          }

          final sorted = [...viewers]
            ..sort((a, b) => b.viewedAt.compareTo(a.viewedAt));
          final now = DateTime.now();
          final recent = sorted
              .where((v) => now.difference(v.viewedAt) < _newWindow)
              .length;

          return RefreshIndicator(
            onRefresh: () async => ref.invalidate(myViewersProvider),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 18, 20, 32),
              children: [
                _ViewerSummary(total: sorted.length, recent: recent),
                const SizedBox(height: 20),
                ..._buildGrouped(context, sorted, now),
              ],
            ),
          );
        },
      ),
    );
  }

  /// Day headers interleaved with rows, so a long list reads as
  /// "today, then yesterday" rather than one undifferentiated column.
  List<Widget> _buildGrouped(
    BuildContext context,
    List<ProfileViewer> viewers,
    DateTime now,
  ) {
    final l10n = AppLocalizations.of(context);
    final widgets = <Widget>[];
    String? currentBucket;

    for (final viewer in viewers) {
      final bucket = dayBucketLabel(viewer.viewedAt, now, l10n);
      if (bucket != currentBucket) {
        currentBucket = bucket;
        widgets.add(
          Padding(
            padding: EdgeInsets.only(
              top: widgets.isEmpty ? 0 : 18,
              bottom: 10,
              left: 2,
            ),
            child: Text(
              bucket.toUpperCase(),
              style: TextStyle(
                fontSize: 10,
                fontWeight: FontWeight.w800,
                letterSpacing: AppTypography.eyebrowLetterSpacing,
                color: context.palette.textMuted,
              ),
            ),
          ),
        );
      }
      widgets.add(
        Padding(
          padding: const EdgeInsets.only(bottom: 10),
          child: _ViewerTile(
            viewer: viewer,
            isNew: now.difference(viewer.viewedAt) < _newWindow,
          ),
        ),
      );
    }
    return widgets;
  }
}

/// Leads with the number, because "who looked at me and how many" is the
/// question this screen exists to answer.
class _ViewerSummary extends StatelessWidget {
  const _ViewerSummary({required this.total, required this.recent});

  final int total;
  final int recent;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [AppColors.kumkumDark, palette.kumkum, AppColors.pasupuDark],
          stops: const [0, 0.55, 1],
        ),
        borderRadius: BorderRadius.circular(22),
        boxShadow: AppElevation.soft(palette.kumkum),
      ),
      child: Row(
        children: [
          Container(
            width: 46,
            height: 46,
            decoration: BoxDecoration(
              color: Colors.white.withValues(alpha: 0.18),
              borderRadius: BorderRadius.circular(15),
            ),
            alignment: Alignment.center,
            child: const Icon(
              PhosphorIconsFill.eye,
              color: Colors.white,
              size: 22,
            ),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  l10n.viewersProfileViewCount(total),
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 18,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 3),
                Text(
                  l10n.viewersNewInLast24h(recent),
                  style: TextStyle(
                    color: Colors.white.withValues(alpha: 0.88),
                    fontSize: 12.5,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ViewerTile extends StatelessWidget {
  const _ViewerTile({required this.viewer, required this.isNew});

  final ProfileViewer viewer;
  final bool isNew;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return AppTapScale(
      onTap: () => context.push('/profile/${viewer.profileId}'),
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(18),
          border: Border.all(
            color: isNew
                ? palette.kumkum.withValues(alpha: 0.35)
                : palette.border,
          ),
          boxShadow: AppElevation.card(palette.textPrimary),
        ),
        child: Row(
          children: [
            // The brand ring is reserved for unseen views, so it reads as a
            // status rather than as decoration on every row.
            Container(
              padding: const EdgeInsets.all(2),
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                gradient: isNew
                    ? LinearGradient(colors: [palette.kumkum, palette.pasupu])
                    : null,
                color: isNew ? null : palette.border,
              ),
              child: ProfilePhoto(
                profileId: viewer.profileId,
                photoId: viewer.primaryPhotoId,
                size: 50,
                borderRadius: BorderRadius.circular(25),
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Flexible(
                        child: Text(
                          viewer.fullName,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleSmall
                              ?.copyWith(fontWeight: FontWeight.w700),
                        ),
                      ),
                      if (isNew) ...[
                        const SizedBox(width: 8),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 7,
                            vertical: 2,
                          ),
                          decoration: BoxDecoration(
                            color: palette.kumkum,
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            l10n.viewersNewBadge,
                            style: const TextStyle(
                              color: Colors.white,
                              fontSize: 9,
                              fontWeight: FontWeight.w800,
                              letterSpacing: 0.4,
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                  const SizedBox(height: 3),
                  Text(
                    '${relativeTime(viewer.viewedAt, l10n)} · '
                    '${formatInZone(viewer.viewedAt, 'jm')}',
                    style: TextStyle(fontSize: 12, color: palette.textMuted),
                  ),
                ],
              ),
            ),
            Icon(
              PhosphorIconsBold.caretRight,
              size: 16,
              color: palette.textMuted,
            ),
          ],
        ),
      ),
    );
  }
}
