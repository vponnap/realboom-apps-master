import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/agent_request.dart';

/// Status of one agent request, with the meeting date and venue once the
/// agent has arranged a meeting. Shown on the profile detail (in place of the
/// interest status) and in the "My agent requests" list.
class AgentRequestStatusCard extends StatelessWidget {
  const AgentRequestStatusCard({super.key, required this.request});

  final AgentRequest request;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final showMeeting = request.status == AgentRequestStatus.meeting;
    final meetingAt = showMeeting
        ? formatInZone(
            request.meetingAt,
            'd MMM y, h:mm a',
            locale: Localizations.localeOf(context).toString(),
          )
        : '';
    final venue = showMeeting ? request.meetingVenue : null;

    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: palette.pasupuSoft,
        borderRadius: BorderRadius.circular(14),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(PhosphorIconsBold.userCircleCheck, color: palette.kumkum),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  l10n.agentRequestStatusTitle(request.status.label(l10n)),
                  style: Theme.of(
                    context,
                  ).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                ),
              ),
            ],
          ),
          if (meetingAt.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(
              l10n.agentMeetingAt(meetingAt),
              style: TextStyle(color: palette.textSecondary),
            ),
          ],
          if (venue != null && venue.isNotEmpty) ...[
            const SizedBox(height: 4),
            Text(
              l10n.agentMeetingVenue(venue),
              style: TextStyle(color: palette.textSecondary),
            ),
          ],
        ],
      ),
    );
  }
}
