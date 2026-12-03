import 'package:flutter/material.dart';

import '../../../core/theme/app_theme.dart';
import '../../support/presentation/widgets/raise_ticket_form.dart';
import '../../support/support_constants.dart';
import '../cab_booking_constants.dart';

/// "Need help with this ride" (9.10): opens the help-desk ticket form about [rideId] (category RIDE, `rideId` sent
/// with POST /api/v1/helpdesk/tickets) and confirms once the ticket is created.
Future<void> openRideHelp(BuildContext context, {required String rideId}) async {
  final messenger = ScaffoldMessenger.maybeOf(context);
  final ticket = await showRaiseTicketSheet(context, rideId: rideId, category: TicketCategories.ride);
  if (ticket != null) {
    messenger?.showSnackBar(const SnackBar(content: Text(SupportStrings.created)));
  }
}

/// The "Need help with this ride" entry shown on the live ride, the ride summary and a trip of My Trips.
class NeedHelpWithRideButton extends StatelessWidget {
  const NeedHelpWithRideButton({super.key, required this.rideId, this.compact = false});

  final String rideId;

  /// A single text button (inside a panel) instead of the card.
  final bool compact;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    if (compact) {
      return TextButton.icon(
        key: const ValueKey('ride-help'),
        onPressed: () => openRideHelp(context, rideId: rideId),
        icon: Icon(Icons.support_agent_rounded, size: 18, color: palette.primary),
        label: Text(
          RideHelpStrings.button,
          style: TextStyle(color: palette.primary, fontWeight: FontWeight.w700, fontSize: 13),
        ),
      );
    }
    return Material(
      color: palette.primary.withValues(alpha: 0.08),
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        key: const ValueKey('ride-help'),
        onTap: () => openRideHelp(context, rideId: rideId),
        borderRadius: BorderRadius.circular(16),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
          child: Row(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(color: palette.primary, shape: BoxShape.circle),
                child: Icon(Icons.headset_mic_rounded, color: AppColors.white, size: 22),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      RideHelpStrings.button,
                      style: TextStyle(fontSize: 14, fontWeight: FontWeight.w800, color: palette.textPrimary),
                    ),
                    const SizedBox(height: 2),
                    Text(RideHelpStrings.subtitle, style: TextStyle(fontSize: 12, color: palette.textSecondary)),
                  ],
                ),
              ),
              Icon(Icons.chevron_right_rounded, color: palette.primary),
            ],
          ),
        ),
      ),
    );
  }
}
