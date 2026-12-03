import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../providers/blocked_profiles_provider.dart';

class BlockedProfilesScreen extends ConsumerWidget {
  const BlockedProfilesScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final blockedAsync = ref.watch(blockedProfilesControllerProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.settingsBlockedProfiles,
        showBackButton: true,
      ),
      body: blockedAsync.when(
        loading: () => const AppSkeletonList(avatarSize: 44),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(blockedProfilesControllerProvider),
        ),
        data: (blocked) {
          if (blocked.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.prohibit,
              title: l10n.blockedProfilesEmptyTitle,
            );
          }
          return ListView.separated(
            padding: const EdgeInsets.all(20),
            itemCount: blocked.length,
            separatorBuilder: (_, _) => const SizedBox(height: 10),
            itemBuilder: (context, index) {
              final entry = blocked[index];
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
                    CircleAvatar(
                      radius: 22,
                      backgroundColor: palette.pasupuSoft,
                      child: Icon(
                        PhosphorIconsBold.userMinus,
                        color: palette.kumkum,
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            entry.fullName,
                            style: TextStyle(fontWeight: FontWeight.w600),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            l10n.blockedProfilesBlockedOn(
                              formatInZone(entry.blockedAt, 'yMMMd'),
                            ),
                            style: TextStyle(
                              fontSize: 12,
                              color: palette.textMuted,
                            ),
                          ),
                        ],
                      ),
                    ),
                    OutlinedButton(
                      style: OutlinedButton.styleFrom(
                        minimumSize: const Size(0, 40),
                        padding: const EdgeInsets.symmetric(horizontal: 16),
                      ),
                      onPressed: () => ref
                          .read(blockedProfilesControllerProvider.notifier)
                          .unblock(entry.profileId),
                      child: Text(l10n.blockedProfilesUnblock),
                    ),
                  ],
                ),
              );
            },
          );
        },
      ),
    );
  }
}
