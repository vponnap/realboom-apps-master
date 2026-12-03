import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/models/money.dart';
import '../../../../core/models/money_constants.dart';
import '../../../../core/storage/bank_details_store.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../widgets/driver_detail_scaffold.dart';
import '../wallet_constants.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../../dashboard/data/driver_wallet_repository.dart';
import '../../../dashboard/domain/dashboard_models.dart';
import '../../../profile/data/payout_account_repository.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

class WalletScreen extends ConsumerStatefulWidget {
  const WalletScreen({super.key});

  @override
  ConsumerState<WalletScreen> createState() => _WalletScreenState();
}

class _WalletScreenState extends ConsumerState<WalletScreen> {
  late Future<(List<DriverPaymentRecord>, EarningsSummary, List<DriverPayoutRecord>)>
      _future;
  late Future<Money?> _creditBalance;

  @override
  void initState() {
    super.initState();
    _load();
  }

  void _load() {
    final driverId = ref.read(authStateProvider).driverId ?? '';
    final repo = ref.read(dashboardRepositoryProvider);
    _creditBalance = ref.read(driverWalletRepositoryProvider).fetchBalance();
    _future = Future.wait([
      repo.fetchDriverPayments(driverId),
      repo.fetchEarnings(driverId),
      repo.fetchPayoutHistory(driverId),
    ]).then((r) => (
          r[0] as List<DriverPaymentRecord>,
          r[1] as EarningsSummary,
          r[2] as List<DriverPayoutRecord>,
        ));
  }

  @override
  Widget build(BuildContext context) {
    final driverId = ref.watch(authStateProvider).driverId;
    final palette = context.palette;

    if (driverId == null) {
      return const DriverDetailScaffold(
        title: 'Driver Wallet',
        subtitle: 'Payouts and transaction activity',
        icon: Icons.account_balance_wallet_rounded,
        child: Center(child: Text('Not authenticated')),
      );
    }

    return DriverDetailScaffold(
      title: 'Driver Wallet',
      subtitle: 'Payouts and transaction activity',
      icon: Icons.account_balance_wallet_rounded,
      accent: palette.primary,
      child: FutureBuilder<(List<DriverPaymentRecord>, EarningsSummary, List<DriverPayoutRecord>)>(
        future: _future,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return AppScrollView(
              padding: DriverDetailScaffold.listPadding(context),
              children: const [
                SkeletonCard(height: 180),
                SizedBox(height: 16),
                SkeletonCard(height: 140),
              ],
            );
          }

          final payments = snapshot.data?.$1 ?? const [];
          final earnings = snapshot.data?.$2 ?? const EarningsSummary();
          final payouts = snapshot.data?.$3 ?? const [];

          final Map<String, Money> byMonth = {};
          for (final p in payments) {
            final d = displayDateTime(p.createdAt);
            final key = d != null
                ? '${_monthName(d.month)} ${d.year}'
                : 'Unknown';
            final amount = p.amount;
            if (amount == null) continue;
            byMonth[key] = byMonth[key] == null ? amount : byMonth[key]! + amount;
          }

          return RefreshIndicator(
            onRefresh: () async => setState(_load),
            child: AppScrollView(
              padding: DriverDetailScaffold.listPadding(context),
              children: [
                // ── Hero ─────────────────────────────────────────────
                _EarningsHero(earnings: earnings, tripCount: payments.length),

                const SizedBox(height: 16),

                // ── Credit wallet (wallet-paid rides) ─────────────────
                FutureBuilder<Money?>(
                  future: _creditBalance,
                  builder: (context, balance) {
                    final amount = balance.data;
                    if (amount == null) return const SizedBox.shrink();
                    return Padding(
                      padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                      child: Row(
                        children: [
                          Icon(Icons.account_balance_wallet_rounded, color: palette.primary),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Text('Wallet balance', style: Theme.of(context).textTheme.titleSmall),
                          ),
                          Text(
                            amount.format(),
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(color: palette.primary),
                          ),
                        ],
                      ),
                    );
                  },
                ),

                // ── Breakdown card ────────────────────────────────────
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  child: _EarningsBreakdownCard(earnings: earnings, palette: palette),
                ),

                const SizedBox(height: 16),

                // ── Request payout button ─────────────────────────────
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  child: _RequestPayoutButton(
                    driverId: driverId,
                    earnings: earnings,
                    palette: palette,
                    onSuccess: () => setState(_load),
                  ),
                ),

                const SizedBox(height: 20),

                // ── Payout history ────────────────────────────────────
                if (payouts.isNotEmpty) ...[
                  const Padding(
                    padding: EdgeInsets.symmetric(horizontal: 16),
                    child: _SectionLabel('Payout History'),
                  ),
                  const SizedBox(height: 10),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    child: _PayoutHistoryGroup(payouts: payouts, palette: palette),
                  ),
                  const SizedBox(height: 20),
                ],

                // ── Monthly breakdown ─────────────────────────────────
                if (byMonth.isNotEmpty) ...[
                  const Padding(
                    padding: EdgeInsets.symmetric(horizontal: 16),
                    child: _SectionLabel('Monthly Breakdown (Gross)'),
                  ),
                  const SizedBox(height: 10),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    child: _MonthlyGroup(byMonth: byMonth, palette: palette),
                  ),
                  const SizedBox(height: 20),
                ],

