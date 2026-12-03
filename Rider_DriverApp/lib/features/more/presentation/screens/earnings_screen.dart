import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../widgets/driver_detail_scaffold.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../../dashboard/domain/dashboard_models.dart';
import '../../../trips/domain/booking_details.dart';
import '../../../../core/timezone/app_date_time.dart';

class EarningsScreen extends ConsumerStatefulWidget {
  const EarningsScreen({super.key});

  @override
  ConsumerState<EarningsScreen> createState() => _EarningsScreenState();
}

class _EarningsScreenState extends ConsumerState<EarningsScreen> {
  Future<_EarningsData>? _future;

  Future<_EarningsData> _load(String driverId) async {
    final repo = ref.read(dashboardRepositoryProvider);
    final results = await Future.wait([
      repo.fetchEarnings(driverId),
      repo.fetchDriverPayments(driverId),
      repo.fetchDriverBookings(driverId),
    ]);
    final bookings = results[2] as BookingList;
    return _EarningsData(
      earnings: results[0] as EarningsSummary,
      payments: results[1] as List<DriverPaymentRecord>,
      bookingsByRideId: {
        for (final booking in [
          ...bookings.activeBookings,
          ...bookings.tripHistory,
        ])
          booking.rideId: booking,
      },
    );
  }

  Future<void> _refresh(String driverId) async {
    final next = _load(driverId);
    setState(() => _future = next);
    await next;
  }

  @override
  Widget build(BuildContext context) {
    final driverId = ref.watch(authStateProvider).driverId;
    final palette = context.palette;
    if (driverId == null) {
      return const DriverDetailScaffold(
        title: 'Earnings',
        subtitle: 'Daily, weekly and monthly payouts',
        icon: Icons.bar_chart_rounded,
        child: Center(child: Text('Not authenticated')),
      );
    }

    _future ??= _load(driverId);

    return DriverDetailScaffold(
      title: 'Earnings',
      subtitle: 'Daily, weekly and monthly payouts',
      icon: Icons.bar_chart_rounded,
      accent: palette.success,
      child: FutureBuilder<_EarningsData>(
        future: _future,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return AppScrollView(
              padding: DriverDetailScaffold.listPadding(context),
              children: const [
                SkeletonCard(height: 100),
                SizedBox(height: 12),
                SkeletonCard(height: 220),
              ],
            );
          }
          if (snapshot.hasError) {
            return AppErrorState(
              message: 'Failed to load earnings. Please try again.',
              onRetry: () => _refresh(driverId),
            );
          }

          final data = snapshot.data!;
          final totalEarned = data.payments.fold<double>(0, (sum, p) => sum + (p.amount?.amount ?? 0));
          final earnedCode = data.payments.map((p) => p.amount?.code).whereType<String>().firstOrNull;

          return RefreshIndicator(
            onRefresh: () => _refresh(driverId),
            child: AppScrollView(
            padding: DriverDetailScaffold.listPadding(context),
            children: [
              Row(
                children: [
                  _SummaryCard(
                    label: 'Today',
                    amount: data.earnings.daily,
                    color: palette.primary,
                  ),
                  const SizedBox(width: 10),
                  _SummaryCard(
                    label: 'This Week',
                    amount: data.earnings.weekly,
                    color: palette.success,
                  ),
                  const SizedBox(width: 10),
                  _SummaryCard(
                    label: 'This Month',
                    amount: data.earnings.monthly,
                    color: palette.warning,
                  ),
                ],
              ),
              const SizedBox(height: 14),
              AppCard(
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Total Earned',
                            style: TextStyle(
                              color: palette.textSecondary,
                              fontSize: 13,
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            Money.formatValue(totalEarned, earnedCode, decimalDigits: 0),
                            style: TextStyle(
                              fontSize: 34,
                              fontWeight: FontWeight.w900,
                              color: palette.success,
                            ),
                          ),
                          Text(
                            '${data.payments.length} completed trip${data.payments.length != 1 ? 's' : ''}',
                            style: TextStyle(
                              color: palette.textSecondary,
                              fontSize: 12,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Icon(
                      Icons.account_balance_wallet_outlined,
                      size: 48,
                      color: palette.success,
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 14),
              _EarningsDonutChart(
                daily: data.earnings.daily,
                weekly: data.earnings.weekly,
                monthly: data.earnings.monthly,
              ),
              const SizedBox(height: 20),
              Row(
                children: [
                  Expanded(
                    child: Text(
                      'Payment History',
                      style: TextStyle(
                        color: palette.textPrimary,
                        fontSize: 18,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                  ),
                  Text(
                    'Completed rides',
                    style: TextStyle(
                      color: palette.textSecondary,
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              if (data.payments.isEmpty)
                AppCard(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 24),
                    child: Column(
                      children: [
                        Icon(Icons.receipt_long_outlined, size: 48, color: Colors.grey.shade400),
                        const SizedBox(height: 8),
                        Text(
                          'No payments yet',
                          style: TextStyle(color: palette.textSecondary),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          'Complete trips to start earning.',
                          style: TextStyle(
                            color: palette.textMuted,
                            fontSize: 12,
                          ),
                        ),
                      ],
                    ),
                  ),
                )
              else
                for (final payment in data.payments)
                  _PaymentRow(
                    payment: payment,
                    booking: payment.rideId == null
                        ? null
                        : data.bookingsByRideId[payment.rideId],
                  ),
            ],
            ),
          );
        },
      ),
    );
  }
}

class _EarningsData {
  const _EarningsData({
    required this.earnings,
    required this.payments,
    required this.bookingsByRideId,
  });

  final EarningsSummary earnings;
  final List<DriverPaymentRecord> payments;
  final Map<String, BookingDetails> bookingsByRideId;
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({required this.label, required this.amount, required this.color});

  final String label;
  final Money? amount;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: color.withOpacity(0.10),
          borderRadius: BorderRadius.circular(12),
          border: Border.all(color: color.withOpacity(0.25)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              label,
              style: TextStyle(
                fontSize: 11,
                color: color,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              Money.formatOrZero(amount, decimalDigits: 0),
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w900, color: color),
            ),
          ],
        ),
      ),
    );
  }
}

