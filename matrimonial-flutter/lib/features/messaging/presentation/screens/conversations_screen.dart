import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../profile/presentation/widgets/profile_photo.dart';
import '../../providers/conversation_providers.dart';

class ConversationsScreen extends ConsumerWidget {
  const ConversationsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final conversationsAsync = ref.watch(conversationsProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.conversationsTitle),
      body: conversationsAsync.when(
        loading: () => const AppSkeletonList(avatarSize: 48),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(conversationsProvider),
        ),
        data: (conversations) {
          if (conversations.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.chatCircle,
              title: l10n.conversationsEmptyTitle,
              subtitle: l10n.conversationsEmptySubtitle,
            );
          }
          return RefreshIndicator(
            onRefresh: () async => ref.invalidate(conversationsProvider),
            child: ListView.separated(
              padding: const EdgeInsets.all(16),
              itemCount: conversations.length,
              separatorBuilder: (_, _) => const SizedBox(height: 8),
              itemBuilder: (context, index) {
                final conversation = conversations[index];
                return AppTapScale(
                  onTap: () => context.push(
                    '/chat/${conversation.otherProfileId}',
                    extra: {
                      'otherProfileName': conversation.otherProfileFullName,
                    },
                  ),
                  child: Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: palette.card,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: palette.border),
                      boxShadow: AppElevation.card(palette.textPrimary),
                    ),
                    child: Row(
                      children: [
                        // Tapping the face opens the person; tapping anywhere
                        // else on the row opens the conversation. The inner
                        // gesture wins inside its own bounds, which is the
                        // behaviour people already expect from a chat list.
                        AppTapScale(
                          onTap: () => context.push(
                            '/profile/${conversation.otherProfileId}',
                          ),
                          child: Stack(
                            clipBehavior: Clip.none,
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
                                  profileId: conversation.otherProfileId,
                                  photoId: conversation.otherProfilePhotoId,
                                  size: 48,
                                  borderRadius: BorderRadius.circular(24),
                                ),
                              ),
                              if (conversation.otherProfileOnline)
                                Positioned(
                                  right: 0,
                                  bottom: 0,
                                  child: Container(
                                    width: 13,
                                    height: 13,
                                    decoration: BoxDecoration(
                                      color: palette.success,
                                      shape: BoxShape.circle,
                                      border: Border.all(
                                        color: palette.card,
                                        width: 2,
                                      ),
                                    ),
                                  ),
                                ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 14),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                conversation.otherProfileFullName,
                                style: Theme.of(context).textTheme.titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w700),
                              ),
                              const SizedBox(height: 3),
                              Text(
                                conversation.lastMessagePreview,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: palette.textSecondary,
                                  fontSize: 13,
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 8),
                        Text(
                          formatInZone(conversation.lastMessageAt, 'Hm'),
                          style: TextStyle(
                            fontSize: 11,
                            fontWeight: FontWeight.w600,
                            color: palette.kumkum,
                          ),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          );
        },
      ),
    );
  }
}
