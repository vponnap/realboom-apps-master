import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../../payment/data/payment_repository.dart';
import '../../../payment/domain/payment_models.dart';
import '../../domain/ride_request.dart';
import '../../domain/ride_action_error.dart';
import '../../domain/upi_payment_constants.dart';
import '../../domain/upi_payment_link.dart';
import '../../../profile/data/upi_payee_provider.dart';

import '../trip_summary_constants.dart';
import '../widgets/rate_rider_card.dart';
import '../widgets/upi_pay_qr.dart';

class TripSummaryScreen extends ConsumerStatefulWidget {
  const TripSummaryScreen({super.key, this.ride});

  final RideRequest? ride;

  @override
  ConsumerState<TripSummaryScreen> createState() => _TripSummaryScreenState();
}

class _TripSummaryScreenState extends ConsumerState<TripSummaryScreen> {
  static const Duration _pollInterval = Duration(seconds: 5);
  static const int _maxPolls = 60;

  _PaymentCheckState _checkState = _PaymentCheckState.idle;
  DriverPaymentTransaction? _resolvedTx;
  Timer? _pollTimer;
  int _pollAttempts = 0;
  bool _pollInFlight = false;
  bool _cashConfirming = false;
  bool _cashConfirmed = false;
  bool _cashConfirmFailed = false;

  /// The server's reason when confirm-cash was refused (e.g. 409 while a fare dispute is OPEN); null for a network
  /// failure, which shows the generic retry text.
  String? _cashFailureMessage;

  /// The fare as the ride service has it, read when the screen was opened without one (a scheduled ride used to
  /// arrive with no fare, shown as zero).
  Money? _serverFare;

  /// The ride's payment method. Carried on [TripSummaryScreen.ride]; when a
  /// navigation path dropped it, it is re-read from GET /rides/{id}.
  String? _paymentMethod;
  bool _resolvingMethod = false;
  bool _methodLookupFailed = false;

  /// Cash and UPI rides are paid to the driver directly (QR code or cash) and confirmed here.
  bool get _isCashRide => PaymentMethods.isDirectCollection(_paymentMethod);

  bool get _isUpiRide => PaymentMethods.isUpi(_paymentMethod);

  @override
  void initState() {
    super.initState();
    _paymentMethod = widget.ride?.paymentMethod;
    final knownFare = widget.ride?.fareAmount ?? widget.ride?.amount;
    if (widget.ride != null && !(knownFare?.isPositive ?? false)) unawaited(_loadServerFare());
    if (_paymentMethod != null) {
      if (!_isCashRide) _startPaymentCheck();
    } else if (widget.ride != null) {
      _resolvingMethod = true;
      _resolvePaymentMethod();
    }
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    super.dispose();
  }

  Future<void> _resolvePaymentMethod() async {
    final rideId = widget.ride!.rideId;
    if (!_resolvingMethod || _methodLookupFailed) {
      setState(() {
        _resolvingMethod = true;
        _methodLookupFailed = false;
      });
    }
    try {
      final info = await ref.read(driverPaymentRepositoryProvider).fetchRidePayment(rideId);
      if (!mounted) return;
      setState(() {
        _resolvingMethod = false;
        _paymentMethod = info?.paymentMethod;
        // A cash ride whose cash was already confirmed (e.g. reopened) shows as done.
        if (info != null && info.isDirectCollection && info.isSettled) _cashConfirmed = true;
      });
      // Nothing says this is a cash ride: use the digital payment check.
      if (!_isCashRide) _startPaymentCheck();
    } catch (_) {
      if (mounted) {
        setState(() {
          _resolvingMethod = false;
          _methodLookupFailed = true;
        });
      }
    }
  }

  /// Success is shown only after the confirm-cash call succeeds; a failure
  /// leaves the button in place as a retry (the endpoint is idempotent).
  Future<bool> _confirmCash({String collectedVia = CashCollectedVia.cash}) async {
    final rideId = widget.ride?.rideId;
    if (rideId == null || _cashConfirming) return false;
    setState(() {
      _cashConfirming = true;
      _cashConfirmFailed = false;
      _cashFailureMessage = null;
    });
    try {
      await ref.read(dashboardRepositoryProvider).confirmCashPayment(rideId, collectedVia: collectedVia);
      HapticFeedback.heavyImpact();
      if (mounted) setState(() => _cashConfirmed = true);
      return true;
    } catch (error) {
      HapticFeedback.vibrate();
      final parsed = RideActionError.from(error);
      final message = parsed.isNetwork ? null : parsed.serverMessage;
      if (mounted) {
        setState(() {
          _cashConfirmFailed = true;
          _cashFailureMessage = message;
        });
      }
      return false;
    } finally {
      if (mounted) setState(() => _cashConfirming = false);
    }
  }

