import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../domain/credit_amount.dart';
import '../../domain/wallet_credits_exception.dart';
import '../../domain/wallet_credits_models.dart';
import '../../providers/wallet_credits_providers.dart';
import '../../wallet_credits_constants.dart';
import '../widgets/credit_transaction_detail_sheet.dart';
import '../widgets/credit_transaction_tile.dart';
import '../widgets/credits_status_notice.dart';

/// RealBoom credits: shared balance, per-app breakdown and paged history.
/// Route [WalletCreditsRoutes.credits], audit key `wallet.credits`.
class CreditsScreen extends ConsumerStatefulWidget {
  const CreditsScreen({super.key});

  @override
  ConsumerState<CreditsScreen> createState() => _CreditsScreenState();
}

class _CreditsScreenState extends ConsumerState<CreditsScreen> {
  static const double _loadMoreThreshold = 320;

  final ScrollController _scroll = ScrollController();

  /// Selected app filter; null = every app.
  String? _app;

  @override
  void initState() {
    super.initState();
    _scroll.addListener(_onScroll);
  }

  @override
  void dispose() {
    _scroll
      ..removeListener(_onScroll)
      ..dispose();
    super.dispose();
  }

  void _onScroll() {
    if (!_scroll.hasClients) return;
    final position = _scroll.position;
    if (position.pixels >= position.maxScrollExtent - _loadMoreThreshold) {
      ref.read(creditTransactionsProvider(_app).notifier).loadMore();
    }
  }

