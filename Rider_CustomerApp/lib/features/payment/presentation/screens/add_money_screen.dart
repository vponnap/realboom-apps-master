import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';
import 'package:razorpay_flutter/razorpay_flutter.dart';

import '../../../../core/phone_numbers.dart';
import '../../../../core/config/app_config.dart';
import '../../../../core/payment/razorpay_launcher.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../auth/data/auth_repository.dart';
import '../../data/payment_repository.dart';
import '../../../wallet_credits/data/wallet_credits_repository.dart';

// ── Add Money Screen ──────────────────────────────────────────────────────────

class AddMoneyScreen extends ConsumerStatefulWidget {
  const AddMoneyScreen({super.key});

  @override
  ConsumerState<AddMoneyScreen> createState() => _AddMoneyScreenState();
}

class _AddMoneyScreenState extends ConsumerState<AddMoneyScreen> {
  /// Balance of the shared RealBoom wallet; 0 when it can not be read, so the screen still works.
  Future<double> _creditsBalance() async {
    try {
      final summary = await ref.read(walletCreditsRepositoryProvider).getSummary();
      return summary.balance.doubleValue;
    } catch (_) {
      return 0;
    }
  }

  // ── state ─────────────────────────────────────────────────────────────────
  double _walletBalance = 0;
  bool _loading = true;
  int? _selectedQuick;
  final _customCtrl = TextEditingController();
  String _paymentMethod = 'UPI';
  bool _paying = false;
  bool _infoExpanded = false;

  String? _userId;
  String _userName = 'Customer';
  String _userEmail = '';
  String _userPhone = '';

  // Stored between session-creation and the checkout SDK's callback
  String? _pendingTopupId;

  late final Razorpay _razorpay;

  // ── computed ──────────────────────────────────────────────────────────────
  int get _amount {
    if (_selectedQuick != null) return _selectedQuick!;
    return int.tryParse(_customCtrl.text.trim()) ?? 0;
  }

  double get _gst => _amount * 0.18;
  double get _total => _amount + _gst;

  static const List<int> _quickAmounts = [500, 1000, 2000, 4000, 5000, 8000];

  // ── lifecycle ─────────────────────────────────────────────────────────────
  @override
  void initState() {
    super.initState();
    if (!kIsWeb) {
      _razorpay = Razorpay();
      _razorpay.on(Razorpay.EVENT_PAYMENT_SUCCESS, _handlePaymentSuccess);
      _razorpay.on(Razorpay.EVENT_PAYMENT_ERROR, _handlePaymentError);
    }
    Future.microtask(_load);
    _customCtrl.addListener(() {
      if (_customCtrl.text.isNotEmpty) {
        setState(() => _selectedQuick = null);
      } else {
        setState(() {});
      }
    });
  }

  @override
  void dispose() {
    if (!kIsWeb) _razorpay.clear();
    _customCtrl.dispose();
    super.dispose();
  }

  // ── data load ─────────────────────────────────────────────────────────────
  Future<void> _load() async {
    try {
      final storage = ref.read(secureStorageProvider);
      final userId = await storage.getUserId();
      if (userId == null || userId.isEmpty) {
        if (mounted) setState(() => _loading = false);
        return;
      }
      // A top-up is credited to the customer's one wallet, the RealBoom credits
      // (Rider_WalletService), so that is the balance shown here.
      final profile =
          await ref.read(authRepositoryProvider).getUserProfile(userId);
      final balance = await _creditsBalance();
      if (mounted) {
        setState(() {
          _userId = userId;
          _walletBalance = balance;
          _userName = profile['name']?.toString() ??
              profile['fullName']?.toString() ??
              'Customer';
          _userEmail = profile['email']?.toString() ?? '';
          _userPhone = profile['phoneNumber']?.toString() ??
              profile['phone']?.toString() ??
              '';
          _loading = false;
        });
      }
    } catch (_) {
      if (mounted) setState(() => _loading = false);
    }
  }

