import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/monetization.dart';
import '../../domain/plan_helpers.dart';
import '../../providers/monetization_providers.dart';

/// Every plan the member has had and what they used during it. Renders nothing
/// while loading, on error, or when there is no history, like the web store.
class PlanHistorySection extends ConsumerWidget {
  const PlanHistorySection({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final entries = ref.watch(planHistoryProvider).value ?? const [];
    if (entries.isEmpty) return const SizedBox.shrink();
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    return Padding(
      padding: const EdgeInsets.only(top: 24),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.planHistoryTitle,
            style: TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w700,
              color: palette.textPrimary,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            l10n.planHistorySubtitle,
            style: TextStyle(color: palette.textMuted),
          ),
          const SizedBox(height: 12),
          for (final entry in entries) PlanHistoryCard(entry: entry),
        ],
      ),
    );
  }
}

/// The usage lines shown for one past or current plan.
List<String> planHistoryFacts(PlanHistoryEntry e, AppLocalizations l10n) => [
  if (e.amount != null)
    l10n.planHistoryPaid(formatPlanMoney(e.amount!)),
  if (e.contactViewsUnlimited)
    l10n.planHistoryContactsUnlimited(e.contactViewsUsed)
  else
    l10n.planHistoryContactsOf(e.contactViewsUsed, e.contactViewsIncluded),
  l10n.planHistoryInterests(e.interestsSent),
  l10n.planHistoryMessages(e.messagesSent),
  l10n.planHistoryViews(e.profileViewsReceived),
  l10n.planHistorySaved(e.profilesSaved),
  l10n.planHistorySearches(e.premiumSearches),
];

class PlanHistoryCard extends StatelessWidget {
  const PlanHistoryCard({super.key, required this.entry});

  final PlanHistoryEntry entry;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(
          color: entry.current ? palette.kumkum : palette.border,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  entry.planName,
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
              ),
              Text(
                entry.status.label(l10n),
                style: TextStyle(color: palette.textMuted, fontSize: 12),
              ),
            ],
          ),
          const SizedBox(height: 4),
          Text(
            l10n.planHistoryPeriod(
              formatInZone(entry.startedAt, 'yMMMd'),
              formatInZone(entry.expiresAt, 'yMMMd'),
            ),
            style: TextStyle(color: palette.textMuted, fontSize: 12.5),
          ),
          const SizedBox(height: 8),
          for (final fact in planHistoryFacts(entry, l10n))
            Padding(
              padding: const EdgeInsets.only(top: 2),
              child: Text(fact, style: const TextStyle(fontSize: 13)),
            ),
        ],
      ),
    );
  }
}
