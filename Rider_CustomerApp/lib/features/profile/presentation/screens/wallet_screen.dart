import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_back_navigation.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../payment/data/payment_repository.dart';
import '../../../payment/domain/payment_models.dart';
import '../../../wallet_credits/presentation/widgets/credits_summary_card.dart';
import '../../../wallet_credits/providers/wallet_credits_providers.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

class WalletScreen extends ConsumerWidget {
  const WalletScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    return AppBackScope(
      child: Scaffold(
        backgroundColor: palette.background,
        body: FutureBuilder<String?>(
          future: ref.read(secureStorageProvider).getUserId(),
          builder: (context, snap) {
            if (snap.connectionState != ConnectionState.done) {
              return const AppLoadingState(label: 'Opening your wallet...');
            }
            final userId = snap.data;
            if (userId == null || userId.isEmpty) {
              return const Center(child: Text('Sign in to view wallet'));
            }
            return _WalletBody(userId: userId);
          },
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Body
// ─────────────────────────────────────────────────────────────────────────────

class _WalletBody extends ConsumerStatefulWidget {
  const _WalletBody({required this.userId});

  final String userId;

  @override
  ConsumerState<_WalletBody> createState() => _WalletBodyState();
}

class _WalletBodyState extends ConsumerState<_WalletBody> {
  late Future<(Map<String, dynamic>, List<WalletTransaction>)> _future;
  String _transactionCategory = 'ALL';

  @override
  void initState() {
    super.initState();
    _load();
  }

  // The balance is not loaded here: the customer has one wallet, the RealBoom credits shared by every
  // RealBoom app (Rider_WalletService), shown by CreditsSummaryCard. Top-ups credit that same wallet.
  void _load() {
    _future = Future.wait([
      ref.read(authRepositoryProvider).getUserProfile(widget.userId),
      ref.read(paymentRepositoryProvider).getUserTransactions(widget.userId, category: _transactionCategory),
    ]).then((r) => (
          r[0] as Map<String, dynamic>,
          r[1] as List<WalletTransaction>,
        ));
  }

  /// Opens top-up; on return both the wallet card and the activity list are reloaded.
  void _addMoney() {
    context.push('/add-money').then((_) {
      if (!mounted) return;
      ref.invalidate(walletSummaryProvider);
      setState(_load);
    });
  }

  Future<void> _setPreferredMethod(String method) async {
    try {
      final profile =
          await ref.read(authRepositoryProvider).getUserProfile(widget.userId);
      await ref.read(authRepositoryProvider).updateUserProfile(
            userId: widget.userId,
            name: profile['name']?.toString() ??
                profile['fullName']?.toString() ??
                '',
            phoneNumber: profile['phone']?.toString() ??
                profile['mobile']?.toString() ??
                '',
            email: profile['email']?.toString() ?? '',
            preferredPaymentMethod: method,
          );
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('$method set as default')),
        );
        setState(_load);
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Could not update payment method')),
        );
      }
    }
  }

