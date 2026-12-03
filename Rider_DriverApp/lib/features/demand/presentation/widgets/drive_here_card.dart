import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../demand_constants.dart';
import '../../providers/drive_here_provider.dart';

/// "Want to drive here?" on the dashboard, only while the driver is in a place
/// no franchise runs rides in. One tap records the vote (intent PROVIDER); the
/// card then thanks the driver. Renders nothing otherwise.
class DriveHereCard extends ConsumerWidget {
  const DriveHereCard({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final prompt = ref.watch(drivePromptProvider);
    final place = prompt.place?.name ?? '';
    if (prompt.status == DrivePromptStatus.hidden || place.isEmpty) {
      return const SizedBox.shrink();
    }
    final p = context.palette;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: p.card,
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: p.secondary.withValues(alpha: 0.4)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(Icons.campaign_rounded, color: p.secondary),
                const SizedBox(width: 8),
                Text(DrivePromptStrings.title,
                    style: TextStyle(color: p.textPrimary, fontSize: 16, fontWeight: FontWeight.w800)),
              ],
            ),
            const SizedBox(height: 6),
            Text(
              prompt.status == DrivePromptStatus.sent ? DrivePromptStrings.sent(place) : DrivePromptStrings.body(place),
              style: TextStyle(color: p.textSecondary, fontSize: 13),
            ),
            if (prompt.status == DrivePromptStatus.failed) ...[
              const SizedBox(height: 6),
              Text(DrivePromptStrings.failed, style: TextStyle(color: p.error, fontSize: 12)),
            ],
            if (prompt.status != DrivePromptStatus.sent) ...[
              const SizedBox(height: 10),
              OutlinedButton.icon(
                key: const Key('drive-here-action'),
                onPressed: prompt.status == DrivePromptStatus.sending
                    ? null
                    : () => ref.read(drivePromptProvider.notifier).askToDrive(),
                icon: const Icon(Icons.how_to_reg_rounded, size: 18),
                label: Text(prompt.status == DrivePromptStatus.sending ? DrivePromptStrings.sending : DrivePromptStrings.action),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