  /// The QR card's two actions: the driver first answers "Did you receive ₹X?" (by UPI or in cash), and only a yes
  /// calls confirm-cash with how the fare came. A refusal (e.g. 409 while a fare dispute is open) shows the server's
  /// reason on the card, like the plain cash button.
  Future<void> _askAndConfirm(String collectedVia) async {
    if (_cashConfirming) return;
    final amount = _displayTotal.format(decimalDigits: 0);
    final upi = collectedVia == CashCollectedVia.upi;
    final received = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        key: const ValueKey(TripSummaryKeys.cashQuestion),
        title: Text(upi ? TripSummaryStrings.upiQuestionTitle : TripSummaryStrings.cashQuestionTitle),
        content: Text(upi ? TripSummaryStrings.upiQuestionBody(amount) : TripSummaryStrings.cashQuestionBody(amount)),
        actions: [
          TextButton(
            key: const ValueKey(TripSummaryKeys.cashNo),
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text(TripSummaryStrings.cashNo),
          ),
          FilledButton(
            key: const ValueKey(TripSummaryKeys.cashYes),
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: const Text(TripSummaryStrings.cashYes),
          ),
        ],
      ),
    );
    if (received == true && mounted) await _confirmCash(collectedVia: collectedVia);
  }

  /// Opens the payout details to add a UPI ID, then re-reads it so the QR code shows on return.
  Future<void> _addUpiId() async {
    await context.push(TripSummaryRoutes.bankDetails);
    if (mounted) ref.invalidate(upiPayeeProvider);
  }

  Future<void> _loadServerFare() async {
    try {
      final snapshot = await ref.read(dashboardRepositoryProvider).fetchRide(widget.ride!.rideId);
      final fare = snapshot?.finalFare ?? snapshot?.estimatedFare;
      if (mounted && fare != null && fare.isPositive) setState(() => _serverFare = fare);
    } catch (_) {
      // Keeps what the screen was opened with.
    }
  }

  /// True while leaving would abandon a cash ride whose cash is not confirmed.
  bool get _cashStillPending => _isCashRide && !_cashConfirmed && widget.ride != null;

  /// Back to Home (button, app bar or system back). A cash ride is never silently abandoned: the driver says whether
  /// the cash came. Yes confirms it (and stays here if that fails, showing why); No leaves the ride PAYMENT_PENDING,
  /// shown on the home screen as "Cash pending" with a card to come back and confirm.
  Future<void> _leave() async {
    if (!_cashStillPending) {
      context.go('/dashboard');
      return;
    }
    final amount = _displayTotal.format(decimalDigits: 0);
    // A UPI ride asks whether the UPI payment came, and a yes records it as received by UPI.
    final upi = _isUpiRide;
    final received = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        key: const ValueKey(TripSummaryKeys.cashQuestion),
        title: Text(upi ? TripSummaryStrings.upiQuestionTitle : TripSummaryStrings.cashQuestionTitle),
        content: Text(upi ? TripSummaryStrings.upiQuestionBody(amount) : TripSummaryStrings.cashQuestionBody(amount)),
        actions: [
          TextButton(
            key: const ValueKey(TripSummaryKeys.cashNo),
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text(TripSummaryStrings.cashNo),
          ),
          FilledButton(
            key: const ValueKey(TripSummaryKeys.cashYes),
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: const Text(TripSummaryStrings.cashYes),
          ),
        ],
      ),
    );
    if (received == null || !mounted) return;
    if (received) {
      final via = upi ? CashCollectedVia.upi : CashCollectedVia.cash;
      if (await _confirmCash(collectedVia: via) && mounted) context.go('/dashboard');
      return;
    }
    ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(upi ? TripSummaryStrings.upiPendingLeft : TripSummaryStrings.cashPendingLeft)));
    context.go('/dashboard');
  }

  Money get _displayFare => _serverFare ?? widget.ride?.fareAmount ?? widget.ride?.amount ?? const Money.zero();

  Money get _displayTotal {
    final amount = widget.ride?.amount;
    return _serverFare ?? (amount != null && amount.isPositive ? amount : _displayFare);
  }

  void _startPaymentCheck() {
    final rideId = widget.ride?.rideId;
    if (rideId == null) return;

    setState(() => _checkState = _PaymentCheckState.waiting);
    _pollTimer = Timer.periodic(
      _pollInterval,
      (_) => _pollPaymentStatus(rideId),
    );
  }

  Future<void> _pollPaymentStatus(String rideId) async {
    if (_pollInFlight || _checkState != _PaymentCheckState.waiting) return;
    if (_pollAttempts >= _maxPolls) {
      _pollTimer?.cancel();
      if (mounted) setState(() => _checkState = _PaymentCheckState.timeout);
      return;
    }

    _pollInFlight = true;
    if (mounted) setState(() => _pollAttempts++);

    try {
      final tx = await ref
          .read(driverPaymentRepositoryProvider)
          .checkPaymentByRideId(rideId);
      if (tx != null && (tx.isSuccess || tx.isFailed)) {
        _pollTimer?.cancel();
        tx.isSuccess ? HapticFeedback.heavyImpact() : HapticFeedback.vibrate();
        if (mounted) {
          setState(() {
            _resolvedTx = tx;
            _checkState = tx.isSuccess
                ? _PaymentCheckState.received
                : _PaymentCheckState.failed;
          });
        }
      }
    } catch (_) {
      // Keep polling until the 300 second cap.
    } finally {
      _pollInFlight = false;
      if (_pollAttempts >= _maxPolls &&
          mounted &&
          _checkState == _PaymentCheckState.waiting) {
        _pollTimer?.cancel();
        setState(() => _checkState = _PaymentCheckState.timeout);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final ride = widget.ride;
    final fare = _displayFare;
    final tip = ride?.tipAmount;
    final waitingCharge = ride?.waitingCharge;
    final total = _displayTotal;
    final distance = ride?.distanceKm ?? 0;
    final palette = context.palette;
    // The driver's own UPI id, looked up only while a cash fare is still to collect.
    final payee = _cashStillPending ? ref.watch(upiPayeeProvider).valueOrNull : null;

    return PopScope(
      canPop: !_cashStillPending,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) unawaited(_leave());
      },
      child: Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Trip Summary'),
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
      ),
      body: AppScrollView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
        separator: const SizedBox(height: 14),
        children: [
          _CompletionHero(total: total, distance: distance),
          if (_resolvingMethod)
            const _PaymentLookupCard()
          else if (_methodLookupFailed)
            _PaymentLookupCard(onRetry: _resolvePaymentMethod)
          else if (_isCashRide && payee != null && !_cashConfirmed)
            _UpiQrCollectCard(
              total: total,
              payee: payee,
              rideId: ride!.rideId,
              confirming: _cashConfirming,
              failed: _cashConfirmFailed,
              failureMessage: _cashFailureMessage,
              onConfirm: (collectedVia) => unawaited(_askAndConfirm(collectedVia)),
            )
          else if (_isCashRide)
            _CashConfirmCard(
              total: total,
              confirming: _cashConfirming,
              confirmed: _cashConfirmed,
              failed: _cashConfirmFailed,
              failureMessage: _cashFailureMessage,
              onConfirm: () => unawaited(_confirmCash()),
              onAddUpi: ride != null ? () => unawaited(_addUpiId()) : null,
            ),
          AppCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Fare Breakdown',
                  style: Theme.of(context).textTheme.titleSmall,
                ),
                const SizedBox(height: 12),
                _SummaryRow(label: 'Fare', value: fare.format()),
                if (waitingCharge != null && waitingCharge.isPositive) ...[
                  const Divider(),
                  _SummaryRow(
                    key: const ValueKey('summary-waiting-charge'),
                    label: TripSummaryStrings.waitingCharge,
                    value: waitingCharge.format(),
                  ),
                ],
                if (tip != null && tip.isPositive) ...[
                  const Divider(),
                  _SummaryRow(label: 'Tip', value: tip.format()),
                ],
                const Divider(),
                _SummaryRow(label: 'Total', value: total.format()),
                const Divider(),
                _SummaryRow(
                  label: 'Distance',
                  value: '${distance.toStringAsFixed(1)} km',
                ),
                if (ride?.vehicleType != null) ...[
                  const Divider(),
                  _SummaryRow(label: 'Vehicle', value: ride!.vehicleType!),
                ],
              ],
            ),
          ),
          if (!_isCashRide && !_resolvingMethod && !_methodLookupFailed)
            _PaymentStatusCard(
              state: _checkState,
              tx: _resolvedTx,
              total: total,
              attempts: _pollAttempts,
              maxAttempts: _maxPolls,
              pollInterval: _pollInterval,
            ),
          if (ride != null && ride.rideId.isNotEmpty) RateRiderCard(rideId: ride.rideId),
          CommonPrimaryButton(
            key: const ValueKey(TripSummaryKeys.backHome),
            label: TripSummaryStrings.backHome,
            onPressed: () => unawaited(_leave()),
          ),
        ],
      ),
    ),
    );
  }
}

