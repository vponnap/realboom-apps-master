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
import '../../../dashboard/providers/dashboard_provider.dart';

class ShiftsScreen extends ConsumerWidget {
  const ShiftsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final driverId = ref.watch(authStateProvider).driverId;
    final palette = context.palette;
    if (driverId == null) {
      return const DriverDetailScaffold(
        title: 'My Shifts',
        subtitle: 'Duty status and online hours',
        icon: Icons.schedule_outlined,
        child: Center(child: Text('Not authenticated')),
      );
    }

    // Shares the same dashboardProvider state as the dashboard's online
    // toggle, rather than fetching its own snapshot — so online/offline
    // status here can never drift from the dashboard.
    final dashboard = ref.watch(dashboardProvider);

    return DriverDetailScaffold(
      title: 'My Shifts',
      subtitle: 'Duty status and online hours',
      icon: Icons.schedule_outlined,
      accent: palette.primary,
      child: Builder(
        builder: (context) {
          if (dashboard.isLoading) {
            return const AppScrollView(
              padding: EdgeInsets.zero,
              children: [
                SkeletonCard(height: 90),
                SizedBox(height: 20),
                SkeletonCard(height: 90),
              ],
            );
          }
          if (dashboard.error != null) {
            return AppErrorState(
              message: dashboard.error!,
              onRetry: () => ref.read(dashboardProvider.notifier).load(),
            );
          }

          final data = dashboard.data;
          final hh = data.onlineHours.floor();
          final mm = ((data.onlineHours - hh) * 60).round();
          final avgPerTrip = data.todayTrips > 0
              ? ((data.earnings.daily?.amount ?? 0) / data.todayTrips)
              : 0.0;
          final statusColor = data.isOnline ? palette.success : palette.error;

          return RefreshIndicator(
            onRefresh: () => ref.read(dashboardProvider.notifier).load(),
            child: AppScrollView(
            padding: DriverDetailScaffold.listPadding(context),
            children: [
              // ── Online Status ─────────────────────────────────────────
              AppCard(
                child: Row(
                  children: [
                    Container(
                      width: 46,
                      height: 46,
                      decoration: BoxDecoration(
                        color: statusColor.withValues(alpha: 0.12),
                        borderRadius: BorderRadius.circular(12),
                      ),
                      child: Icon(
                        data.isOnline
                            ? Icons.wifi_tethering
                            : Icons.wifi_tethering_off,
                        color: statusColor,
                        size: 22,
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            data.isOnline
                                ? 'Currently Online'
                                : 'Currently Offline',
                            style: TextStyle(
                              fontWeight: FontWeight.w800,
                              fontSize: 16,
                              color: statusColor,
                            ),
                          ),
                          Text(
                            'Toggle status from the dashboard',
                            style: TextStyle(
                              color: palette.textSecondary,
                              fontSize: 12,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 10, vertical: 5),
                      decoration: BoxDecoration(
                        color: statusColor.withValues(alpha: 0.10),
                        borderRadius: BorderRadius.circular(20),
                      ),
                      child: Text(
                        data.isOnline ? 'ONLINE' : 'OFFLINE',
                        style: TextStyle(
                          color: statusColor,
                          fontWeight: FontWeight.w800,
                          fontSize: 11,
                          letterSpacing: 0.4,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 20),
              Text(
                "Today's Shift",
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 18,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  _StatTile(
                    icon: Icons.timer_outlined,
                    label: 'Online Hours',
                    value: '${hh}h ${mm}m',
                    color: palette.primary,
                  ),
                  const SizedBox(width: 12),
                  _StatTile(
                    icon: Icons.local_taxi_outlined,
                    label: 'Trips Today',
                    value: data.todayTrips.toString(),
                    color: palette.success,
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  _StatTile(
                    icon: Icons.payments_rounded,
                    label: 'Earned Today',
                    value: Money.formatOrZero(data.earnings.daily, decimalDigits: 0),
                    color: palette.warning,
                  ),
                  const SizedBox(width: 12),
                  _StatTile(
                    icon: Icons.bar_chart_rounded,
                    label: 'Avg per Trip',
                    value: data.todayTrips > 0
                        ? Money.formatValue(avgPerTrip, data.earnings.daily?.code, decimalDigits: 0)
                        : '-',
                    color: palette.primaryDark,
                  ),
                ],
              ),
              const SizedBox(height: 20),
              Text(
                'Earnings Summary',
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 18,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 12),
              AppCard(
                padding: EdgeInsets.zero,
                child: Column(
                  children: [
                    _EarningsRow(
                      label: 'Today',
                      value:
                          Money.formatOrZero(data.earnings.daily),
                      color: palette.success,
                    ),
                    Divider(height: 1, color: palette.border),
                    _EarningsRow(
                      label: 'This Week',
                      value:
                          Money.formatOrZero(data.earnings.weekly),
                      color: palette.primary,
                    ),
                    Divider(height: 1, color: palette.border),
                    _EarningsRow(
                      label: 'This Month',
                      value:
                          Money.formatOrZero(data.earnings.monthly),
                      color: palette.warning,
                      isLast: true,
                    ),
                  ],
                ),
              ),
            ],
            ),
          );
        },
      ),
    );
  }
}

class _StatTile extends StatelessWidget {
  const _StatTile({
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
    return Expanded(
      child: AppCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 38,
              height: 38,
              decoration: BoxDecoration(
                color: color.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Icon(icon, color: color, size: 19),
            ),
            const SizedBox(height: 10),
            Text(
              label,
              style: TextStyle(color: palette.textSecondary, fontSize: 12),
            ),
            const SizedBox(height: 4),
            Text(
              value,
              style: TextStyle(
                  fontSize: 17, fontWeight: FontWeight.w900, color: color),
            ),
          ],
        ),
      ),
    );
  }
}

class _EarningsRow extends StatelessWidget {
  const _EarningsRow({
    required this.label,
    required this.value,
    required this.color,
    this.isLast = false,
  });

  final String label;
  final String value;
  final Color color;
  final bool isLast;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
      child: Row(
        children: [
          Container(
            width: 8,
            height: 8,
            decoration: BoxDecoration(color: color, shape: BoxShape.circle),
          ),
          const SizedBox(width: 10),
          Text(
            label,
            style: TextStyle(
                color: palette.textSecondary, fontWeight: FontWeight.w600),
          ),
          const Spacer(),
          Text(
            value,
            style: TextStyle(
              color: palette.textPrimary,
              fontWeight: FontWeight.w800,
              fontSize: 16,
            ),
          ),
        ],
      ),
    );
  }
}
