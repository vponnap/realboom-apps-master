import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/money/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../domain/map_models.dart';
import '../../domain/service_area.dart';
import '../../providers/demand_vote_provider.dart';
import '../fare_format.dart';

/// Banner telling the customer why this trip cannot be booked here
/// (not serviceable, pickup restricted, drop outside the area).
class ServiceAreaNotice extends StatelessWidget {
  const ServiceAreaNotice({super.key, required this.issue, this.serviceRequest});

  final ServiceAreaIssue issue;

  /// When set (a `RIDE_AREA_NOT_SERVED` refusal with a place), the notice
  /// offers "Ask for service here" for that place.
  final AreaServiceRequest? serviceRequest;

  static ({String title, String body, IconData icon}) contentFor(
          ServiceAreaIssue issue) =>
      switch (issue) {
        ServiceAreaIssue.notServiceable => (
            title: ServiceAreaStrings.notServiceableTitle,
            body: ServiceAreaStrings.notServiceableBody,
            icon: Icons.location_off_rounded,
          ),
        ServiceAreaIssue.pickupRestricted => (
            title: ServiceAreaStrings.pickupRestrictedTitle,
            body: ServiceAreaStrings.pickupRestrictedBody,
            icon: Icons.wrong_location_rounded,
          ),
        ServiceAreaIssue.dropOutsideArea => (
            title: ServiceAreaStrings.dropOutsideAreaTitle,
            body: ServiceAreaStrings.dropOutsideAreaBody,
            icon: Icons.not_listed_location_rounded,
          ),
      };

  @override
  Widget build(BuildContext context) {
    final content = contentFor(issue);
    return Semantics(
      liveRegion: true,
      container: true,
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: AppColors.error.withValues(alpha: 0.08),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: AppColors.error.withValues(alpha: 0.3)),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(content.icon, color: AppColors.error),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    content.title,
                    style: TextStyle(
                      color: AppColors.error,
                      fontWeight: FontWeight.w800,
                      fontSize: 14,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    content.body,
                    style: TextStyle(
                      color: context.palette.textSecondary,
                      fontSize: 12,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                  if (serviceRequest != null) ...[
                    const SizedBox(height: 10),
                    AskForServiceAction(request: serviceRequest!),
                  ],
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// "Ask for service here" for a place no franchise serves yet, then where
/// the request stands (sending, noted, failed with a retry).
class AskForServiceAction extends ConsumerWidget {
  const AskForServiceAction({super.key, required this.request});

  final AreaServiceRequest request;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final status = ref.watch(demandVoteProvider)[request] ?? DemandVoteStatus.idle;
    void ask() => ref.read(demandVoteProvider.notifier).ask(request);
    return switch (status) {
      DemandVoteStatus.sent => Text(
          ServiceAreaStrings.askForServiceSent,
          style: TextStyle(
            color: context.palette.textSecondary,
            fontSize: 12,
            fontWeight: FontWeight.w600,
          ),
        ),
      DemandVoteStatus.unavailable => Text(
          ServiceAreaStrings.askForServiceUnavailable,
          style: TextStyle(color: context.palette.textSecondary, fontSize: 12),
        ),
      DemandVoteStatus.sending => Text(
          ServiceAreaStrings.askForServiceSending,
          style: TextStyle(color: context.palette.textSecondary, fontSize: 12),
        ),
      DemandVoteStatus.idle || DemandVoteStatus.failed => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (status == DemandVoteStatus.failed)
              Text(
                ServiceAreaStrings.askForServiceFailed,
                style: TextStyle(color: AppColors.error, fontSize: 12),
              ),
            OutlinedButton.icon(
              onPressed: ask,
              icon: const Icon(Icons.campaign_rounded, size: 18),
              label: const Text(ServiceAreaStrings.askForService),
            ),
          ],
        ),
    };
  }
}

/// The zone and outside-area fee lines of a fare breakdown, each shown only
/// when greater than zero, plus the long-pickup notice when that fee can
/// apply. Renders nothing when there is nothing to show.
class FareAreaChargeLines extends StatelessWidget {
  const FareAreaChargeLines({super.key, required this.area});

  final FareAreaInfo area;

  /// The (label, amount) fee lines to show, in display order.
  static List<({String label, Money amount})> feeLines(FareAreaInfo area) => [
        if (area.hasZonePickupFee)
          (
            label: ServiceAreaStrings.zonePickupFee(area.pickupZoneName),
            amount: area.zonePickupFee!,
          ),
        if (area.hasZoneDropFee)
          (
            label: ServiceAreaStrings.zoneDropFee(area.dropZoneName),
            amount: area.zoneDropFee!,
          ),
        if (area.hasOutsideAreaFee)
          (
            label: ServiceAreaStrings.outsideAreaFee(
              area.outsideAreaKm != null && area.outsideAreaKm! > 0
                  ? formatKm(area.outsideAreaKm!)
                  : null,
            ),
            amount: area.outsideAreaFee!,
          ),
      ];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final lines = feeLines(area);
    if (lines.isEmpty && !area.hasLongPickupFee) {
      return const SizedBox.shrink();
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final line in lines) ...[
          const SizedBox(height: 8),
          Row(
            children: [
              Expanded(
                child: Text(
                  line.label,
                  style: TextStyle(
                    fontSize: 13,
                    color: palette.textSecondary,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
              Text(
                formatFare(line.amount.value),
                style: TextStyle(
                  fontWeight: FontWeight.w800,
                  color: palette.textPrimary,
                ),
              ),
            ],
          ),
        ],
        if (area.hasLongPickupFee) ...[
          const SizedBox(height: 8),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(Icons.info_outline_rounded,
                  size: 14, color: palette.textMuted),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  ServiceAreaStrings.longPickupNotice(
                      formatFare(area.longPickupFeeMax!.value)),
                  style: TextStyle(
                    fontSize: 11,
                    color: palette.textMuted,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ),
            ],
          ),
        ],
      ],
    );
  }
}