  void _showRefunds(List<WalletTransaction> transactions) {
    final refunds = transactions
        .where((tx) => tx.source.toLowerCase() == 'refund')
        .toList();
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (sheetContext) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Wallet refunds',
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 12),
              if (refunds.isEmpty)
                const ListTile(
                  leading: Icon(Icons.replay_circle_filled_rounded),
                  title: Text('No refunds yet'),
                  subtitle: Text(
                    'Approved ride and payment refunds will appear here.',
                  ),
                )
              else
                Flexible(
                  child: ListView(
                    shrinkWrap: true,
                    children: [
                      for (final tx in refunds)
                        _WalletTxTile(tx: tx, palette: context.palette),
                    ],
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return FutureBuilder<(Map<String, dynamic>, List<WalletTransaction>)>(
      future: _future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const AppLoadingState(label: 'Loading wallet activity...');
        }

        final profile = snapshot.data?.$1 ?? const <String, dynamic>{};
        final transactions =
            snapshot.data?.$2 ?? const <WalletTransaction>[];
        final preferred =
            profile['preferredPaymentMethod']?.toString() ?? 'Cash';

        return RefreshIndicator(
          // Refreshes the wallet card and the activity list together; a wallet failure is
          // shown inside its own card and never fails this refresh.
          onRefresh: () async {
            ref.invalidate(walletSummaryProvider);
            setState(_load);
          },
          child: ListView(
            keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
            physics: const AlwaysScrollableScrollPhysics(),
            padding: EdgeInsets.only(
              bottom: 24 + MediaQuery.paddingOf(context).bottom,
            ),
            children: [
              AppScreenHeader(
                title: 'BEST RIDE Wallet',
                subtitle: '$preferred payment preferred',
              ),
              // ── The wallet: RealBoom credits (Rider_WalletService) ───
              // The customer's only wallet, one balance shared by every RealBoom
              // app. Loads and fails on its own.
              const Padding(
                padding: EdgeInsets.fromLTRB(16, 0, 16, 20),
                child: CreditsSummaryCard(),
              ),

              // ── Quick actions ────────────────────────────────────────
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _QuickActionsRow(
                  onAddMoney: _addMoney,
                  onRefunds: () => _showRefunds(transactions),
                  onCoupons: () => context.push('/offers'),
                  onInvoices: () => context.push('/my-trips'),
                ),
              ),

              const SizedBox(height: 20),

              // ── Payment methods ──────────────────────────────────────
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _SectionLabel('Payment Methods'),
              ),
              const SizedBox(height: 10),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _MethodGroup(
                  preferred: preferred,
                  onSelect: _setPreferredMethod,
                  palette: palette,
                ),
              ),

              const SizedBox(height: 20),

              // ── Money movement ───────────────────────────────────────
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _SectionLabel('Money Movement'),
              ),
              const SizedBox(height: 10),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _MoneyMovementGroup(
                  palette: palette,
                  onRefunds: () => _showRefunds(transactions),
                  onCoupons: () => context.push('/offers'),
                  onSecurity: () => context.push('/privacy'),
                ),
              ),

              const SizedBox(height: 20),

              // ── Transactions ─────────────────────────────────────────
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _SectionLabel(
                  transactions.isEmpty
                      ? 'Recent Activity'
                      : 'Recent Activity (${transactions.length})',
                ),
              ),
              const SizedBox(height: 10),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _TransactionFilter(
                  value: _transactionCategory,
                  onChanged: (value) => setState(() {
                    _transactionCategory = value;
                    _load();
                  }),
                ),
              ),
              const SizedBox(height: 10),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: _TransactionList(
                  transactions: transactions,
                  palette: palette,
                ),
              ),

            ],
          ),
        );
      },
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Quick actions row
// ─────────────────────────────────────────────────────────────────────────────

class _QuickActionsRow extends StatelessWidget {
  const _QuickActionsRow({
    required this.onAddMoney,
    required this.onRefunds,
    required this.onCoupons,
    required this.onInvoices,
  });

  final VoidCallback onAddMoney;
  final VoidCallback onRefunds;
  final VoidCallback onCoupons;
  final VoidCallback onInvoices;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final actions = [
      (icon: Icons.add_rounded, label: 'Add\nMoney', color: AppColors.primary, onTap: onAddMoney),
      (icon: Icons.replay_circle_filled_rounded, label: 'Refunds', color: AppColors.uiFF0A7A42, onTap: onRefunds),
      (icon: Icons.local_offer_rounded, label: 'Coupons', color: AppColors.uiFFB05A00, onTap: onCoupons),
      (icon: Icons.receipt_long_rounded, label: 'Invoices', color: AppColors.uiFF6B35C1, onTap: onInvoices),
    ];