class _CompletionHero extends StatelessWidget {
  const _CompletionHero({required this.total, required this.distance});

  final Money total;
  final double distance;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [
            palette.primaryDark,
            palette.primary,
          ],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(12),
        boxShadow: [
          BoxShadow(
            color: palette.primary.withValues(alpha: 0.22),
            blurRadius: 18,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: Column(
        children: [
          Container(
            width: 78,
            height: 78,
            padding: const EdgeInsets.all(7),
            decoration: BoxDecoration(
              color: Colors.white.withValues(alpha: 0.16),
              borderRadius: BorderRadius.circular(22),
              border: Border.all(color: Colors.white.withValues(alpha: 0.20)),
            ),
            child: Container(
              decoration: BoxDecoration(
                color: palette.success,
                borderRadius: BorderRadius.circular(17),
              ),
              child: const Icon(
                Icons.done_rounded,
                color: Colors.white,
                size: 38,
              ),
            ),
          ),
          const SizedBox(height: 14),
          const Text(
            'Trip Completed',
            style: TextStyle(
              color: Colors.white,
              fontSize: 24,
              fontWeight: FontWeight.w900,
            ),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 6),
          Text(
            'Confirm customer payment before leaving the drop location.',
            style: TextStyle(
              color: Colors.white.withValues(alpha: 0.74),
              fontSize: 12,
              height: 1.4,
              fontWeight: FontWeight.w600,
            ),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              _HeroStat(
                label: 'Total',
                value: total.format(decimalDigits: 0),
              ),
              const SizedBox(width: 10),
              _HeroStat(
                label: 'Distance',
                value: '${distance.toStringAsFixed(1)} km',
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _HeroStat extends StatelessWidget {
  const _HeroStat({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        decoration: BoxDecoration(
          color: Colors.white.withValues(alpha: 0.12),
          borderRadius: BorderRadius.circular(8),
          border: Border.all(color: Colors.white.withValues(alpha: 0.14)),
        ),
        child: Column(
          children: [
            Text(
              label,
              style: TextStyle(
                color: Colors.white.withValues(alpha: 0.66),
                fontSize: 11,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 2),
            Text(
              value,
              style: const TextStyle(
                color: Colors.white,
                fontSize: 14,
                fontWeight: FontWeight.w900,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _PaymentStatusCard extends StatelessWidget {
  const _PaymentStatusCard({
    required this.state,
    required this.total,
    required this.attempts,
    required this.maxAttempts,
    required this.pollInterval,
    this.tx,
  });

  final _PaymentCheckState state;
  final Money total;
  final int attempts;
  final int maxAttempts;
  final Duration pollInterval;
  final DriverPaymentTransaction? tx;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final remainingSeconds =
        ((maxAttempts - attempts).clamp(0, maxAttempts)) * pollInterval.inSeconds;
    final remainingMinutes = remainingSeconds ~/ 60;
    final remainingRemainder = remainingSeconds % 60;
    final remainingLabel =
        '$remainingMinutes:${remainingRemainder.toString().padLeft(2, '0')}';

    return switch (state) {
      _PaymentCheckState.idle => const SizedBox.shrink(),
      _PaymentCheckState.waiting => AppCard(
          color: palette.primarySoft.withValues(alpha: 0.68),
          child: Row(
            children: [
              SizedBox(
                width: 42,
                height: 42,
                child: CircularProgressIndicator(
                  value: (attempts / maxAttempts).clamp(0.02, 1),
                  strokeWidth: 3,
                  color: palette.primary,
                  backgroundColor: palette.border,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Waiting for customer payment',
                      style: Theme.of(context).textTheme.titleSmall,
                    ),
                    Text(
                      'Checking every 5 seconds. $remainingLabel remaining.',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                            color: palette.textSecondary,
                          ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      _PaymentCheckState.received => AppCard(
          color: palette.success.withValues(alpha: 0.08),
          child: Column(
            children: [
              Icon(Icons.check_circle_rounded, color: palette.success, size: 44),
              const SizedBox(height: 10),
              Text(
                'Payment Received',
                style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      color: palette.success,
                    ),
              ),
              const SizedBox(height: 4),
              Text(
                '${(tx?.transactionAmount ?? total).format()} via ${_modeLabel(tx?.paymentMode)}',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: palette.textSecondary,
                    ),
              ),
              if (tx?.rrn.isNotEmpty == true) ...[
                const SizedBox(height: 4),
                Text(
                  'Ref: ${tx!.rrn}',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: palette.textSecondary,
                      ),
                ),
              ],
            ],
          ),
        ),
      _PaymentCheckState.failed => AppCard(
          color: palette.warning.withValues(alpha: 0.10),
          child: Column(
            children: [
              Icon(Icons.warning_amber_rounded, color: palette.warning, size: 40),
              const SizedBox(height: 10),
              Text(
                'Digital payment not confirmed',
                style: Theme.of(context).textTheme.titleSmall,
              ),
              const SizedBox(height: 4),
              Text(
                'Please collect cash of ${total.format(decimalDigits: 0)} from the customer.',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: palette.textSecondary,
                    ),
                textAlign: TextAlign.center,
              ),
            ],
          ),
        ),
      _PaymentCheckState.timeout => AppCard(
          color: palette.warning.withValues(alpha: 0.10),
          child: Column(
            children: [
              Icon(Icons.payments_outlined, color: palette.warning, size: 40),
              const SizedBox(height: 10),
              Text(
                'Collect cash from customer',
                style: Theme.of(context).textTheme.titleSmall,
              ),
              const SizedBox(height: 4),
              Text(
                'Digital payment was not confirmed within 5 minutes. Collect ${total.format(decimalDigits: 0)} in cash before closing the trip.',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: palette.textSecondary,
                    ),
                textAlign: TextAlign.center,
              ),
            ],
          ),
        ),
    };
  }

  String _modeLabel(String? mode) {
    if (mode == null || mode.isEmpty) return 'Razorpay';
    return switch (mode.toLowerCase()) {
      'upi' => 'UPI',
      'card' => 'Card',
      'netbanking' => 'Net Banking',
      _ => mode,
    };
  }
}

class _SummaryRow extends StatelessWidget {
  const _SummaryRow({super.key, required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Text(label, style: TextStyle(color: context.palette.textSecondary)),
        const Spacer(),
        Text(value, style: const TextStyle(fontWeight: FontWeight.w800)),
      ],
    );
  }
}

class _CashConfirmCard extends StatelessWidget {
  const _CashConfirmCard({
    required this.total,
    required this.confirming,
    required this.confirmed,
    required this.failed,
    required this.onConfirm,
    this.failureMessage,
    this.onAddUpi,
  });

  final Money total;
  final bool confirming;
  final bool confirmed;
  final bool failed;
  final VoidCallback onConfirm;

  /// Opens the payout details to add a UPI ID (no UPI ID saved: cash only); null hides the link.
  final VoidCallback? onAddUpi;

  /// The server's reason for the last refusal (e.g. an open fare dispute); null shows the generic retry text.
  final String? failureMessage;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final amount = total.format(decimalDigits: 0);
    if (confirmed) {
      return AppCard(
        key: const ValueKey('cash-confirmed'),
        color: palette.success.withValues(alpha: 0.08),
        child: Row(
          children: [
            Icon(Icons.check_circle_rounded, color: palette.success, size: 36),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(TripSummaryStrings.cashConfirmedTitle,
                      style: Theme.of(context).textTheme.titleSmall?.copyWith(color: palette.success)),
                  Text(TripSummaryStrings.cashConfirmedBody(amount),
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(color: palette.textSecondary)),
                ],
              ),
            ),
          ],
        ),
      );
    }
    return AppCard(
      key: const ValueKey('cash-collect'),
      color: palette.warning.withValues(alpha: 0.08),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(Icons.payments_outlined, color: palette.warning, size: 24),
              const SizedBox(width: 8),
              Expanded(
                child: Text(TripSummaryStrings.collectCashTitle(amount),
                    style: Theme.of(context).textTheme.titleSmall),
              ),
            ],
          ),
          const SizedBox(height: 6),
          Text(
            TripSummaryStrings.collectCashBody,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: palette.textSecondary),
          ),
          if (failed) ...[
            const SizedBox(height: 8),
            Text(
              failureMessage ?? TripSummaryStrings.confirmCashFailed,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(color: palette.error),
            ),
          ],
          const SizedBox(height: 12),
          CommonPrimaryButton(
            label: confirming
                ? TripSummaryStrings.confirmingCash
                : failed
                    ? TripSummaryStrings.retryConfirmCash
                    : TripSummaryStrings.confirmCash,
            onPressed: confirming ? null : onConfirm,
            isLoading: confirming,
            icon: failed ? Icons.refresh_rounded : Icons.check_rounded,
          ),
          if (onAddUpi != null)
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton.icon(
                key: const ValueKey(TripSummaryKeys.addUpiLink),
                onPressed: onAddUpi,
                icon: const Icon(Icons.qr_code_2_rounded, size: 18),
                label: const Text(TripSummaryStrings.addUpiLink),
              ),
            ),
        ],
      ),
    );
  }
}

/// A cash ride's fare as a UPI QR code paying the driver's own UPI id, with "Payment received (UPI)" and
/// "Received in cash"; each asks "Did you receive ₹X?" before calling confirm-cash with how the fare came.
class _UpiQrCollectCard extends StatelessWidget {
  const _UpiQrCollectCard({
    required this.total,
    required this.payee,
    required this.rideId,
    required this.confirming,
    required this.failed,
    required this.onConfirm,
    this.failureMessage,
  });

  final Money total;
  final UpiPayee payee;
  final String rideId;
  final bool confirming;
  final bool failed;
  final ValueChanged<String> onConfirm;
  final String? failureMessage;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final amount = total.format(decimalDigits: 0);
    final uri = buildUpiPayUri(upiId: payee.upiId, payeeName: payee.name, amount: total.value, rideId: rideId);
    return AppCard(
      key: const ValueKey('cash-collect'),
      color: palette.warning.withValues(alpha: 0.08),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Icon(Icons.qr_code_2_rounded, color: palette.warning, size: 24),
              const SizedBox(width: 8),
              Expanded(
                child: Text(TripSummaryStrings.upiQrTitle(amount), style: Theme.of(context).textTheme.titleSmall),
              ),
            ],
          ),
          const SizedBox(height: 6),
          Text(
            TripSummaryStrings.upiQrBody,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: palette.textSecondary),
          ),
          const SizedBox(height: 12),
          Center(
            child: UpiPayQr(
              key: const ValueKey(TripSummaryKeys.upiQr),
              payload: uri,
              semanticsLabel: TripSummaryStrings.upiPaysTo(payee.upiId),
            ),
          ),
          const SizedBox(height: 8),
          Text(
            '$amount · ${TripSummaryStrings.upiPaysTo(payee.upiId)}',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontWeight: FontWeight.w800),
          ),
          if (failed) ...[
            const SizedBox(height: 8),
            Text(
              failureMessage ?? TripSummaryStrings.confirmCashFailed,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(color: palette.error),
            ),
          ],
          const SizedBox(height: 12),
          CommonPrimaryButton(
            key: const ValueKey(TripSummaryKeys.upiReceived),
            label: confirming ? TripSummaryStrings.confirmingCash : TripSummaryStrings.upiReceived,
            onPressed: confirming ? null : () => onConfirm(CashCollectedVia.upi),
            isLoading: confirming,
            icon: Icons.check_rounded,
          ),
          const SizedBox(height: 8),
          OutlinedButton.icon(
            key: const ValueKey(TripSummaryKeys.cashReceived),
            onPressed: confirming ? null : () => onConfirm(CashCollectedVia.cash),
            icon: const Icon(Icons.payments_outlined),
            label: const Text(TripSummaryStrings.cashReceived),
          ),
        ],
      ),
    );
  }
}

/// Shown while the ride's payment method is being re-read, or with a retry when that failed.
class _PaymentLookupCard extends StatelessWidget {
  const _PaymentLookupCard({this.onRetry});

  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final failed = onRetry != null;
    return AppCard(
      child: Row(
        children: [
          if (failed)
            Icon(Icons.error_outline_rounded, color: palette.warning)
          else
            const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2)),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              failed ? TripSummaryStrings.paymentLookupFailed : TripSummaryStrings.loadingPayment,
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ),
          if (failed) TextButton(onPressed: onRetry, child: const Text(TripSummaryStrings.retry)),
        ],
      ),
    );
  }
}

enum _PaymentCheckState { idle, waiting, received, failed, timeout }
