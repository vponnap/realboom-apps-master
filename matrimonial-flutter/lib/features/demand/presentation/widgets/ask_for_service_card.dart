import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../profile/providers/my_profile_provider.dart';
import '../../domain/demand_place.dart';
import '../../providers/demand_vote_providers.dart';

/// "Ask for service here" on Home, only while the member's profile city is a
/// place no franchise serves for this app. One tap records the vote (intent
/// CUSTOMER); the card then thanks the member. Renders nothing otherwise,
/// including while loading, on any lookup failure and after a refused vote:
/// it never stands in the way of the rest of Home.
class AskForServiceCard extends ConsumerWidget {
  const AskForServiceCard({super.key});

  static const actionKey = Key('ask-for-service-action');

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(myProfileControllerProvider).value;
    final city = profile?.city?.trim() ?? '';
    if (profile == null || city.isEmpty) return const SizedBox.shrink();

    final DemandPlaceQuery query = (city: city, state: profile.state);
    final place = ref.watch(demandPlaceProvider(query)).value;
    if (place == null || !place.worthAsking) return const SizedBox.shrink();

    final DemandVoteKey key = (
      profileId: profile.id,
      locationId: place.locationId!,
    );
    final status = ref.watch(demandVoteProvider)[key] ?? DemandVoteStatus.idle;
    if (status == DemandVoteStatus.unavailable) return const SizedBox.shrink();

    final l10n = AppLocalizations.of(context);
    final palette = context.palette;
    final placeName = place.name!.trim();
    final sending = status == DemandVoteStatus.sending;

    return Padding(
      padding: const EdgeInsets.only(bottom: 20),
      child: Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(18),
          border: Border.all(color: palette.kumkum.withValues(alpha: 0.35)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(PhosphorIconsBold.megaphone, color: palette.kumkum),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    l10n.demandPromptTitle,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 6),
            Text(
              status == DemandVoteStatus.sent
                  ? l10n.demandPromptSent(placeName)
                  : l10n.demandPromptBody(placeName),
              style: TextStyle(color: palette.textSecondary, fontSize: 13),
            ),
            if (status == DemandVoteStatus.failed) ...[
              const SizedBox(height: 6),
              Text(
                l10n.demandPromptFailed,
                style: TextStyle(color: palette.error, fontSize: 12),
              ),
            ],
            if (status != DemandVoteStatus.sent) ...[
              const SizedBox(height: 10),
              OutlinedButton.icon(
                key: actionKey,
                onPressed: sending
                    ? null
                    : () => ref.read(demandVoteProvider.notifier).ask(key),
                icon: const Icon(PhosphorIconsBold.handPointing, size: 18),
                label: Text(
                  sending ? l10n.demandPromptSending : l10n.demandPromptAction,
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
