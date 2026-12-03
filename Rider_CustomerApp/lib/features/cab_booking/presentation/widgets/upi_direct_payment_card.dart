import 'package:flutter/material.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../domain/upi_pay_link.dart';

/// Payment card of a cash or UPI ride whose driver has a UPI ID, while the fare is still due: the amount, the driver's
/// UPI QR code and a "Pay ₹X by UPI" button that opens the rider's UPI app on the same `upi://pay` link. Nothing goes
/// through the payment gateway; the ride shows as paid once the driver confirms the payment.
class UpiDirectPaymentCard extends StatelessWidget {
  const UpiDirectPaymentCard({
    super.key,
    required this.amount,
    required this.upiId,
    required this.rideId,
    required this.onPay,
    this.driverName,
  });

  final double amount;
  final String upiId;
  final String rideId;
  final String? driverName;

  /// Opens the UPI link (the screen shows a message when no app can open it).
  final ValueChanged<Uri> onPay;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final formatted = '₹${amount.toStringAsFixed(0)}';
    final name = (driverName == null || driverName!.trim().isEmpty) ? UpiDirectPaymentStrings.driverFallback : driverName!.trim();
    final link = buildUpiPayUri(upiId: upiId, payeeName: name, amount: amount, rideId: rideId);
    return Container(
      key: const ValueKey(UpiPayConstants.cardKey),
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.warning.withValues(alpha: 0.30)),
      ),
      child: Column(
        children: [
          Text(
            UpiDirectPaymentStrings.title(formatted, name),
            style: TextStyle(fontSize: 18, fontWeight: FontWeight.w900, color: palette.textPrimary),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 6),
          Text(
            UpiDirectPaymentStrings.body,
            style: TextStyle(color: palette.textSecondary, fontSize: 13),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 14),
          Container(
            key: const ValueKey(UpiPayConstants.qrKey),
            padding: const EdgeInsets.all(10),
            // white in both themes so every UPI app can scan it
            decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(12)),
            child: QrImageView(
              data: link,
              size: UpiPayConstants.qrSize,
              backgroundColor: Colors.white,
              semanticsLabel: UpiDirectPaymentStrings.qrLabel,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            UpiDirectPaymentStrings.paysTo(upiId),
            style: TextStyle(color: palette.textSecondary, fontSize: 12, fontWeight: FontWeight.w600),
          ),
          const SizedBox(height: 14),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              key: const ValueKey(UpiPayConstants.payButtonKey),
              onPressed: () => onPay(Uri.parse(link)),
              style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
              icon: const Icon(Icons.qr_code_rounded),
              label: Text(UpiDirectPaymentStrings.payButton(formatted)),
            ),
          ),
          const SizedBox(height: 10),
          Text(
            UpiDirectPaymentStrings.waitingForDriver,
            style: TextStyle(color: palette.textSecondary, fontSize: 12),
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }
}