  // ── payment ───────────────────────────────────────────────────────────────
  Future<void> _pay() async {
    if (_userId == null) return;
    if (_amount < 10) {
      ScaffoldMessenger.of(context)
          .showSnackBar(const SnackBar(content: Text('Minimum amount is ₹10.')));
      return;
    }
    if (_amount > 50000) {
      ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Maximum amount per transaction is ₹50,000.')));
      return;
    }
    setState(() => _paying = true);
    try {
      final session = await ref
          .read(paymentRepositoryProvider)
          .createTopupSession(customerId: _userId!, amount: _total);

      _pendingTopupId = session.topupId;

      final options = <String, dynamic>{
        'key': session.razorpayKeyId ?? AppConfig.razorpayKeyId,
        'amount': session.razorpayAmountInPaise,
        'currency': session.razorpayCurrency ?? 'INR',
        'name': 'BEST RIDE',
        'description': 'Wallet Recharge',
        'order_id': session.razorpayOrderId,
        'prefill': {
          'name': _userName,
          'email': _userEmail,
          // E.164 so Razorpay prefills the right country, whatever the stored shape.
          'contact': PhoneNumbers.normalize(_userPhone) ?? _userPhone,
        },
        'theme': {'color': AppColors.primaryLightHex},
      };

      if (kIsWeb) {
        openRazorpayWeb(
          options,
          (paymentId, orderId, signature) => _awaitConfirmation(),
          (msg) {
            setState(() => _paying = false);
            if (mounted) {
              ScaffoldMessenger.of(context)
                  .showSnackBar(SnackBar(content: Text(msg)));
            }
          },
        );
      } else {
        _razorpay.open(options);
        // _paying is reset in the Razorpay callbacks
      }
    } catch (e) {
      setState(() => _paying = false);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text('Could not initiate payment: $e')));
      }
    }
  }

  void _handlePaymentSuccess(PaymentSuccessResponse response) {
    _awaitConfirmation();
  }

  void _handlePaymentError(PaymentFailureResponse response) {
    setState(() => _paying = false);
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text(response.message ?? 'Payment cancelled or failed.')));
    }
  }

  /// The checkout SDK's own success callback is never proof the gateway
  /// actually captured the payment — only Rider_PaymentService's webhook (or,
  /// for PayU/Toucan/PineLabs, its status-poll job) confirms that. Poll the
  /// topup session briefly for that confirmation rather than crediting the
  /// wallet display on the client's say-so.
  Future<void> _awaitConfirmation() async {
    final topupId = _pendingTopupId;
    if (topupId == null) {
      setState(() => _paying = false);
      return;
    }
    const maxAttempts = 10;
    for (var attempt = 0; attempt < maxAttempts; attempt++) {
      await Future.delayed(const Duration(milliseconds: 1500));
      if (!mounted) return;
      try {
        final session =
            await ref.read(paymentRepositoryProvider).getTopupStatus(topupId);
        if (session.isCaptured) {
          final balance = await _creditsBalance();
          if (!mounted) return;
          setState(() {
            _walletBalance = balance;
            _paying = false;
          });
          _showSuccess();
          return;
        }
        if (session.isFailed) {
          if (!mounted) return;
          setState(() => _paying = false);
          ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
              content: Text('Payment could not be confirmed. Please try again.')));
          return;
        }
      } catch (_) {
        // Transient — keep polling for the remaining attempts.
      }
    }
    if (!mounted) return;
    setState(() => _paying = false);
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
        content: Text(
            "We're still confirming your payment. Check your wallet balance shortly.")));
  }

  void _showSuccess() {
    showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (_) => Dialog(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
        child: Padding(
          padding: const EdgeInsets.all(28),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 72,
                height: 72,
                decoration: BoxDecoration(
                  color: AppColors.uiFF0A7A42.withValues(alpha: 0.12),
                  shape: BoxShape.circle,
                ),
                child: Icon(
                  Icons.check_circle_rounded,
                  color: AppColors.uiFF0A7A42,
                  size: 44,
                ),
              ),
              const SizedBox(height: 16),
              Text(
                'Payment Successful',
                style: TextStyle(fontSize: 18, fontWeight: FontWeight.w900),
              ),
              const SizedBox(height: 8),
              Text(
                'Amount will be added to your wallet instantly after successful payment',
                textAlign: TextAlign.center,
                style: TextStyle(color: context.palette.textMuted, fontSize: 13),
              ),
              const SizedBox(height: 20),
              FilledButton(
                onPressed: () {
                  Navigator.pop(context);
                  Navigator.pop(context);
                },
                style: FilledButton.styleFrom(
                  minimumSize: const Size.fromHeight(46),
                  shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(12)),
                ),
                child: Text('Done'),
              ),
            ],
          ),
        ),
      ),
    );
  }

  // ── helpers ───────────────────────────────────────────────────────────────
  String _fmt(int amount) =>
      NumberFormat('#,###', 'en_IN').format(amount);

  // ── build ─────────────────────────────────────────────────────────────────
  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final screenWidth = MediaQuery.of(context).size.width;
    final bottomPadding = MediaQuery.of(context).padding.bottom;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: _buildAppBar(palette),
      body: _loading
          ? const AppLoadingState(label: 'Loading your wallet...')
          : ListView(
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.all(20),
              children: [
                _buildBalanceRow(palette),
                const SizedBox(height: 18),
                _buildSectionLabel('QUICK ADD'),
                const SizedBox(height: 10),
                _buildQuickChips(palette, screenWidth),
                const SizedBox(height: 16),
                _buildSectionLabel('CUSTOM AMOUNT'),
                const SizedBox(height: 10),
                _buildCustomField(palette),
                const SizedBox(height: 16),
                _buildInfoCard(palette),
                AnimatedSize(
                  duration: const Duration(milliseconds: 300),
                  curve: Curves.easeInOut,
                  child: _amount > 0
                      ? Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const SizedBox(height: 16),
                            _buildWalletInfoRow(palette),
                            const SizedBox(height: 14),
                            _buildPaymentSummary(palette),
                            const SizedBox(height: 14),
                            _buildPaymentMethod(palette),
                          ],
                        )
                      : const SizedBox.shrink(),
                ),
                const SizedBox(height: 16),
              ],
            ),
      bottomNavigationBar: _buildBottomBar(palette, bottomPadding),
    );
  }

  // ── AppBar ────────────────────────────────────────────────────────────────
  PreferredSizeWidget _buildAppBar(AppPalette palette) {
    return AppBar(
      elevation: 0,
      scrolledUnderElevation: 0,
      automaticallyImplyLeading: false,
      titleSpacing: 16,
      title: Row(
        children: [
          GestureDetector(
            onTap: () => Navigator.pop(context),
            child: Container(
              width: 38,
              height: 38,
              decoration: BoxDecoration(
                color: palette.textOnPrimary.withValues(alpha: 0.14),
                borderRadius: BorderRadius.circular(19),
              ),
              child: Icon(
                Icons.arrow_back_rounded,
                size: 20,
                color: palette.textOnPrimary,
              ),
            ),
          ),
          const SizedBox(width: 12),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Text(
                'Add Money to Wallet',
                style: TextStyle(
                  color: palette.textOnPrimary,
                  fontSize: 16,
                  fontWeight: FontWeight.w800,
                ),
              ),
              Text(
                'Choose amount to add',
                style: TextStyle(
                  color: palette.textOnPrimary.withValues(alpha: 0.72),
                  fontSize: 12,
                  fontWeight: FontWeight.w400,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  // ── Balance header row ────────────────────────────────────────────────────
  Widget _buildBalanceRow(AppPalette palette) {
    final showNew = _amount > 0;
    return Row(
      children: [
        Expanded(child: _BalanceCard(
          label: 'Current Balance',
          amount: '₹${_fmt(_walletBalance.toInt())}',
          labelColor: palette.textSecondary,
          amountColor: palette.textPrimary,
          palette: palette,
        )),
        if (showNew) ...[
          const SizedBox(width: 10),
          Expanded(child: _BalanceCard(
            label: 'New Balance',
            amount: '₹${_fmt((_walletBalance + _amount).toInt())}',
            labelColor: AppColors.uiFF0A7A42,
            amountColor: AppColors.uiFF0A7A42,
            palette: palette,
          )),
        ],
      ],
    );
  }

  // ── Section label ─────────────────────────────────────────────────────────
  Widget _buildSectionLabel(String text) {
    return Text(
      text,
      style: TextStyle(
        fontSize: 11,
        fontWeight: FontWeight.w700,
        color: context.palette.textMuted,
        letterSpacing: 0.8,
      ),
    );
  }

  // ── Quick amount chips ────────────────────────────────────────────────────
  Widget _buildQuickChips(AppPalette palette, double screenWidth) {
    final chipWidth = (screenWidth - 52) / 3;
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: _quickAmounts.map((amount) {
        final selected = _selectedQuick == amount;
        return GestureDetector(
          onTap: () {
            setState(() {
              _selectedQuick = selected ? null : amount;
              if (!selected) _customCtrl.clear();
            });
          },
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 180),
            width: chipWidth,
            height: 48,
            decoration: BoxDecoration(
              color: selected ? AppColors.primary : palette.card,
              borderRadius: BorderRadius.circular(24),
              border: Border.all(
                color: selected
                    ? AppColors.primary
                    : palette.border,
              ),
            ),
            alignment: Alignment.center,
            child: Text(
              '₹${_fmt(amount)}',
              style: TextStyle(
                fontSize: 14,
                fontWeight: FontWeight.w700,
                color: selected ? AppColors.white : palette.textPrimary,
              ),
            ),
          ),
        );
      }).toList(),
    );
  }

  // ── Custom amount field ───────────────────────────────────────────────────
  Widget _buildCustomField(AppPalette palette) {
    return TextField(
      controller: _customCtrl,
      keyboardType: TextInputType.number,
      style: TextStyle(color: palette.textPrimary),
      decoration: InputDecoration(
        labelText: 'Enter amount',
        labelStyle: TextStyle(color: palette.textSecondary),
        prefixIcon: Icon(Icons.currency_rupee_rounded, color: palette.textSecondary),
        filled: true,
        fillColor: palette.card,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(28),
          borderSide: BorderSide(color: palette.border),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(28),
          borderSide: BorderSide(color: palette.border),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(28),
          borderSide: BorderSide(color: AppColors.primary, width: 1.5),
        ),
      ),
    );
  }

  // ── Info card ─────────────────────────────────────────────────────────────
  Widget _buildInfoCard(AppPalette palette) {
    return Container(
      decoration: BoxDecoration(
        color: AppColors.primary.withValues(alpha: 0.05),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppColors.primary.withValues(alpha: 0.12)),
      ),
      child: Column(
        children: [
          InkWell(
            borderRadius: BorderRadius.circular(14),
            onTap: () => setState(() => _infoExpanded = !_infoExpanded),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
              child: Row(
                children: [
                  Icon(
                    Icons.info_outline_rounded,
                    color: AppColors.accentBlue,
                    size: 20,
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      'Why Maintain Wallet Balance?',
                      style: TextStyle(
                        fontWeight: FontWeight.w700,
                        fontSize: 13,
                        color: palette.textPrimary,
                      ),
                    ),
                  ),
                  AnimatedRotation(
                    turns: _infoExpanded ? 0.5 : 0,
                    duration: const Duration(milliseconds: 200),
                    child: Icon(
                      Icons.keyboard_arrow_down_rounded,
                      color: palette.textSecondary,
                    ),
                  ),
                ],
              ),
            ),
          ),
          if (_infoExpanded) ...[
            Divider(height: 1, color: AppColors.primary.withValues(alpha: 0.12)),
            Padding(
              padding: const EdgeInsets.fromLTRB(14, 12, 14, 14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  _BulletPoint(
                    text: 'Enables auto-pay without delays',
                    color: palette.textSecondary,
                  ),
                  const SizedBox(height: 6),
                  _BulletPoint(
                    text: 'No transaction fees on wallet payments',
                    color: palette.textSecondary,
                  ),
                  const SizedBox(height: 6),
                  _BulletPoint(
                    text: 'All charges in one place',
                    color: palette.textSecondary,
                  ),
                  const SizedBox(height: 12),
                  Container(
                    padding: const EdgeInsets.symmetric(
                        horizontal: 10, vertical: 6),
                    decoration: BoxDecoration(
                      color: AppColors.uiFF0A7A42.withValues(alpha: 0.08),
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(
                          Icons.check_circle_rounded,
                          size: 14,
                          color: AppColors.uiFF0A7A42,
                        ),
                        const SizedBox(width: 6),
                        Text(
                          'Instant Credit',
                          style: TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w700,
                            color: AppColors.uiFF0A7A42,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    'Money reflects instantly after successful payment',
                    style: TextStyle(
                      fontSize: 12,
                      color: palette.textSecondary,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }

  // ── Wallet info row ───────────────────────────────────────────────────────
  Widget _buildWalletInfoRow(AppPalette palette) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: AppColors.uiFF0A7A42.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Container(
            width: 32,
            height: 32,
            decoration: BoxDecoration(
              color: AppColors.uiFF0A7A42.withValues(alpha: 0.12),
              shape: BoxShape.circle,
            ),
            child: Icon(
              Icons.check_rounded,
              size: 18,
              color: AppColors.uiFF0A7A42,
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Payment from Wallet',
                  style: TextStyle(
                    fontWeight: FontWeight.w700,
                    fontSize: 13,
                    color: AppColors.uiFF0A7A42,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  'Amount will be deducted from your wallet\nAvailable Balance: ₹${_fmt(_walletBalance.toInt())}',
                  style: TextStyle(
                    fontSize: 12,
                    color: palette.textSecondary,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  // ── Payment summary ───────────────────────────────────────────────────────
  Widget _buildPaymentSummary(AppPalette palette) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Payment Summary',
          style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
        ),
        const SizedBox(height: 10),
        Container(
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(color: palette.border),
          ),
          child: Column(
            children: [
              _SummaryRow(
                label: 'Recharge Amount',
                value: '₹$_amount.00',
                palette: palette,
              ),
              Divider(height: 1, color: palette.border),
              _SummaryRow(
                label: 'GST (18%)',
                value: '₹${_gst.toStringAsFixed(2)}',
                palette: palette,
              ),
              Divider(height: 1, color: palette.border),
              _SummaryRow(
                label: 'Total Amount',
                value: '₹${_total.toStringAsFixed(2)}',
                palette: palette,
                bold: true,
                valueColor: AppColors.primary,
              ),
            ],
          ),
        ),
      ],
    );
  }

  // ── Payment method ────────────────────────────────────────────────────────
  Widget _buildPaymentMethod(AppPalette palette) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Payment Method',
          style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
        ),
        const SizedBox(height: 10),
        _MenuGroup(
          palette: palette,
          children: [
            _PaymentMethodTile(
              icon: Icons.qr_code_rounded,
              iconColor: AppColors.uiFF0A7A42,
              title: 'UPI',
              subtitle: 'Pay via UPI',
              selected: _paymentMethod == 'UPI',
              onTap: () => setState(() => _paymentMethod = 'UPI'),
              palette: palette,
            ),
            _PaymentMethodTile(
              icon: Icons.credit_card_outlined,
              iconColor: AppColors.primary,
              title: 'Card',
              subtitle: 'Credit/Debit Card',
              selected: _paymentMethod == 'Card',
              onTap: () => setState(() => _paymentMethod = 'Card'),
              palette: palette,
            ),
            _PaymentMethodTile(
              icon: Icons.account_balance_outlined,
              iconColor: AppColors.uiFF6B35C1,
              title: 'Net Banking',
              subtitle: 'Bank Transfer',
              selected: _paymentMethod == 'NetBanking',
              onTap: () => setState(() => _paymentMethod = 'NetBanking'),
              palette: palette,
              isLast: true,
            ),
          ],
        ),
      ],
    );
  }

  // ── Bottom button ─────────────────────────────────────────────────────────
  Widget _buildBottomBar(AppPalette palette, double bottomPadding) {
    final hasAmount = _amount > 0;
    return Container(
      color: palette.background,
      child: Container(
        decoration: BoxDecoration(
          color: palette.background,
          border: Border(top: BorderSide(color: palette.border)),
        ),
        padding: EdgeInsets.fromLTRB(20, 12, 20, 12 + bottomPadding),
        child: SizedBox(
          height: 54,
          child: FilledButton(
            onPressed: hasAmount && !_paying ? _pay : null,
            style: FilledButton.styleFrom(
              backgroundColor: AppColors.primary,
              disabledBackgroundColor:
                  AppColors.accent.withValues(alpha: 0.4),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(14),
              ),
              minimumSize: const Size.fromHeight(54),
            ),
            child: _paying
                ? const SizedBox(
                    width: 22,
                    height: 22,
                    child: CircularProgressIndicator(
                      strokeWidth: 2.5,
                      valueColor: AlwaysStoppedAnimation<Color>(AppColors.white),
                    ),
                  )
                : Text(
                    hasAmount
                        ? 'Proceed to Pay ₹${_total.toStringAsFixed(0)}'
                        : 'Select Amount to Continue',
                    style: TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
          ),
        ),
      ),
    );
  }
}

// ── Sub-widgets ───────────────────────────────────────────────────────────────

class _BalanceCard extends StatelessWidget {
  const _BalanceCard({
    required this.label,
    required this.amount,
    required this.labelColor,
    required this.amountColor,
    required this.palette,
  });

  final String label;
  final String amount;
  final Color labelColor;
  final Color amountColor;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: TextStyle(
              fontSize: 11,
              fontWeight: FontWeight.w600,
              color: labelColor,
            ),
          ),
          const SizedBox(height: 6),
          Text(
            amount,
            style: TextStyle(
              fontSize: 20,
              fontWeight: FontWeight.w900,
              color: amountColor,
            ),
          ),
        ],
      ),
    );
  }
}

