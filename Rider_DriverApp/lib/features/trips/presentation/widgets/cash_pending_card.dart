import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/booking_details.dart';
import '../cash_pending_strings.dart';

/// Home-screen card for a finished cash ride whose cash is not confirmed yet: the ride stays PAYMENT_PENDING (the
/// customer's trip is not closed) until the driver opens the summary again and confirms the cash.
class CashPendingCard extends StatelessWidget {
  const CashPendingCard({super.key, required this.booking});

  final BookingDetails booking;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final amount = Money.formatOrZero(booking.totalAmount ?? booking.fareAmount, decimalDigits: 0);
    return Material(
      key: const ValueKey(CashPendingStrings.cardKey),
      color: palette.warning.withValues(alpha: 0.10),
      borderRadius: BorderRadius.circular(AppRadius.lg),
      child: InkWell(
        borderRadius: BorderRadius.circular(AppRadius.lg),
        onTap: () => context.push('/trip-summary', extra: booking.toRideRequest()),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            children: [
              Icon(Icons.payments_outlined, color: palette.warning),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      CashPendingStrings.title,
                      style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w900, fontSize: 14),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      CashPendingStrings.body(amount, booking.dropLocation),
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(color: palette.textSecondary, fontSize: 12),
                    ),
                  ],
                ),
              ),
              Text(
                CashPendingStrings.action,
                style: TextStyle(color: palette.primary, fontWeight: FontWeight.w800),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