  Future<void> _refresh() async {
    ref.invalidate(walletSummaryProvider);
    await Future.wait([
      ref.read(creditTransactionsProvider(_app).notifier).loadFirst(),
      ref.read(walletSummaryProvider.future).then((_) {}, onError: (_) {}),
    ]);
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final summary = ref.watch(walletSummaryProvider);
    final history = ref.watch(creditTransactionsProvider(_app));
    final perApp = summary.value?.perApp ?? const <AppTotals>[];
    final filterApps = [
      ...kWalletFilterApps,
      ...perApp
          .map((t) => t.appCode)
          .where((c) => c.isNotEmpty && !kWalletFilterApps.contains(c)),
    ];

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: AppLocalizations.of(context).walletCreditsScreenTitle,
        subtitle: AppLocalizations.of(context).walletCreditsScreenSubtitle,
        showBackButton: true,
      ),
      body: RefreshIndicator(
        onRefresh: _refresh,
        child: CustomScrollView(
          controller: _scroll,
          physics: const AlwaysScrollableScrollPhysics(),
          slivers: [
            const SliverToBoxAdapter(child: SizedBox(height: 16)),
            SliverToBoxAdapter(
              child: summary.when(
                skipLoadingOnRefresh: false,
                loading: () => const Padding(
                  padding: EdgeInsets.symmetric(vertical: 40),
                  child: Center(child: CircularProgressIndicator()),
                ),
                error: (error, _) => _SummaryError(
                  unavailable:
                      error is WalletCreditsException && error.isUnavailable,
                  onRetry: () => ref.invalidate(walletSummaryProvider),
                ),
                data: (data) => _SummarySection(summary: data),
              ),
            ),
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 20, 16, 10),
                child: _SectionLabel(
                  AppLocalizations.of(context).walletCreditsHistoryTitle,
                ),
              ),
            ),
            SliverToBoxAdapter(
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: Row(
                  children: [
                    _FilterChip(
                      label: AppLocalizations.of(
                        context,
                      ).walletCreditsFilterAll,
                      selected: _app == null,
                      onSelected: () => setState(() => _app = null),
                    ),
                    for (final code in filterApps)
                      _FilterChip(
                        label: walletAppName(code),
                        selected: _app == code,
                        onSelected: () => setState(() => _app = code),
                      ),
                  ],
                ),
              ),
            ),
            const SliverToBoxAdapter(child: SizedBox(height: 10)),
            ..._historySlivers(history),
            SliverToBoxAdapter(
              child: SizedBox(
                height: 24 + MediaQuery.paddingOf(context).bottom,
              ),
            ),
          ],
        ),
      ),
    );
  }

  List<Widget> _historySlivers(CreditTransactionsState history) {
    final notifier = ref.read(creditTransactionsProvider(_app).notifier);
    if (history.isLoading && history.items.isEmpty) {
      return const [
        SliverToBoxAdapter(
          child: Padding(
            padding: EdgeInsets.symmetric(vertical: 32),
            child: Center(child: CircularProgressIndicator()),
          ),
        ),
      ];
    }
    if (history.error != null) {
      final unavailable =
          history.error is WalletCreditsException &&
          (history.error as WalletCreditsException).isUnavailable;
      return [
        SliverToBoxAdapter(
          child: _InlineRetry(
            message: unavailable
                ? AppLocalizations.of(context).walletCreditsUnavailable
                : AppLocalizations.of(context).walletCreditsLoadFailed,
            onRetry: notifier.loadFirst,
          ),
        ),
      ];
    }
    if (history.items.isEmpty) {
      return [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: AppEmptyState(
              icon: Icons.receipt_long_outlined,
              title: AppLocalizations.of(context).walletCreditsHistoryEmpty,
              subtitle: AppLocalizations.of(
                context,
              ).walletCreditsHistoryEmptyHint,
            ),
          ),
        ),
      ];
    }
    final palette = context.palette;
    return [
      SliverPadding(
        padding: const EdgeInsets.symmetric(horizontal: 16),
        sliver: DecoratedSliver(
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(16),
            border: Border.all(color: palette.border),
          ),
          sliver: SliverList.separated(
            itemCount: history.items.length,
            separatorBuilder: (_, _) =>
                Divider(height: 1, indent: 60, color: palette.border),
            itemBuilder: (context, i) {
              final entry = history.items[i];
              return CreditTransactionTile(
                key: ValueKey(entry.entryId),
                entry: entry,
                onTap: () => showCreditTransactionDetail(context, entry),
              );
            },
          ),
        ),
      ),
      if (history.isLoadingMore)
        const SliverToBoxAdapter(
          child: Padding(
            padding: EdgeInsets.symmetric(vertical: 16),
            child: Center(child: CircularProgressIndicator()),
          ),
        )
      else if (history.loadMoreError != null)
        SliverToBoxAdapter(
          child: _InlineRetry(
            message: AppLocalizations.of(context).walletCreditsLoadMoreFailed,
            onRetry: () => notifier.loadMore(retry: true),
          ),
        ),
    ];
  }
}

class _SummarySection extends StatelessWidget {
  const _SummarySection({required this.summary});

  final WalletSummary summary;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: double.infinity,
          margin: const EdgeInsets.symmetric(horizontal: 16),
          padding: const EdgeInsets.all(20),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(18),
            gradient: LinearGradient(
              colors: [AppColors.kumkumDark, palette.kumkum],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                AppLocalizations.of(context).walletCreditsBalanceLabel,
                style: TextStyle(
                  color: Colors.white.withValues(alpha: 0.7),
                  fontSize: 12,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                CreditAmount.formatMoney(summary.balance),
                style: TextStyle(
                  color: Colors.white,
                  fontSize: 34,
                  fontWeight: FontWeight.w900,
                ),
              ),
              if (summary.hasHeld) ...[
                const SizedBox(height: 4),
                Text(
                  '${AppLocalizations.of(context).walletCreditsHeld}: ${CreditAmount.formatMoney(summary.held)}',
                  style: TextStyle(
                    color: Colors.white.withValues(alpha: 0.85),
                    fontSize: 13,
                  ),
                ),
              ],
              const SizedBox(height: 10),
              Text(
                AppLocalizations.of(context).walletCreditsUsableEverywhere,
                style: TextStyle(
                  color: Colors.white.withValues(alpha: 0.85),
                  fontSize: 12,
                ),
              ),
            ],
          ),
        ),
        if (summary.isFrozen || summary.isClosed)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            child: CreditsStatusNotice(summary: summary),
          ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 20, 16, 10),
          child: _SectionLabel(
            AppLocalizations.of(context).walletCreditsPerAppTitle,
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: summary.perApp.isEmpty
              ? Text(
                  AppLocalizations.of(context).walletCreditsPerAppEmpty,
                  style: TextStyle(fontSize: 12, color: palette.textMuted),
                )
              : Container(
                  decoration: BoxDecoration(
                    color: palette.card,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: palette.border),
                  ),
                  child: Column(
                    children: [
                      for (var i = 0; i < summary.perApp.length; i++) ...[
                        _PerAppRow(totals: summary.perApp[i]),
                        if (i < summary.perApp.length - 1)
                          Divider(height: 1, color: palette.border),
                      ],
                    ],
                  ),
                ),
        ),
      ],
    );
  }
}

