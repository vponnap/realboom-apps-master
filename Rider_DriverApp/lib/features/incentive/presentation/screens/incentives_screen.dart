import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../../core/widgets/staggered_fade_in.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../data/incentive_repository.dart';

class IncentivesScreen extends ConsumerStatefulWidget {
  const IncentivesScreen({super.key});

  @override
  ConsumerState<IncentivesScreen> createState() => _IncentivesScreenState();
}

class _IncentivesScreenState extends ConsumerState<IncentivesScreen>
    with SingleTickerProviderStateMixin {
  late final TabController _tabController;
  bool _loading = false;
  bool _calculating = false;
  String? _error;
  List<Map<String, dynamic>> _all = [];
  List<Map<String, dynamic>> _weekly = [];

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: 2, vsync: this);
    _load();
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final driverId = ref.read(authStateProvider).driverId;
    if (driverId == null) return;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final repo = ref.read(incentiveRepositoryProvider);
      final results = await Future.wait([
        repo.getIncentives(driverId),
        repo.getWeeklyIncentives(driverId),
      ]);
      if (mounted) {
        setState(() {
          _all = results[0];
          _weekly = results[1];
        });
      }
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _calculate() async {
    final driverId = ref.read(authStateProvider).driverId;
    if (driverId == null) return;
    setState(() => _calculating = true);
    try {
      await ref.read(incentiveRepositoryProvider).calculateIncentives(driverId);
      await _load();
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Could not calculate: $e')),
        );
      }
    } finally {
      if (mounted) setState(() => _calculating = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Incentives'),
        backgroundColor: Colors.transparent,
        flexibleSpace: Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: [palette.primaryDark, palette.primary],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
        ),
        foregroundColor: Colors.white,
        elevation: 0,
        scrolledUnderElevation: 0,
        actions: [
          if (_calculating)
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 16),
              child: SizedBox(
                  width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white)),
            )
          else
            IconButton(
              icon: const Icon(Icons.calculate_outlined),
              tooltip: 'Calculate this week',
              onPressed: _calculate,
            ),
        ],
        bottom: TabBar(
          controller: _tabController,
          labelColor: Colors.white,
          unselectedLabelColor: Colors.white60,
          indicatorColor: Colors.white,
          tabs: const [
            Tab(text: 'This Week'),
            Tab(text: 'All Time'),
          ],
        ),
      ),
      body: _loading
          ? const SkeletonList(itemCount: 4, itemHeight: 88)
          : _error != null
              ? AppErrorState(message: _error!, onRetry: _load)
              : TabBarView(
                  controller: _tabController,
                  children: [
                    _IncentiveList(items: _weekly, emptyLabel: 'No incentives earned this week yet.\nTap the calculator icon to check eligibility.'),
                    _IncentiveList(items: _all, emptyLabel: 'No incentives on record.'),
                  ],
                ),
    );
  }
}

class _IncentiveList extends StatelessWidget {
  const _IncentiveList({required this.items, required this.emptyLabel});

  final List<Map<String, dynamic>> items;
  final String emptyLabel;

  @override
  Widget build(BuildContext context) {
    if (items.isEmpty) {
      final palette = context.palette;
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: AppCard(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Container(
                  width: 56,
                  height: 56,
                  decoration: BoxDecoration(
                    color: palette.primarySoft,
                    borderRadius: BorderRadius.circular(16),
                  ),
                  child: Icon(Icons.emoji_events_outlined,
                      size: 28, color: palette.primary),
                ),
                const SizedBox(height: 14),
                Text(
                  'No Incentives Yet',
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontWeight: FontWeight.w800,
                    fontSize: 16,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  emptyLabel,
                  textAlign: TextAlign.center,
                  style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 13,
                    height: 1.5,
                  ),
                ),
              ],
            ),
          ),
        ),
      );
    }

    final total = items.fold<double>(
      0,
      (sum, item) => sum + (Money.fromJson(item['bonusAmount'])?.amount ?? 0),
    );
    final currencyCode =
        items.map((item) => Money.fromJson(item['bonusAmount'])?.code).whereType<String>().firstOrNull;

    return AppScrollView(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
      separator: const SizedBox(height: 10),
      children: [
        _TotalBanner(total: total, currencyCode: currencyCode),
        for (final (index, item) in items.indexed)
          StaggeredFadeIn(
            delay: Duration(milliseconds: 35 * index.clamp(0, 10)),
            child: _IncentiveCard(item: item),
          ),
      ],
    );
  }
}

class _TotalBanner extends StatelessWidget {
  const _TotalBanner({required this.total, this.currencyCode});

  final double total;
  final String? currencyCode;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 16),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [palette.primaryDark, palette.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          const Icon(Icons.emoji_events_rounded, color: Colors.white, size: 36),
          const SizedBox(width: 14),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Total Bonus Earned',
                style: TextStyle(
                  color: Colors.white.withValues(alpha: 0.80),
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                Money.formatValue(total, currencyCode, decimalDigits: 0),
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 26,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _IncentiveCard extends StatelessWidget {
  const _IncentiveCard({required this.item});

  final Map<String, dynamic> item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final bonus = Money.fromJson(item['bonusAmount']);
    final status = item['status']?.toString() ?? 'PENDING';
    final isPaid = status == 'PAID';

    return AppCard(
      child: Row(
        children: [
          Container(
            width: 44,
            height: 44,
            decoration: BoxDecoration(
              color: isPaid
                  ? palette.success.withValues(alpha: 0.12)
                  : palette.primarySoft,
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(
              isPaid ? Icons.check_circle_outline_rounded : Icons.pending_outlined,
              color: isPaid ? palette.success : palette.primary,
              size: 22,
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  item['ruleName']?.toString() ?? 'Bonus',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                if (item['description'] != null)
                  Text(
                    item['description'].toString(),
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: palette.textSecondary,
                        ),
                    maxLines: 2,
                  ),
              ],
            ),
          ),
          const SizedBox(width: 12),
          Column(
            crossAxisAlignment: CrossAxisAlignment.end,
            children: [
              Text(
                Money.formatOrZero(bonus, decimalDigits: 0),
                style: TextStyle(
                  color: palette.primary,
                  fontSize: 16,
                  fontWeight: FontWeight.w900,
                ),
              ),
              Padding(
                padding: const EdgeInsets.only(top: 4),
                child: StatusPill(
                  isPaid ? AppStatus.verified : AppStatus.pending,
                  label: status,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