class _PaymentRow extends StatelessWidget {
  const _PaymentRow({required this.payment, this.booking});

  final DriverPaymentRecord payment;
  final BookingDetails? booking;

  @override
  Widget build(BuildContext context) {
    final date = payment.createdAt;
    final dateStr = date != null
        ? formatInZone(date, 'd/M/yyyy  HH:mm')
        : 'Date unavailable';
    final reference = _shortReference(payment.rideId ?? payment.id);
    final palette = context.palette;
    final pickup = booking?.pickupLocation;
    final drop = booking?.dropLocation;
    final hasRoute =
        (pickup != null && pickup.trim().isNotEmpty) ||
        (drop != null && drop.trim().isNotEmpty);

    return AppCard(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(14),
      child: Column(
        children: [
          Row(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: palette.success.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(
                  Icons.payments_rounded,
                  color: palette.success,
                  size: 22,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      booking?.vehicleType == null
                          ? 'Ride payment'
                          : '${booking!.vehicleType} ride',
                      style: TextStyle(
                        color: palette.textPrimary,
                        fontSize: 15,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      dateStr,
                      style: TextStyle(
                        color: palette.textSecondary,
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
              Column(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Text(
                    Money.formatOrZero(payment.amount, decimalDigits: 0),
                    style: TextStyle(
                      fontSize: 20,
                      fontWeight: FontWeight.w900,
                      color: palette.success,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                    decoration: BoxDecoration(
                      color: palette.success.withValues(alpha: 0.10),
                      borderRadius: BorderRadius.circular(6),
                    ),
                    child: Text(
                      'Paid',
                      style: TextStyle(
                        color: palette.success,
                        fontSize: 11,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
          if (hasRoute) ...[
            const Divider(height: 22),
            _TripLocationLine(
              icon: Icons.radio_button_checked,
              color: palette.success,
              label: 'Pickup',
              text: pickup ?? 'Pickup location unavailable',
            ),
            const SizedBox(height: 10),
            _TripLocationLine(
              icon: Icons.location_on_rounded,
              color: palette.error,
              label: 'Drop',
              text: drop ?? 'Drop location unavailable',
            ),
          ],
          if (booking != null) ...[
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                if (booking!.distanceKm != null)
                  _TripChip(
                    icon: Icons.route_rounded,
                    text: '${booking!.distanceKm!.toStringAsFixed(1)} km',
                  ),
                if (booking!.vehicleNumber != null)
                  _TripChip(
                    icon: Icons.confirmation_number_outlined,
                    text: booking!.vehicleNumber!,
                  ),
                if (booking!.status.isNotEmpty)
                  _TripChip(
                    icon: Icons.verified_outlined,
                    text: booking!.status.replaceAll('_', ' '),
                  ),
              ],
            ),
          ],
          const Divider(height: 22),
          Row(
            children: [
              Icon(Icons.receipt_long_outlined, size: 16, color: palette.textMuted),
              const SizedBox(width: 8),
              Text(
                'Reference',
                style: TextStyle(
                  color: palette.textSecondary,
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const Spacer(),
              Flexible(
                child: Text(
                  reference,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  textAlign: TextAlign.right,
                  style: TextStyle(
                    color: palette.textMuted,
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  String _shortReference(String value) {
    if (value.isEmpty) return 'Not available';
    if (value.length <= 12) return value;
    return '${value.substring(0, 4)}...${value.substring(value.length - 6)}';
  }
}

class _TripLocationLine extends StatelessWidget {
  const _TripLocationLine({
    required this.icon,
    required this.color,
    required this.label,
    required this.text,
  });

  final IconData icon;
  final Color color;
  final String label;
  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, color: color, size: 18),
        const SizedBox(width: 8),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                style: TextStyle(
                  color: palette.textSecondary,
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(height: 1),
              Text(
                text,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 13,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _TripChip extends StatelessWidget {
  const _TripChip({required this.icon, required this.text});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
      decoration: BoxDecoration(
        color: palette.primarySoft.withValues(alpha: 0.62),
        borderRadius: BorderRadius.circular(7),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: palette.primary),
          const SizedBox(width: 5),
          Text(
            text,
            style: TextStyle(
              color: palette.primaryDark,
              fontSize: 11,
              fontWeight: FontWeight.w800,
            ),
          ),
        ],
      ),
    );
  }
}

// ── Earnings visualisation ────────────────────────────────────────────────────

class _EarningsDonutChart extends StatelessWidget {
  const _EarningsDonutChart({
    required this.daily,
    required this.weekly,
    required this.monthly,
  });

  final Money? daily;
  final Money? weekly;
  final Money? monthly;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final code = (monthly ?? weekly ?? daily)?.code;
    final dailyValue = daily?.amount ?? 0;
    final weeklyValue = weekly?.amount ?? 0;
    final monthlyValue = monthly?.amount ?? 0;

    // Incremental slices so they add up to the monthly total.
    final today = dailyValue.clamp(0.0, double.infinity);
    final restWeek = (weeklyValue - dailyValue).clamp(0.0, double.infinity);
    final restMonth = (monthlyValue - weeklyValue).clamp(0.0, double.infinity);
    final total = today + restWeek + restMonth;

    final segments = [
      _DonutSegment(value: today, color: palette.success),
      _DonutSegment(value: restWeek, color: palette.primary),
      _DonutSegment(value: restMonth, color: palette.warning),
    ];

    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Earnings Breakdown',
            style: TextStyle(
              color: palette.textPrimary,
              fontSize: 15,
              fontWeight: FontWeight.w900,
            ),
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              SizedBox(
                width: 130,
                height: 130,
                child: CustomPaint(
                  painter: total == 0
                      ? _EmptyDonutPainter(color: palette.border)
                      : _DonutPainter(segments: segments, total: total),
                  child: Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          Money.formatValue(monthlyValue, code, decimalDigits: 0),
                          style: TextStyle(
                            fontSize: 15,
                            fontWeight: FontWeight.w900,
                            color: palette.textPrimary,
                          ),
                        ),
                        Text(
                          'this month',
                          style: TextStyle(
                            fontSize: 10,
                            color: palette.textSecondary,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 20),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    _LegendRow(
                      color: palette.success,
                      label: 'Today',
                      amount: dailyValue,
                      currencyCode: code,
                      total: total,
                    ),
                    const SizedBox(height: 14),
                    _LegendRow(
                      color: palette.primary,
                      label: 'Rest of\nweek',
                      amount: restWeek,
                      currencyCode: code,
                      total: total,
                    ),
                    const SizedBox(height: 14),
                    _LegendRow(
                      color: palette.warning,
                      label: 'Rest of\nmonth',
                      amount: restMonth,
                      currencyCode: code,
                      total: total,
                    ),
                  ],
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _LegendRow extends StatelessWidget {
  const _LegendRow({
    required this.color,
    required this.label,
    required this.amount,
    required this.total,
    this.currencyCode,
  });

  final Color color;
  final String label;
  final double amount;
  final double total;
  final String? currencyCode;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final pct = total > 0 ? (amount / total).clamp(0.0, 1.0) : 0.0;
    return Row(
      children: [
        Container(width: 10, height: 10, decoration: BoxDecoration(color: color, shape: BoxShape.circle)),
        const SizedBox(width: 8),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Text(
                    label,
                    style: TextStyle(
                      color: palette.textSecondary,
                      fontSize: 11,
                      fontWeight: FontWeight.w600,
                      height: 1.2,
                    ),
                  ),
                  const Spacer(),
                  Text(
                    Money.formatValue(amount, currencyCode, decimalDigits: 0),
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontSize: 12,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 4),
              ClipRRect(
                borderRadius: BorderRadius.circular(4),
                child: LinearProgressIndicator(
                  value: pct,
                  minHeight: 5,
                  backgroundColor: color.withValues(alpha: 0.15),
                  valueColor: AlwaysStoppedAnimation<Color>(color),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _DonutSegment {
  const _DonutSegment({required this.value, required this.color});
  final double value;
  final Color color;
}

class _DonutPainter extends CustomPainter {
  const _DonutPainter({required this.segments, required this.total});

  final List<_DonutSegment> segments;
  final double total;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = (size.width / 2) - 11;
    const strokeWidth = 18.0;
    const gapRad = 0.04;

    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth
      ..strokeCap = StrokeCap.round;

    double startAngle = -math.pi / 2;

    for (final seg in segments) {
      if (seg.value <= 0) continue;
      final sweep = (seg.value / total) * 2 * math.pi - gapRad;
      if (sweep <= 0) continue;
      paint.color = seg.color;
      canvas.drawArc(
        Rect.fromCircle(center: center, radius: radius),
        startAngle + gapRad / 2,
        sweep,
        false,
        paint,
      );
      startAngle += sweep + gapRad;
    }
  }

  @override
  bool shouldRepaint(_DonutPainter old) =>
      old.total != total || old.segments.length != segments.length;
}

class _EmptyDonutPainter extends CustomPainter {
  const _EmptyDonutPainter({required this.color});
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = (size.width / 2) - 11;
    canvas.drawCircle(
      center,
      radius,
      Paint()
        ..style = PaintingStyle.stroke
        ..strokeWidth = 18
        ..color = color,
    );
  }

  @override
  bool shouldRepaint(_EmptyDonutPainter old) => old.color != color;
}