class _PerAppRow extends StatelessWidget {
  const _PerAppRow({required this.totals});

  final AppTotals totals;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      child: Row(
        children: [
          Expanded(
            child: Text(
              walletAppName(totals.appCode),
              style: TextStyle(
                fontWeight: FontWeight.w700,
                color: palette.textPrimary,
              ),
            ),
          ),
          Column(
            crossAxisAlignment: CrossAxisAlignment.end,
            children: [
              Text(
                '${AppLocalizations.of(context).walletCreditsCredited} ${CreditAmount.formatMoney(totals.totalCredit)}',
                style: TextStyle(
                  fontSize: 12,
                  color: palette.success,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                '${AppLocalizations.of(context).walletCreditsSpent} ${CreditAmount.formatMoney(totals.totalDebit)}',
                style: TextStyle(fontSize: 12, color: palette.textSecondary),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _SummaryError extends StatelessWidget {
  const _SummaryError({required this.unavailable, required this.onRetry});

  final bool unavailable;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16),
      child: AppEmptyState(
        icon: unavailable
            ? Icons.cloud_off_rounded
            : Icons.error_outline_rounded,
        title: unavailable
            ? AppLocalizations.of(context).walletCreditsUnavailable
            : AppLocalizations.of(context).walletCreditsLoadFailed,
        subtitle: AppLocalizations.of(context).walletCreditsUnavailableHint,
        action: TextButton(
          onPressed: onRetry,
          child: Text(AppLocalizations.of(context).walletCreditsRetry),
        ),
      ),
    );
  }
}

class _InlineRetry extends StatelessWidget {
  const _InlineRetry({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Row(
        children: [
          Expanded(
            child: Text(
              message,
              style: TextStyle(color: context.palette.textSecondary),
            ),
          ),
          TextButton(
            onPressed: onRetry,
            child: Text(AppLocalizations.of(context).walletCreditsRetry),
          ),
        ],
      ),
    );
  }
}

class _FilterChip extends StatelessWidget {
  const _FilterChip({
    required this.label,
    required this.selected,
    required this.onSelected,
  });

  final String label;
  final bool selected;
  final VoidCallback onSelected;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(right: 8),
      child: ChoiceChip(
        label: Text(label),
        selected: selected,
        onSelected: (_) => onSelected(),
        selectedColor: palette.kumkum.withValues(alpha: 0.14),
        labelStyle: TextStyle(
          color: selected ? palette.kumkum : palette.textSecondary,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}

class _SectionLabel extends StatelessWidget {
  const _SectionLabel(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(
    text.toUpperCase(),
    style: TextStyle(
      fontSize: 11,
      fontWeight: FontWeight.w800,
      letterSpacing: 1.1,
      color: context.palette.textSecondary,
    ),
  );
}