class _BulletPoint extends StatelessWidget {
  const _BulletPoint({required this.text, required this.color});

  final String text;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsets.only(top: 5),
          child: Container(
            width: 5,
            height: 5,
            decoration: BoxDecoration(
              color: color,
              shape: BoxShape.circle,
            ),
          ),
        ),
        const SizedBox(width: 8),
        Expanded(
          child: Text(
            text,
            style: TextStyle(fontSize: 13, color: color),
          ),
        ),
      ],
    );
  }
}

class _SummaryRow extends StatelessWidget {
  const _SummaryRow({
    required this.label,
    required this.value,
    required this.palette,
    this.bold = false,
    this.valueColor,
  });

  final String label;
  final String value;
  final AppPalette palette;
  final bool bold;
  final Color? valueColor;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
      child: Row(
        children: [
          Expanded(
            child: Text(
              label,
              style: TextStyle(
                fontSize: 13,
                fontWeight: bold ? FontWeight.w800 : FontWeight.w500,
                color: palette.textPrimary,
              ),
            ),
          ),
          Text(
            value,
            style: TextStyle(
              fontSize: 13,
              fontWeight: bold ? FontWeight.w800 : FontWeight.w600,
              color: valueColor ?? palette.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}

class _MenuGroup extends StatelessWidget {
  const _MenuGroup({required this.palette, required this.children});

  final AppPalette palette;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: children,
      ),
    );
  }
}

class _PaymentMethodTile extends StatelessWidget {
  const _PaymentMethodTile({
    required this.icon,
    required this.iconColor,
    required this.title,
    required this.subtitle,
    required this.selected,
    required this.onTap,
    required this.palette,
    this.isLast = false,
  });