    return Row(
      children: actions
          .map((a) => Expanded(
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 4),
                  child: GestureDetector(
                    onTap: a.onTap,
                    child: Column(
                      children: [
                        Container(
                          width: 52,
                          height: 52,
                          decoration: BoxDecoration(
                            color: a.color.withValues(alpha: 0.10),
                            borderRadius: BorderRadius.circular(14),
                            border: Border.all(
                                color: a.color.withValues(alpha: 0.18)),
                          ),
                          child: Icon(a.icon, color: a.color, size: 22),
                        ),
                        const SizedBox(height: 6),
                        Text(
                          a.label,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            fontSize: 11,
                            fontWeight: FontWeight.w600,
                            color: palette.textSecondary,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ))
          .toList(),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Section label
// ─────────────────────────────────────────────────────────────────────────────

class _SectionLabel extends StatelessWidget {
  const _SectionLabel(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return AppSectionLabel(text);
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Payment method group
// ─────────────────────────────────────────────────────────────────────────────

class _MethodGroup extends StatelessWidget {
  const _MethodGroup({
    required this.preferred,
    required this.onSelect,
    required this.palette,
  });

  final String preferred;
  final void Function(String) onSelect;
  final AppPalette palette;

  static final _methods = [
    (key: 'Cash', label: 'Cash', sub: 'Pay driver after the trip',
      icon: Icons.payments_outlined, color: AppColors.uiFFB05A00),
    (key: 'UPI', label: 'UPI', sub: 'PhonePe, GPay, Paytm, BHIM',
      icon: Icons.qr_code_rounded, color: AppColors.uiFF0A7A42),
    (key: 'Card', label: 'Cards', sub: 'Debit and credit cards via Razorpay',
      icon: Icons.credit_card_rounded, color: AppColors.primary),
  ];

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          for (int i = 0; i < _methods.length; i++) ...[
            _MethodTile(
              method: _methods[i],
              active: preferred == _methods[i].key,
              onTap: () => onSelect(_methods[i].key),
              palette: palette,
            ),
            if (i < _methods.length - 1)
              Divider(height: 1, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class _MethodTile extends StatelessWidget {
  const _MethodTile({
    required this.method,
    required this.active,
    required this.onTap,
    required this.palette,
  });

  final ({String key, String label, String sub, IconData icon, Color color}) method;
  final bool active;
  final VoidCallback onTap;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      onTap: onTap,
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      leading: Container(
        width: 36,
        height: 36,
        decoration: BoxDecoration(
          color: method.color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(method.icon, color: method.color, size: 18),
      ),
      title: Text(method.label,
          style: TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 14,
              color: palette.textPrimary)),
      subtitle: Text(method.sub,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: TextStyle(fontSize: 12, color: palette.textMuted)),
      trailing: active
          ? Container(
              width: 22,
              height: 22,
              decoration: BoxDecoration(
                color: AppColors.primary.withValues(alpha: 0.12),
                shape: BoxShape.circle,
              ),
              child: Icon(Icons.check_rounded,
                  size: 14, color: AppColors.primary),
            )
          : Icon(Icons.chevron_right_rounded,
              color: palette.textMuted, size: 18),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Money movement group
// ─────────────────────────────────────────────────────────────────────────────

class _MoneyMovementGroup extends StatelessWidget {
  const _MoneyMovementGroup({
    required this.palette,
    required this.onRefunds,
    required this.onCoupons,
    required this.onSecurity,
  });

  final AppPalette palette;
  final VoidCallback onRefunds;
  final VoidCallback onCoupons;
  final VoidCallback onSecurity;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          _SimpleActionTile(
            icon: Icons.replay_circle_filled_rounded,
            color: AppColors.uiFF0A7A42,
            title: 'Refunds',
            subtitle: 'Track cancellation & failed payment refunds',
            palette: palette,
            onTap: onRefunds,
          ),
          Divider(height: 1, color: palette.border),
          _SimpleActionTile(
            icon: Icons.local_offer_rounded,
            color: AppColors.uiFFB05A00,
            title: 'Coupons',
            subtitle: 'Apply offer codes before booking',
            palette: palette,
            onTap: onCoupons,
          ),
          Divider(height: 1, color: palette.border),
          _SimpleActionTile(
            icon: Icons.security_rounded,
            color: AppColors.uiFF6B35C1,
            title: 'Payment Security',
            subtitle: 'OTP-protected payment changes',
            palette: palette,
            onTap: onSecurity,
          ),
        ],
      ),
    );
  }
}

class _SimpleActionTile extends StatelessWidget {
  const _SimpleActionTile({
    required this.icon,
    required this.color,
    required this.title,
    required this.subtitle,
    required this.palette,
    required this.onTap,
  });

  final IconData icon;
  final Color color;
  final String title;
  final String subtitle;
  final AppPalette palette;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      onTap: onTap,
      contentPadding:
          const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      leading: Container(
        width: 36,
        height: 36,
        decoration: BoxDecoration(
          color: color.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(icon, color: color, size: 18),
      ),
      title: Text(title,
          style: TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 14,
              color: palette.textPrimary)),
      subtitle: Text(subtitle,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: TextStyle(fontSize: 12, color: palette.textMuted)),
      trailing: Icon(Icons.chevron_right_rounded,
          color: palette.textMuted, size: 18),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Transaction list
// ─────────────────────────────────────────────────────────────────────────────


class _TransactionFilter extends StatelessWidget {
  const _TransactionFilter({required this.value, required this.onChanged});

  final String value;
  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    const items = [
      ('ALL', 'All'),
      ('CAB', 'Cab'),
      ('TRAIN', 'Train'),
    ];
    return Row(
      children: [
        for (final item in items)
          Padding(
            padding: const EdgeInsets.only(right: 8),
            child: ChoiceChip(
              label: Text(item.$2),
              selected: value == item.$1,
              onSelected: (_) => onChanged(item.$1),
              selectedColor: AppColors.primary.withValues(alpha: 0.14),
              labelStyle: TextStyle(
                color: value == item.$1 ? AppColors.primary : palette.textSecondary,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
      ],
    );
  }
}
class _TransactionList extends StatelessWidget {
  const _TransactionList({
    required this.transactions,
    required this.palette,
  });

  final List<WalletTransaction> transactions;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    if (transactions.isEmpty) {
      return Container(
        padding: const EdgeInsets.all(24),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: palette.border),
        ),
        child: Column(
          children: [
            Icon(Icons.receipt_long_outlined,
                size: 44, color: palette.textMuted),
            const SizedBox(height: 10),
            Text(
              'No transactions yet',
              style: TextStyle(
                color: palette.textPrimary,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              'Completed ride payments will appear here',
              style:
                  TextStyle(color: palette.textMuted, fontSize: 13),
            ),
          ],
        ),
      );
    }

    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          for (int i = 0; i < transactions.length; i++) ...[
            _WalletTxTile(tx: transactions[i], palette: palette),
            if (i < transactions.length - 1)
              Divider(height: 1, indent: 60, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class _WalletTxTile extends StatelessWidget {
  const _WalletTxTile({required this.tx, required this.palette});

  final WalletTransaction tx;
  final AppPalette palette;

  Color get _statusColor => tx.isSuccess
      ? AppColors.uiFF0A7A42
      : tx.isFailed
          ? AppColors.error
          : AppColors.uiFFB05A00;

  String get _date {
    if (tx.createdAt == null) return '—';
    try {
      return formatInZone(tx.createdAt, 'd MMM, h:mm a', fallback: tx.createdAt!);
    } catch (_) {
      return tx.createdAt!;
    }
  }

  IconData get _icon {
    if (tx.isCredit) return Icons.arrow_downward_rounded;
    return switch (tx.source.toLowerCase()) {
      'topup' => Icons.add_card_rounded,
      'ride_payment' => Icons.directions_car_rounded,
      'train_payment' => Icons.train_rounded,
      'refund' => Icons.replay_circle_filled_rounded,
      _ => Icons.currency_rupee_rounded,
    };
  }

  Color get _amountColor =>
      tx.isCredit ? AppColors.uiFF0A7A42 : palette.textPrimary;

  String get _sourceLabel {
    return switch (tx.source.toLowerCase()) {
      'ride_payment' => 'Cab payment',
      'train_payment' => 'Train ticket payment',
      'topup' => 'Wallet top-up',
      _ => tx.source,
    };
  }

  String get _amountLabel =>
      '${tx.isCredit ? '+' : '-'}₹${tx.amount.value.toStringAsFixed(0)}';

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
      leading: Container(
        width: 38,
        height: 38,
        decoration: BoxDecoration(
          color: AppColors.primary.withValues(alpha: 0.08),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(_icon, color: AppColors.primary, size: 18),
      ),
      title: Row(
        children: [
          Expanded(
            child: Text(
              tx.description?.isNotEmpty == true ? tx.description! : _sourceLabel,
              style: TextStyle(
                fontWeight: FontWeight.w700,
                fontSize: 13,
                color: palette.textPrimary,
              ),
              overflow: TextOverflow.ellipsis,
            ),
          ),
          Text(
            _amountLabel,
            style: TextStyle(fontWeight: FontWeight.w900, color: _amountColor),
          ),
        ],
      ),
      subtitle: Row(
        children: [
          Expanded(
            child: Text(
              _date,
              style: TextStyle(fontSize: 11, color: palette.textMuted),
            ),
          ),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
            decoration: BoxDecoration(
              color: _statusColor.withValues(alpha: 0.10),
              borderRadius: BorderRadius.circular(20),
            ),
            child: Text(
              tx.status,
              style: TextStyle(
                fontSize: 10,
                fontWeight: FontWeight.w800,
                color: _statusColor,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
