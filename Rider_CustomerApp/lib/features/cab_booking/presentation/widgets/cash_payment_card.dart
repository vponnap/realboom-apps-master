import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';

/// Payment card of a cash ride on the ride summary: "Pay ₹X in cash to your
/// driver" until the driver confirms the cash, then "Paid in cash".
class CashPaymentCard extends StatelessWidget {
  const CashPaymentCard({
    super.key,
    required this.amount,
    required this.paid,
    this.upi = false,
  });

  final double amount;

  /// The driver has confirmed the cash (ride PAYMENT_COMPLETED / CLOSED, or payment status COMPLETED).
  final bool paid;

  /// A UPI ride (paid to the driver's own UPI id): the paid state does not say "in cash".
  final bool upi;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final formatted = '₹${amount.toStringAsFixed(0)}';
    final accent = paid ? AppColors.success : palette.warning;
    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: accent.withValues(alpha: 0.30)),
      ),
      child: Column(
        children: [
          Container(
            width: 52,
            height: 52,
            decoration: BoxDecoration(
              color: accent.withValues(alpha: 0.10),
              shape: BoxShape.circle,
            ),
            child: Icon(
              paid ? Icons.check_circle_rounded : Icons.currency_rupee_rounded,
              color: accent,
              size: 28,
            ),
          ),
          const SizedBox(height: 12),
          Text(
            paid
                ? (upi ? UpiDirectPaymentStrings.paidTitle : CashPaymentStrings.paidInCashTitle)
                : CashPaymentStrings.payInCashTitle(formatted),
            style: TextStyle(
              fontSize: 18,
              fontWeight: FontWeight.w900,
              color: accent,
            ),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 6),
          Text(
            paid ? CashPaymentStrings.paidInCashBody(formatted) : CashPaymentStrings.payInCashBody,
            style: TextStyle(color: palette.textSecondary, fontSize: 13),
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }
}