  final IconData icon;
  final Color iconColor;
  final String title;
  final String subtitle;
  final bool selected;
  final VoidCallback onTap;
  final AppPalette palette;
  final bool isLast;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        InkWell(
          onTap: onTap,
          borderRadius: isLast
              ? const BorderRadius.vertical(bottom: Radius.circular(14))
              : BorderRadius.zero,
          child: Padding(
            padding:
                const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
            child: Row(
              children: [
                Container(
                  width: 36,
                  height: 36,
                  decoration: BoxDecoration(
                    color: iconColor.withValues(alpha: 0.10),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Icon(icon, size: 18, color: iconColor),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        title,
                        style: TextStyle(
                          fontWeight: FontWeight.w700,
                          fontSize: 14,
                          color: palette.textPrimary,
                        ),
                      ),
                      Text(
                        subtitle,
                        style: TextStyle(
                          fontSize: 12,
                          color: palette.textSecondary,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                _SelectionIndicator(selected: selected),
              ],
            ),
          ),
        ),
        if (!isLast) Divider(height: 1, color: palette.border),
      ],
    );
  }
}

class _SelectionIndicator extends StatelessWidget {
  const _SelectionIndicator({required this.selected});

  final bool selected;

  @override
  Widget build(BuildContext context) {
    if (selected) {
      return Container(
        width: 22,
        height: 22,
        decoration: BoxDecoration(
          color: AppColors.primary,
          shape: BoxShape.circle,
        ),
        child: Icon(
          Icons.check_rounded,
          size: 14,
          color: AppColors.white,
        ),
      );
    }
    return Container(
      width: 22,
      height: 22,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        border: Border.all(color: AppColors.uiFFBBC4D0, width: 1.5),
      ),
    );
  }
}
