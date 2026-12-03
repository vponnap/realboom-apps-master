import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../../core/models/money.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../../dashboard/domain/dashboard_models.dart';

class DriverPerformanceScreen extends ConsumerWidget {
  const DriverPerformanceScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final driverId = ref.watch(authStateProvider).driverId;
    final palette = context.palette;

    return Scaffold(
      backgroundColor: palette.background,
      body: driverId == null
          ? const Center(child: Text('Driver profile is not ready.'))
          : FutureBuilder<DriverPerformanceData>(
              future: ref
                  .read(dashboardRepositoryProvider)
                  .fetchDriverPerformance(driverId),
              builder: (context, snapshot) {
                final loading =
                    snapshot.connectionState != ConnectionState.done;
                final data = snapshot.data ?? const DriverPerformanceData();

                return CustomScrollView(
                  slivers: [
                    // ── Gradient hero header ──────────────────────────────
                    SliverToBoxAdapter(
                      child: _HeroHeader(data: data, loading: loading),
                    ),

                    if (snapshot.hasError)
                      SliverFillRemaining(
                        child: Center(
                          child: Padding(
                            padding: const EdgeInsets.all(32),
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(Icons.error_outline_rounded,
                                    size: 48,
                                    color: palette.textMuted),
                                const SizedBox(height: 12),
                                Text(
                                  'Unable to load performance data',
                                  style: TextStyle(
                                      color: palette.textSecondary,
                                      fontWeight: FontWeight.w600),
                                ),
                              ],
                            ),
                          ),
                        ),
                      )
                    else ...[
                      // ── Stats row ──────────────────────────────────────
                      SliverToBoxAdapter(
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(16, 20, 16, 0),
                          child: _StatsRow(data: data),
                        ),
                      ),

                      // ── Acceptance rate ────────────────────────────────
                      SliverToBoxAdapter(
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
                          child: _AcceptanceCard(data: data),
                        ),
                      ),

                      // ── Customer Feedback ──────────────────────────────
                      SliverToBoxAdapter(
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(16, 24, 16, 10),
                          child: _SectionHeader(
                            icon: Icons.rate_review_outlined,
                            title: 'Customer Feedback',
                            count: data.recentFeedback.length,
                            color: AppColors.ratingGold,
                          ),
                        ),
                      ),

                      if (data.recentFeedback.isEmpty)
                        SliverToBoxAdapter(
                          child: Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 16),
                            child: _EmptyState(
                                icon: Icons.star_outline_rounded,
                                message: 'No customer feedback yet'),
                          ),
                        )
                      else
                        SliverList.separated(
                          itemCount: data.recentFeedback.length,
                          separatorBuilder: (_, __) =>
                              const SizedBox(height: 10),
                          itemBuilder: (context, i) => Padding(
                            padding:
                                const EdgeInsets.symmetric(horizontal: 16),
                            child: _FeedbackCard(item: data.recentFeedback[i]),
                          ),
                        ),

                      // ── Missed / Declined ──────────────────────────────
                      SliverToBoxAdapter(
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(16, 24, 16, 10),
                          child: _SectionHeader(
                            icon: Icons.do_not_disturb_alt_outlined,
                            title: 'Missed & Declined Rides',
                            count: data.recentRequestEvents.length,
                            color: AppColors.error,
                          ),
                        ),
                      ),

                      if (data.recentRequestEvents.isEmpty)
                        SliverToBoxAdapter(
                          child: Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 16),
                            child: _EmptyState(
                                icon: Icons.check_circle_outline_rounded,
                                message: 'No missed or declined rides'),
                          ),
                        )
                      else
                        SliverList.separated(
                          itemCount: data.recentRequestEvents.length,
                          separatorBuilder: (_, __) =>
                              const SizedBox(height: 10),
                          itemBuilder: (context, i) => Padding(
                            padding:
                                const EdgeInsets.symmetric(horizontal: 16),
                            child: _RequestEventCard(
                                item: data.recentRequestEvents[i]),
                          ),
                        ),

                      // DriverShell's outer Scaffold already reserves space
                      // above its bottomNavigationBar for this body.
                      const SliverToBoxAdapter(child: SizedBox(height: 24)),
                    ],
                  ],
                );
              },
            ),
    );
  }
}