                // ── Empty state ───────────────────────────────────────
                if (byMonth.isEmpty && payouts.isEmpty)
                  Padding(
                    padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                    child: _EmptyCard(palette: palette),
                  ),

                const SizedBox(height: 20),

                // ── Withdrawal info ───────────────────────────────────
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  child: _WithdrawalCard(palette: palette),
                ),
              ],
            ),
          );
        },
      ),
    );
  }

  static String _monthName(int month) {
    const months = [
      'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
      'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec',
    ];
    return months[month - 1];
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Earnings hero header
// ─────────────────────────────────────────────────────────────────────────────

class _EarningsHero extends StatelessWidget {
  const _EarningsHero({required this.earnings, required this.tripCount});

  final EarningsSummary earnings;
  final int tripCount;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.04),
            blurRadius: 14,
            offset: const Offset(0, 5),
          ),
        ],
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Gradient header strip
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 14),
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: [palette.primaryDark, palette.primary],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
            ),
            child: Row(
              children: [
                const Icon(Icons.account_balance_wallet_rounded,
                    color: Colors.white, size: 20),
                const SizedBox(width: 10),
                Text(
                  'Driver Wallet',
                  style: const TextStyle(
                    color: Colors.white,
                    fontWeight: FontWeight.w700,
                    fontSize: 15,
                  ),
                ),
                const Spacer(),
                Container(
                  padding: const EdgeInsets.symmetric(
                      horizontal: 10, vertical: 5),
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.20),
                    borderRadius: BorderRadius.circular(20),
                  ),
                  child: Row(
                    children: [
                      const Icon(Icons.directions_car_filled_rounded,
                          color: Colors.white, size: 12),
                      const SizedBox(width: 4),
                      Text(
                        '$tripCount trip${tripCount != 1 ? 's' : ''}',
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          // White body
          Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('Net Earnings (This Month)',
                    style: TextStyle(
                        color: palette.textSecondary, fontSize: 13)),
                const SizedBox(height: 6),
                Text(Money.formatOrZero(earnings.netMonthly),
                    style: Theme.of(context).textTheme.headlineSmall),
                const SizedBox(height: 16),
                Row(
                  children: [
                    Expanded(
                      child: _StatChip(
                        label: 'Available',
                        value: Money.formatOrZero(earnings.availableForPayout),
                        icon: Icons.account_balance_rounded,
                        valueColor: palette.statusGreen,
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: _StatChip(
                        label: 'Platform Fee',
                        value: Money.formatOrZero(earnings.platformFeeMonthly),
                        icon: Icons.percent_rounded,
                        valueColor: palette.requestOrange,
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _StatChip extends StatelessWidget {
  const _StatChip({
    required this.label,
    required this.value,
    required this.icon,
    this.valueColor,
  });

  final String label;
  final String value;
  final IconData icon;
  final Color? valueColor;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: palette.border),
      ),
      child: Row(
        children: [
          Icon(icon, color: palette.primary, size: 14),
          const SizedBox(width: 6),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(label,
                    style: TextStyle(color: palette.textMuted, fontSize: 10)),
                Text(
                  value,
                  style: TextStyle(
                    color: valueColor ?? palette.textPrimary,
                    fontSize: 12,
                    fontWeight: FontWeight.w800,
                  ),
                  overflow: TextOverflow.ellipsis,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Earnings breakdown card — gross / fee / net for daily · weekly · monthly
// ─────────────────────────────────────────────────────────────────────────────

class _EarningsBreakdownCard extends StatelessWidget {
  const _EarningsBreakdownCard(
      {required this.earnings, required this.palette});

  final EarningsSummary earnings;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    final code = (earnings.monthly ?? earnings.weekly ?? earnings.daily)?.code;
    double v(Money? m) => m?.amount ?? 0;
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          _BreakdownHeader(palette: palette),
          Divider(height: 1, color: palette.border),
          _BreakdownRow(
            label: 'Today',
            gross: v(earnings.daily),
            fee: v(earnings.daily) - v(earnings.netDaily),
            net: v(earnings.netDaily),
            currencyCode: code,
            palette: palette,
          ),
          Divider(height: 1, indent: 14, color: palette.border),
          _BreakdownRow(
            label: 'This Week',
            gross: v(earnings.weekly),
            fee: v(earnings.weekly) - v(earnings.netWeekly),
            net: v(earnings.netWeekly),
            currencyCode: code,
            palette: palette,
          ),
          Divider(height: 1, indent: 14, color: palette.border),
          _BreakdownRow(
            label: 'This Month',
            gross: v(earnings.monthly),
            fee: v(earnings.platformFeeMonthly),
            net: v(earnings.netMonthly),
            currencyCode: code,
            palette: palette,
            highlight: true,
          ),
        ],
      ),
    );
  }
}

class _BreakdownHeader extends StatelessWidget {
  const _BreakdownHeader({required this.palette});
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      child: Row(
        children: [
          Expanded(
            flex: 3,
            child: Text('Period',
                style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                    color: palette.textMuted)),
          ),
          _HeaderCell('Gross', palette),
          _HeaderCell('Fee (20%)', palette),
          _HeaderCell('Net', palette),
        ],
      ),
    );
  }
}

class _HeaderCell extends StatelessWidget {
  const _HeaderCell(this.text, this.palette);
  final String text;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      flex: 2,
      child: Text(
        text,
        textAlign: TextAlign.right,
        style: TextStyle(
            fontSize: 10, fontWeight: FontWeight.w700, color: palette.textMuted),
      ),
    );
  }
}

class _BreakdownRow extends StatelessWidget {
  const _BreakdownRow({
    required this.label,
    required this.gross,
    required this.fee,
    required this.net,
    required this.currencyCode,
    required this.palette,
    this.highlight = false,
  });

  final String label;
  final double gross;
  final double fee;
  final double net;
  final String? currencyCode;
  final AppPalette palette;
  final bool highlight;

  @override
  Widget build(BuildContext context) {
    return Container(
      color: highlight
          ? palette.primary.withValues(alpha: 0.04)
          : Colors.transparent,
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      child: Row(
        children: [
          Expanded(
            flex: 3,
            child: Text(
              label,
              style: TextStyle(
                fontSize: 13,
                fontWeight: highlight ? FontWeight.w800 : FontWeight.w600,
                color: palette.textPrimary,
              ),
            ),
          ),
          Expanded(
            flex: 2,
            child: Text(
              Money.formatValue(gross, currencyCode, decimalDigits: 0),
              textAlign: TextAlign.right,
              style: TextStyle(fontSize: 12, color: palette.textSecondary),
            ),
          ),
          Expanded(
            flex: 2,
            child: Text(
              '−${Money.formatValue(fee, currencyCode, decimalDigits: 0)}',
              textAlign: TextAlign.right,
              style: TextStyle(fontSize: 12, color: palette.requestOrange),
            ),
          ),
          Expanded(
            flex: 2,
            child: Text(
              Money.formatValue(net, currencyCode, decimalDigits: 0),
              textAlign: TextAlign.right,
              style: TextStyle(
                fontSize: 12,
                fontWeight: FontWeight.w800,
                color: palette.statusGreen,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Request payout button
// ─────────────────────────────────────────────────────────────────────────────

class _RequestPayoutButton extends ConsumerStatefulWidget {
  const _RequestPayoutButton({
    required this.driverId,
    required this.earnings,
    required this.palette,
    required this.onSuccess,
  });

  final String driverId;
  final EarningsSummary earnings;
  final AppPalette palette;
  final VoidCallback onSuccess;

  @override
  ConsumerState<_RequestPayoutButton> createState() =>
      _RequestPayoutButtonState();
}

class _RequestPayoutButtonState extends ConsumerState<_RequestPayoutButton> {
  bool _loading = false;

  /// Currency of the payout: the one the earnings service reports the available amount in.
  String get _code => widget.earnings.availableForPayout?.code ?? MoneyConstants.defaultCode;

  String get _minPayoutText => Money.formatValue(WalletConstants.minPayoutValue, _code, decimalDigits: 0);

  Future<void> _showDialog() async {
    final available = widget.earnings.availableForPayout?.amount ?? 0;
    final code = _code;
    final minPayout = _minPayoutText;
    if (available < WalletConstants.minPayoutValue) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text('Minimum payout is $minPayout. Earn more to request.')));
      return;
    }

    final store = ref.read(bankDetailsStoreProvider);
    final saved = await store.load();
    if (!mounted) return;
    final controller =
        TextEditingController(text: available.toStringAsFixed(0));
    final holderController = TextEditingController(text: saved.accountHolderName);
    final accountController = TextEditingController(text: saved.accountNumber);
    final ifscController = TextEditingController(text: saved.ifscCode);
    final bankNameController = TextEditingController(text: saved.bankName);
    final formKey = GlobalKey<FormState>();

    String? requiredField(String? v) =>
        (v == null || v.trim().isEmpty) ? 'Required' : null;

    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        backgroundColor: widget.palette.card,
        title: const Text('Request Payout'),
        content: SingleChildScrollView(
          child: Form(
            key: formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Available: ${Money.formatValue(available, code)}',
                  style: TextStyle(
                      color: widget.palette.textSecondary, fontSize: 13),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: controller,
                  keyboardType: TextInputType.number,
                  autofocus: true,
                  decoration: InputDecoration(
                    labelText: 'Amount (min $minPayout)',
                    prefixText: '${Money.symbolFor(code)} ',
                  ),
                ),
                const SizedBox(height: 8),
                TextFormField(
                  controller: holderController,
                  textCapitalization: TextCapitalization.words,
                  decoration:
                      const InputDecoration(labelText: 'Account Holder Name'),
                  validator: requiredField,
                ),
                const SizedBox(height: 8),
                TextFormField(
                  controller: accountController,
                  keyboardType: TextInputType.number,
                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                  decoration:
                      const InputDecoration(labelText: 'Account Number'),
                  validator: (v) {
                    final value = v?.trim() ?? '';
                    if (value.isEmpty) return 'Required';
                    if (!RegExp(r'^\d+$').hasMatch(value)) {
                      return 'Digits only';
                    }
                    return null;
                  },
                ),
                const SizedBox(height: 8),
                TextFormField(
                  controller: ifscController,
                  textCapitalization: TextCapitalization.characters,
                  inputFormatters: [
                    FilteringTextInputFormatter.allow(RegExp(r'[A-Za-z0-9]')),
                    LengthLimitingTextInputFormatter(11),
                  ],
                  decoration: const InputDecoration(labelText: 'IFSC Code'),
                  validator: (v) {
                    final value = v?.trim() ?? '';
                    if (value.isEmpty) return 'Required';
                    if (!RegExp(r'^[A-Za-z0-9]{11}$').hasMatch(value)) {
                      return 'Enter the 11-character IFSC code';
                    }
                    return null;
                  },
                ),
                const SizedBox(height: 8),
                TextFormField(
                  controller: bankNameController,
                  textCapitalization: TextCapitalization.words,
                  decoration: const InputDecoration(labelText: 'Bank Name'),
                  validator: requiredField,
                ),
                const SizedBox(height: 8),
                Text(
                  'Funds will be transferred to this bank account within 2–3 business days. Details are saved securely on this device.',
                  style: TextStyle(
                      color: widget.palette.textMuted,
                      fontSize: 11,
                      height: 1.4),
                ),
              ],
            ),
          ),
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('Cancel')),
          ElevatedButton(
              onPressed: () {
                if (formKey.currentState?.validate() ?? false) {
                  Navigator.pop(ctx, true);
                }
              },
              child: const Text('Request')),
        ],
      ),
    );

    final bank = BankDetails(
      accountHolderName: holderController.text.trim(),
      accountNumber: accountController.text.trim(),
      ifscCode: ifscController.text.trim().toUpperCase(),
      bankName: bankNameController.text.trim(),
    );
    final amountText = controller.text;
    controller.dispose();
    holderController.dispose();
    accountController.dispose();
    ifscController.dispose();
    bankNameController.dispose();

    if (confirmed != true || !mounted) return;

    final amount = double.tryParse(amountText.trim());
    if (amount == null || amount < WalletConstants.minPayoutValue) {
      ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Enter a valid amount (min $minPayout)')));
      return;
    }
    if (amount > available) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text(
              'Amount exceeds available balance ${Money.formatValue(available, code, decimalDigits: 0)}')));
      return;
    }

    setState(() => _loading = true);
    try {
      await store.save(bank);
      // Keep the driver profile's account in step (best effort: the payout request carries the details anyway).
      try {
        await ref.read(payoutAccountRepositoryProvider).save(widget.driverId, bank);
      } catch (_) {
        // Saved on the device; the profile copy is retried on the next payout.
      }
      await ref.read(dashboardRepositoryProvider).requestPayout(
            driverId: widget.driverId,
            requestedAmount: Money.of(amount, code),
            accountHolderName: bank.accountHolderName,
            accountNumber: bank.accountNumber,
            ifscCode: bank.ifscCode,
            bankName: bank.bankName,
          );
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
            content: Text(
                'Payout request of ${Money.formatValue(amount, code, decimalDigits: 0)} submitted!')));
        widget.onSuccess();
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text(e.toString().replaceAll('Exception: ', ''))));
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final available = widget.earnings.availableForPayout?.amount ?? 0;
    final canRequest = available >= WalletConstants.minPayoutValue && !_loading;

    return SizedBox(
      width: double.infinity,
      child: ElevatedButton.icon(
        onPressed: canRequest ? _showDialog : null,
        style: ElevatedButton.styleFrom(
          backgroundColor: widget.palette.primary,
          foregroundColor: Colors.white,
          disabledBackgroundColor: widget.palette.primary.withValues(alpha: 0.38),
          padding: const EdgeInsets.symmetric(vertical: 14),
          shape:
              RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
        icon: _loading
            ? const SizedBox(
                width: 16,
                height: 16,
                child: CircularProgressIndicator(
                    strokeWidth: 2, color: Colors.white))
            : const Icon(Icons.account_balance_rounded, size: 18),
        label: Text(
          available < WalletConstants.minPayoutValue
              ? 'Insufficient Balance (min $_minPayoutText)'
              : 'Request Payout  ·  ${Money.formatValue(available, _code, decimalDigits: 0)} available',
          style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Payout history
// ─────────────────────────────────────────────────────────────────────────────

class _PayoutHistoryGroup extends StatelessWidget {
  const _PayoutHistoryGroup(
      {required this.payouts, required this.palette});

  final List<DriverPayoutRecord> payouts;
  final AppPalette palette;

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
          for (int i = 0; i < payouts.length; i++) ...[
            _PayoutTile(payout: payouts[i], palette: palette),
            if (i < payouts.length - 1)
              Divider(height: 1, indent: 60, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class _PayoutTile extends StatelessWidget {
  const _PayoutTile({required this.payout, required this.palette});

  final DriverPayoutRecord payout;
  final AppPalette palette;

  Color _statusColor(AppPalette palette) {
    if (payout.isCompleted) return palette.statusGreen;
    if (payout.isFailed) return palette.error;
    if (payout.isProcessing) return palette.supportPurple;
    return palette.requestOrange; // PENDING
  }

  String get _date {
    if (payout.requestedAt == null) return '—';
    try {
      return formatInZone(
        payout.requestedAt,
        'd MMM, h:mm a',
        fallback: payout.requestedAt!,
      );
    } catch (_) {
      return payout.requestedAt!;
    }
  }

  @override
  Widget build(BuildContext context) {
    final statusColor = _statusColor(palette);
    return ListTile(
      contentPadding:
          const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
      leading: Container(
        width: 38,
        height: 38,
        decoration: BoxDecoration(
          color: statusColor.withValues(alpha: 0.10),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(Icons.account_balance_rounded,
            color: statusColor, size: 18),
      ),
      title: Row(
        children: [
          Expanded(
            child: Text(
              payout.bankName ?? 'Bank Transfer',
              style: TextStyle(
                  fontWeight: FontWeight.w700,
                  fontSize: 13,
                  color: palette.textPrimary),
              overflow: TextOverflow.ellipsis,
            ),
          ),
          Text(
            Money.formatOrZero(payout.requestedAmount, decimalDigits: 0),
            style: TextStyle(
              fontWeight: FontWeight.w900,
              color: payout.isCompleted
                  ? palette.statusGreen
                  : palette.textPrimary,
            ),
          ),
        ],
      ),
      subtitle: Row(
        children: [
          Expanded(
            child: Text(
              payout.utrNumber != null
                  ? 'UTR: ${payout.utrNumber}'
                  : _date,
              style:
                  TextStyle(fontSize: 11, color: palette.textMuted),
            ),
          ),
          Container(
            padding:
                const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
            decoration: BoxDecoration(
              color: statusColor.withValues(alpha: 0.10),
              borderRadius: BorderRadius.circular(20),
            ),
            child: Text(
              payout.status,
              style: TextStyle(
                  fontSize: 10,
                  fontWeight: FontWeight.w800,
                  color: statusColor),
            ),
          ),
        ],
      ),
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
    return Text(
      text.toUpperCase(),
      style: TextStyle(
        color: context.palette.textMuted,
        fontSize: 11,
        fontWeight: FontWeight.w700,
        letterSpacing: 0.8,
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Monthly breakdown group
// ─────────────────────────────────────────────────────────────────────────────

class _MonthlyGroup extends StatelessWidget {
  const _MonthlyGroup({required this.byMonth, required this.palette});

  final Map<String, Money> byMonth;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    final entries = byMonth.entries.toList();
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          for (int i = 0; i < entries.length; i++) ...[
            _MonthTile(entry: entries[i], palette: palette),
            if (i < entries.length - 1)
              Divider(height: 1, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class _MonthTile extends StatelessWidget {
  const _MonthTile({required this.entry, required this.palette});

  final MapEntry<String, Money> entry;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding:
          const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
      leading: Container(
        width: 36,
        height: 36,
        decoration: BoxDecoration(
          color: palette.primary.withValues(alpha: 0.10),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(Icons.calendar_month_outlined,
            color: palette.primary, size: 18),
      ),
      title: Text(
        entry.key,
        style: TextStyle(
          fontWeight: FontWeight.w700,
          fontSize: 14,
          color: palette.textPrimary,
        ),
      ),
      trailing: Text(
        entry.value.format(decimalDigits: 0),
        style: TextStyle(
          fontSize: 16,
          fontWeight: FontWeight.w900,
          color: palette.statusGreen,
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Empty state
// ─────────────────────────────────────────────────────────────────────────────

class _EmptyCard extends StatelessWidget {
  const _EmptyCard({required this.palette});

  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(28),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          Icon(Icons.account_balance_wallet_outlined,
              size: 48, color: palette.textMuted),
          const SizedBox(height: 12),
          Text(
            'No transactions yet',
            style: TextStyle(
              color: palette.textPrimary,
              fontWeight: FontWeight.w700,
              fontSize: 15,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Your ride earnings will appear here',
            style: TextStyle(color: palette.textMuted, fontSize: 13),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Withdrawal info card
// ─────────────────────────────────────────────────────────────────────────────

class _WithdrawalCard extends StatelessWidget {
  const _WithdrawalCard({required this.palette});

  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.035),
            blurRadius: 14,
            offset: const Offset(0, 5),
          ),
        ],
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 38,
            height: 38,
            decoration: BoxDecoration(
              color: palette.primary.withValues(alpha: 0.10),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(Icons.info_outline_rounded,
                color: palette.primary, size: 18),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Payout Schedule',
                  style: TextStyle(
                    fontWeight: FontWeight.w800,
                    color: palette.textPrimary,
                    fontSize: 13,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  'Payouts are processed within 2–3 business days to your registered bank account. '
                  'A 20% platform fee is deducted from each completed ride.',
                  style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 12,
                    height: 1.5,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
