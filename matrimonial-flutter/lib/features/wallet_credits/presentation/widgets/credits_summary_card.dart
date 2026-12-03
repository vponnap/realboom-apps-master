import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../l10n/generated/app_localizations.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/credit_amount.dart';
import '../../domain/wallet_credits_exception.dart';
import '../../domain/wallet_credits_models.dart';
import '../../providers/wallet_credits_providers.dart';
import '../../wallet_credits_constants.dart';
import 'credits_status_notice.dart';

/// "RealBoom credits" card for the wallet screen: balance, held amount and a
/// way into the credits screen. Owns its own loading/error states so a
/// credits outage never affects the INR wallet around it.
class CreditsSummaryCard extends ConsumerWidget {
  const CreditsSummaryCard({super.key, this.onOpen});

  /// Opens the credits screen; defaults to pushing [WalletCreditsRoutes.credits].
  final VoidCallback? onOpen;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final summary = ref.watch(walletSummaryProvider);
    void open() =>
        onOpen != null ? onOpen!() : context.push(WalletCreditsRoutes.credits);

    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: summary.when(
        skipLoadingOnRefresh: false,
        loading: () => _CardShell(
          trailing: const SizedBox(
            width: 18,
            height: 18,
            child: CircularProgressIndicator(strokeWidth: 2),
          ),
          subtitle: AppLocalizations.of(context).walletCreditsLoading,
        ),
        error: (error, _) => _CardError(
          unavailable: error is WalletCreditsException && error.isUnavailable,
          onRetry: () => ref.invalidate(walletSummaryProvider),
        ),
        data: (data) => _CardData(summary: data, onOpen: open),
      ),
    );
  }
}

class _CardShell extends StatelessWidget {
  const _CardShell({
    required this.subtitle,
    this.trailing,
    this.onTap,
    this.body,
  });

  final String subtitle;
  final Widget? trailing;
  final VoidCallback? onTap;
  final Widget? body;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(16),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: palette.kumkum.withValues(alpha: 0.14),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Icon(
                    Icons.toll_rounded,
                    color: palette.kumkum,
                    size: 20,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        AppLocalizations.of(context).walletCreditsCardTitle,
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 15,
                          color: palette.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        subtitle,
                        style: TextStyle(
                          fontSize: 12,
                          color: palette.textMuted,
                        ),
                      ),
                    ],
                  ),
                ),
                ?trailing,
              ],
            ),
            ?body,
          ],
        ),
      ),
    );
  }
}

class _CardData extends StatelessWidget {
  const _CardData({required this.summary, required this.onOpen});

  final WalletSummary summary;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return _CardShell(
      subtitle: summary.isEmpty
          ? AppLocalizations.of(context).walletCreditsNoCreditsYet
          : AppLocalizations.of(context).walletCreditsUsableEverywhere,
      onTap: onOpen,
      trailing: Icon(Icons.chevron_right_rounded, color: palette.textMuted),
      body: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const SizedBox(height: 14),
          Row(
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Flexible(
                child: Text(
                  CreditAmount.formatMoney(summary.balance),
                  key: const Key('creditsCardBalance'),
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontSize: 26,
                    fontWeight: FontWeight.w900,
                    color: palette.textPrimary,
                  ),
                ),
              ),
              const SizedBox(width: 6),
              Text(
                AppLocalizations.of(context).walletCreditsUnit,
                style: TextStyle(fontSize: 13, color: palette.textSecondary),
              ),
            ],
          ),
          if (summary.hasHeld) ...[
            const SizedBox(height: 4),
            Text(
              '${AppLocalizations.of(context).walletCreditsHeld}: ${CreditAmount.formatMoney(summary.held)}',
              key: const Key('creditsCardHeld'),
              style: TextStyle(
                fontSize: 12,
                color: palette.warning,
                fontWeight: FontWeight.w600,
              ),
            ),
          ],
          if (summary.isFrozen || summary.isClosed) ...[
            const SizedBox(height: 10),
            CreditsStatusNotice(summary: summary, compact: true),
          ],
        ],
      ),
    );
  }
}

class _CardError extends StatelessWidget {
  const _CardError({required this.unavailable, required this.onRetry});

  final bool unavailable;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return _CardShell(
      subtitle: unavailable
          ? AppLocalizations.of(context).walletCreditsUnavailable
          : AppLocalizations.of(context).walletCreditsLoadFailed,
      trailing: TextButton(
        onPressed: onRetry,
        child: Text(AppLocalizations.of(context).walletCreditsRetry),
      ),
    );
  }
}