// ── Gradient hero header ─────────────────────────────────────────────────────

class _HeroHeader extends StatelessWidget {
  const _HeroHeader({required this.data, required this.loading});

  final DriverPerformanceData data;
  final bool loading;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final size = MediaQuery.of(context).size;

    return SizedBox(
      height: size.height * 0.36,
      child: Stack(
        children: [
          // Gradient background
          Positioned.fill(
            child: Container(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  colors: [palette.primaryDark, palette.primary],
                  begin: Alignment.topLeft,
                  end: Alignment.bottomRight,
                ),
              ),
            ),
          ),

          // Decorative circles
          Positioned(
              top: -40, right: -40, child: _Bubble(180, 0.07)),
          Positioned(
              bottom: 30, left: -20, child: _Bubble(100, 0.05)),
          Positioned(
              top: 60, right: 60, child: _Bubble(50, 0.08)),

          SafeArea(
            bottom: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(20, 12, 20, 0),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  // Back button + title row
                  Row(
                    children: [
                      GestureDetector(
                        onTap: () => Navigator.of(context).maybePop(),
                        child: Container(
                          width: 38,
                          height: 38,
                          decoration: BoxDecoration(
                            color: Colors.white.withValues(alpha: 0.15),
                            shape: BoxShape.circle,
                          ),
                          child: const Icon(Icons.arrow_back_rounded,
                              color: Colors.white, size: 18),
                        ),
                      ),
                      const SizedBox(width: 12),
                      const Text(
                        'Performance',
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: 20,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ],
                  ),

                  const Spacer(),

                  // Rating hero
                  if (loading)
                    const Center(
                      child: CircularProgressIndicator(
                          color: Colors.white, strokeWidth: 2.5),
                    )
                  else
                    Row(
                      crossAxisAlignment: CrossAxisAlignment.end,
                      children: [
                        // Big rating
                        Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Row(
                              crossAxisAlignment: CrossAxisAlignment.center,
                              children: [
                                Icon(Icons.star_rounded,
                                    color: palette.ratingGold, size: 40),
                                const SizedBox(width: 6),
                                Text(
                                  data.averageRating == 0
                                      ? '--'
                                      : data.averageRating.toStringAsFixed(1),
                                  style: const TextStyle(
                                    color: Colors.white,
                                    fontSize: 46,
                                    fontWeight: FontWeight.w900,
                                    height: 1,
                                  ),
                                ),
                                const Text(
                                  ' / 5',
                                  style: TextStyle(
                                    color: Colors.white54,
                                    fontSize: 16,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 6),
                            _StarRow(rating: data.averageRating),
                            const SizedBox(height: 6),
                            Text(
                              data.feedbackCount == 0
                                  ? 'No ratings yet'
                                  : '${data.feedbackCount} customer rating${data.feedbackCount == 1 ? '' : 's'}',
                              style: const TextStyle(
                                color: Colors.white70,
                                fontSize: 13,
                                fontWeight: FontWeight.w500,
                              ),
                            ),
                          ],
                        ),

                        const Spacer(),

                        // Acceptance rate arc
                        _AcceptanceArc(rate: data.acceptanceRate),
                      ],
                    ),

                  const SizedBox(height: 24),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _StarRow extends StatelessWidget {
  const _StarRow({required this.rating});
  final double rating;

  @override
  Widget build(BuildContext context) {
    final gold = context.palette.ratingGold;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: List.generate(5, (i) {
        final filled = rating >= i + 1;
        final half = !filled && rating > i;
        return Icon(
          half
              ? Icons.star_half_rounded
              : filled
                  ? Icons.star_rounded
                  : Icons.star_border_rounded,
          color: gold,
          size: 18,
        );
      }),
    );
  }
}

class _AcceptanceArc extends StatelessWidget {
  const _AcceptanceArc({required this.rate});
  final double rate;

  @override
  Widget build(BuildContext context) {
    final pct = (rate / 100).clamp(0.0, 1.0);
    return SizedBox(
      width: 90,
      height: 90,
      child: Stack(
        alignment: Alignment.center,
        children: [
          CustomPaint(
            size: const Size(90, 90),
            painter: _ArcPainter(progress: pct, color: context.palette.ratingGold),
          ),
          Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(
                '${rate.toStringAsFixed(0)}%',
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 22,
                  fontWeight: FontWeight.w900,
                  height: 1,
                ),
              ),
              const Text(
                'accepted',
                style: TextStyle(
                  color: Colors.white70,
                  fontSize: 10,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _ArcPainter extends CustomPainter {
  const _ArcPainter({required this.progress, required this.color});
  final double progress;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = size.width / 2 - 6;
    const startAngle = -math.pi * 0.75;
    const sweepFull = math.pi * 1.5;

    // Track
    canvas.drawArc(
      Rect.fromCircle(center: center, radius: radius),
      startAngle,
      sweepFull,
      false,
      Paint()
        ..color = Colors.white.withValues(alpha: 0.20)
        ..strokeWidth = 7
        ..style = PaintingStyle.stroke
        ..strokeCap = StrokeCap.round,
    );

    // Progress
    if (progress > 0) {
      canvas.drawArc(
        Rect.fromCircle(center: center, radius: radius),
        startAngle,
        sweepFull * progress,
        false,
        Paint()
          ..color = color
          ..strokeWidth = 7
          ..style = PaintingStyle.stroke
          ..strokeCap = StrokeCap.round,
      );
    }
  }

  @override
  bool shouldRepaint(_ArcPainter old) =>
      old.progress != progress || old.color != color;
}

// ── Stats row ────────────────────────────────────────────────────────────────

class _StatsRow extends StatelessWidget {
  const _StatsRow({required this.data});
  final DriverPerformanceData data;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: _StatCard(
            icon: Icons.check_circle_outline_rounded,
            label: 'Completed',
            value: '${data.completedTrips}',
            color: AppColors.statusGreen,
          ),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: _StatCard(
            icon: Icons.schedule_rounded,
            label: 'Missed',
            value: '${data.missedRides}',
            color: AppColors.error,
          ),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: _StatCard(
            icon: Icons.cancel_outlined,
            label: 'Declined',
            value: '${data.declinedRides}',
            color: AppColors.requestOrange,
          ),
        ),
      ],
    );
  }
}

class _StatCard extends StatelessWidget {
  const _StatCard({
    required this.icon,
    required this.label,
    required this.value,
    required this.color,
  });

  final IconData icon;
  final String label;
  final String value;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 34,
            height: 34,
            decoration: BoxDecoration(
              color: color.withValues(alpha: 0.12),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(icon, color: color, size: 18),
          ),
          const SizedBox(height: 10),
          Text(
            value,
            style: TextStyle(
              color: color,
              fontSize: 26,
              fontWeight: FontWeight.w900,
              height: 1,
            ),
          ),
          const SizedBox(height: 3),
          Text(
            label,
            style: TextStyle(
              color: palette.textSecondary,
              fontSize: 11,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}

// ── Acceptance rate card ─────────────────────────────────────────────────────

class _AcceptanceCard extends StatelessWidget {
  const _AcceptanceCard({required this.data});
  final DriverPerformanceData data;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final pct = (data.acceptanceRate / 100).clamp(0.0, 1.0);
    final color = pct >= 0.8
        ? AppColors.statusGreen
        : pct >= 0.5
            ? AppColors.warning
            : AppColors.error;

    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(8),
                decoration: BoxDecoration(
                  color: palette.primary.withValues(alpha: 0.10),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(Icons.trending_up_rounded,
                    color: palette.primary, size: 18),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  'Acceptance Rate',
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontSize: 14,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              Text(
                '${data.acceptanceRate.toStringAsFixed(0)}%',
                style: TextStyle(
                  color: color,
                  fontSize: 18,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),
          ClipRRect(
            borderRadius: BorderRadius.circular(99),
            child: LinearProgressIndicator(
              value: pct,
              minHeight: 8,
              backgroundColor: palette.border,
              valueColor: AlwaysStoppedAnimation<Color>(color),
            ),
          ),
          const SizedBox(height: 8),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                '${data.completedTrips} accepted',
                style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 12,
                    fontWeight: FontWeight.w500),
              ),
              Text(
                '${data.missedRides + data.declinedRides} not accepted',
                style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 12,
                    fontWeight: FontWeight.w500),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

// ── Section header ────────────────────────────────────────────────────────────

class _SectionHeader extends StatelessWidget {
  const _SectionHeader({
    required this.icon,
    required this.title,
    required this.count,
    required this.color,
  });

  final IconData icon;
  final String title;
  final int count;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        Container(
          padding: const EdgeInsets.all(7),
          decoration: BoxDecoration(
            color: color.withValues(alpha: 0.10),
            borderRadius: BorderRadius.circular(8),
          ),
          child: Icon(icon, color: color, size: 16),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: Text(
            title,
            style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w800),
          ),
        ),
        if (count > 0)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
            decoration: BoxDecoration(
              color: palette.border,
              borderRadius: BorderRadius.circular(99),
            ),
            child: Text(
              '$count',
              style: TextStyle(
                color: palette.textSecondary,
                fontSize: 12,
                fontWeight: FontWeight.w800,
              ),
            ),
          ),
      ],
    );
  }
}

// ── Empty state ───────────────────────────────────────────────────────────────

class _EmptyState extends StatelessWidget {
  const _EmptyState({required this.icon, required this.message});
  final IconData icon;
  final String message;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(icon, size: 18, color: palette.textMuted),
          const SizedBox(width: 8),
          Text(
            message,
            style: TextStyle(color: palette.textMuted, fontSize: 13),
          ),
        ],
      ),
    );
  }
}

