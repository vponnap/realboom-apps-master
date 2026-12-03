import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../profile/presentation/widgets/profile_photo.dart';
import '../../providers/engagement_providers.dart';
import '../agent_request_withdraw.dart';
import '../widgets/agent_request_status_card.dart';

/// "My agent requests": every profile the member asked their agent about,
/// with the current status of each.
class AgentRequestsScreen extends ConsumerWidget {
  const AgentRequestsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final palette = context.palette;
    final requestsAsync = ref.watch(agentRequestsProvider);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.agentRequestsTitle, showBackButton: true),
      body: requestsAsync.when(
        loading: () => const AppSkeletonList(avatarSize: 52),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(agentRequestsProvider),
        ),
        data: (requests) {
          if (requests.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.userCircleCheck,
              title: l10n.agentRequestsEmptyTitle,
              subtitle: l10n.agentRequestsEmptySubtitle,
            );
          }
          return RefreshIndicator(
            onRefresh: () async => ref.refresh(agentRequestsProvider.future),
            child: ListView.separated(
              padding: const EdgeInsets.all(16),
              itemCount: requests.length,
              separatorBuilder: (_, _) => const SizedBox(height: 10),
              itemBuilder: (context, index) {
                final request = requests[index];
                return GestureDetector(
                  onTap: () => context.push('/profile/${request.profileId}'),
                  child: Container(
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: palette.card,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: palette.border),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            ProfilePhoto(
                              profileId: request.profileId,
                              photoId: request.primaryPhotoId,
                              size: 52,
                              borderRadius: BorderRadius.circular(26),
                            ),
                            const SizedBox(width: 14),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    request.fullName,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleSmall
                                        ?.copyWith(fontWeight: FontWeight.w700),
                                  ),
                                  if (request.city != null &&
                                      request.city!.isNotEmpty)
                                    Text(
                                      request.city!,
                                      style: TextStyle(
                                        color: palette.textSecondary,
                                      ),
                                    ),
                                ],
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 12),
                        AgentRequestStatusCard(request: request),
                        AgentRequestWithdrawAction(request: request),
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