// ── Feedback card ─────────────────────────────────────────────────────────────

class _FeedbackCard extends StatelessWidget {
  const _FeedbackCard({required this.item});
  final DriverFeedbackItem item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              // Star rating pill
              Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                decoration: BoxDecoration(
                  color: palette.ratingGold.withValues(alpha: 0.15),
                  borderRadius: BorderRadius.circular(99),
                  border: Border.all(
                      color: palette.ratingGold.withValues(alpha: 0.4)),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(Icons.star_rounded,
                        color: palette.ratingGold, size: 13),
                    const SizedBox(width: 3),
                    Text(
                      '${item.rating}.0',
                      style: TextStyle(
                        color: palette.secondary,
                        fontSize: 12,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ],
                ),
              ),
              const Spacer(),
              Text(
                _date(item.createdAt),
                style:
                    TextStyle(color: palette.textMuted, fontSize: 11),
              ),
            ],
          ),

          if ((item.content ?? '').trim().isNotEmpty) ...[
            const SizedBox(height: 10),
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Icon(Icons.format_quote_rounded,
                    size: 16, color: palette.textMuted),
                const SizedBox(width: 4),
                Expanded(
                  child: Text(
                    item.content!,
                    style: TextStyle(
                      color: palette.textPrimary,
                      fontWeight: FontWeight.w600,
                      fontSize: 13,
                      height: 1.4,
                    ),
                  ),
                ),
              ],
            ),
          ],

          const SizedBox(height: 10),
          Divider(height: 1, color: palette.border),
          const SizedBox(height: 8),

          Row(
            children: [
              Icon(Icons.directions_car_outlined,
                  size: 13, color: palette.textMuted),
              const SizedBox(width: 4),
              Text(
                'Ride ${_shortId(item.rideId)}',
                style:
                    TextStyle(color: palette.textMuted, fontSize: 11),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

// ── Request event card ────────────────────────────────────────────────────────

class _RequestEventCard extends StatelessWidget {
  const _RequestEventCard({required this.item});
  final DriverRequestEventItem item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final isMissed = item.eventType == 'MISSED';
    final color = isMissed ? AppColors.error : AppColors.requestOrange;
    final icon =
        isMissed ? Icons.schedule_rounded : Icons.cancel_outlined;

    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                decoration: BoxDecoration(
                  color: color.withValues(alpha: 0.10),
                  borderRadius: BorderRadius.circular(99),
                  border: Border.all(color: color.withValues(alpha: 0.30)),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(icon, color: color, size: 12),
                    const SizedBox(width: 4),
                    Text(
                      item.eventType,
                      style: TextStyle(
                          color: color,
                          fontSize: 11,
                          fontWeight: FontWeight.w800),
                    ),
                  ],
                ),
              ),
              const Spacer(),
              Text(
                _date(item.createdAt),
                style: TextStyle(color: palette.textMuted, fontSize: 11),
              ),
            ],
          ),

          const SizedBox(height: 12),

          // Pickup row
          Row(
            children: [
              Container(
                width: 8,
                height: 8,
                decoration: BoxDecoration(
                  color: AppColors.statusGreen,
                  shape: BoxShape.circle,
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  item.pickupLocation ?? 'Pickup unavailable',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                      fontSize: 13, fontWeight: FontWeight.w600),
                ),
              ),
            ],
          ),

          Padding(
            padding: const EdgeInsets.only(left: 3.5),
            child: Container(
              width: 1,
              height: 12,
              color: palette.border,
            ),
          ),

          // Drop row
          Row(
            children: [
              Container(
                width: 8,
                height: 8,
                decoration: BoxDecoration(
                  color: AppColors.error,
                  borderRadius: BorderRadius.circular(2),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  item.dropLocation ?? 'Drop unavailable',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                      color: palette.textSecondary,
                      fontSize: 13,
                      fontWeight: FontWeight.w500),
                ),
              ),
            ],
          ),

          if ([item.totalAmount, item.distanceKm, item.reason]
              .any((e) => e != null)) ...[
            const SizedBox(height: 10),
            Divider(height: 1, color: palette.border),
            const SizedBox(height: 8),
            Wrap(
              spacing: 12,
              runSpacing: 4,
              children: [
                if (item.totalAmount != null)
                  _Chip(
                    icon: Icons.payments_rounded,
                    label: item.totalAmount!.format(decimalDigits: 0),
                    palette: palette,
                  ),
                if (item.distanceKm != null)
                  _Chip(
                    icon: Icons.route_rounded,
                    label: '${item.distanceKm!.toStringAsFixed(1)} km',
                    palette: palette,
                  ),
                if (item.reason != null)
                  _Chip(
                    icon: Icons.info_outline_rounded,
                    label: item.reason!,
                    palette: palette,
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

class _Chip extends StatelessWidget {
  const _Chip(
      {required this.icon, required this.label, required this.palette});
  final IconData icon;
  final String label;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(icon, size: 12, color: palette.textMuted),
        const SizedBox(width: 3),
        Text(label,
            style: TextStyle(
                color: palette.textSecondary,
                fontSize: 12,
                fontWeight: FontWeight.w600)),
      ],
    );
  }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

class _Bubble extends StatelessWidget {
  const _Bubble(this.size, this.opacity);
  final double size;
  final double opacity;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: Colors.white.withValues(alpha: opacity),
      ),
    );
  }
}

String _date(DateTime? value) {
  if (value == null) return '';
  return formatInZone(value, 'dd MMM, h:mm a');
}

String _shortId(String? id) {
  if (id == null || id.isEmpty) return '-';
  return id.length > 8 ? '…${id.substring(id.length - 8)}' : id;
}
