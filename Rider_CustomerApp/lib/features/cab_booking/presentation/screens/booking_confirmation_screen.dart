import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import '../../../wallet_credits/data/wallet_credits_repository.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:razorpay_flutter/razorpay_flutter.dart';

import '../../../../core/api/api_endpoints.dart';
import '../../../../core/config/app_config.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../../core/money/money.dart';
import '../../../../core/network/dio_client.dart';
import '../../../../core/payment/razorpay_launcher.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../auth/data/auth_repository.dart';
import '../../data/booking_repository.dart';
import '../../providers/booking_flow_provider.dart';
import '../../cab_booking_constants.dart';
import '../fare_format.dart';
import '../widgets/cash_payment_card.dart';
import '../widgets/upi_direct_payment_card.dart';
import '../../../../core/platform/external_actions.dart';
import '../widgets/ride_status_banners.dart';
import '../ride_help_actions.dart';
import '../../services/ride_rating_store.dart';

class BookingConfirmationScreen extends ConsumerStatefulWidget {
  const BookingConfirmationScreen({super.key});

  @override
  ConsumerState<BookingConfirmationScreen> createState() =>
      _BookingConfirmationScreenState();
}

class _BookingConfirmationScreenState
    extends ConsumerState<BookingConfirmationScreen> {
  Razorpay? _razorpay;

  _PaymentState _paymentState = _PaymentState.idle;
  String? _paymentError;
  String? _razorpayPaymentId;
  String? _pendingRazorpayOrderId;
  /// Rider_PaymentService's id for this ride's payment (from create); used to confirm it after checkout.
  String? _paymentId;
  bool _ratingShown = false;
  /// A rating was sent from this screen: the "Rate your driver" button gives way to a thank-you line.
  bool _ratingSubmitted = false;
  double? _walletBalance;
  /// Re-reads a cash or UPI ride until the driver confirms the payment (RIDE_CLOSED can be missed on the socket).
  Timer? _cashPoll;
  /// The driver's own UPI id and name, for the "Pay ₹X by UPI" link and QR of a cash or UPI ride.
  String? _driverUpiId;
  String? _driverName;

  @override
  void initState() {
    super.initState();
    if (!kIsWeb) {
      _razorpay = Razorpay();
      _razorpay!.on(Razorpay.EVENT_PAYMENT_SUCCESS, _onPaymentSuccess);
      _razorpay!.on(Razorpay.EVENT_PAYMENT_ERROR, _onPaymentError);
      _razorpay!.on(Razorpay.EVENT_EXTERNAL_WALLET, _onExternalWallet);
    }
    final method = ref.read(bookingFlowProvider).paymentMethod;
    // Wallet is deducted automatically by the backend at ride end, and cash and UPI are paid to the driver directly
    // (UPI to the driver's own UPI id): only card goes through the gateway.
    final direct = PaymentMethods.isDirectCollection(method);
    if (!direct && !PaymentMethods.isWallet(method)) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _initiatePayment());
    }
    if (PaymentMethods.isWallet(method)) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _loadWalletBalance());
    }
    if (direct && !ref.read(bookingFlowProvider).isRidePaid) {
      WidgetsBinding.instance.addPostFrameCallback((_) => unawaited(_loadDriverUpiId()));
      _cashPoll = Timer.periodic(CashPaymentConfig.confirmationPollInterval, (_) => unawaited(_refreshCashRide()));
    }
    // Offer the driver rating once the screen settles (cash, UPI and wallet rides; card rides offer it after the
    // payment succeeds), only for a ride that just ended in front of the customer and was not rated or skipped before.
    if (direct || PaymentMethods.isWallet(method)) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        Future.delayed(RideRatingConfig.promptDelay, () => _maybeAutoPromptRating(requireLiveFinish: true));
      });
    }
  }

  /// Offers the rating sheet by itself at most once per ride: never for a ride already rated or skipped (on this device
  /// or, for a given rating, on the server) and, with [requireLiveFinish], only for the ride whose trip ended while the
  /// customer watched it (not a ride restored after a restart or reopened later).
  Future<void> _maybeAutoPromptRating({bool requireLiveFinish = false}) async {
    if (_ratingShown || !mounted) return;
    final rideId = ref.read(bookingFlowProvider).rideId;
    if (rideId == null || rideId.isEmpty) return;
    if (requireLiveFinish && ref.read(liveFinishedRideIdProvider) != rideId) return;
    if (await ref.read(rideRatingStoreProvider).isHandled(rideId)) return;
    if (!mounted || ref.read(bookingFlowProvider).rideId != rideId) return;
    await _promptRating();
  }

  Future<void> _refreshCashRide() async {
    final flow = ref.read(bookingFlowProvider);
    if (flow.isRidePaid || RideStatuses.ended.contains(flow.rideStatus)) {
      _cashPoll?.cancel();
      return;
    }
    try {
      await ref.read(bookingFlowProvider.notifier).refreshRideStatus();
    } catch (_) {
      // Next tick retries; the socket may also deliver the update.
    }
    if (_driverUpiId == null) await _loadDriverUpiId();
  }

  /// The driver's own UPI id, which the ride service sends only to this ride's customer while the fare is due; null
  /// until known (or when the driver has none: the cash card shows instead).
  Future<void> _loadDriverUpiId() async {
    final rideId = ref.read(bookingFlowProvider).rideId;
    if (rideId == null || rideId.isEmpty || ref.read(bookingFlowProvider).isRidePaid) return;
    try {
      final ride = await ref.read(bookingRepositoryProvider).fetchRideStatus(rideId);
      final upiId = ride.driverUpiId;
      if (mounted && upiId != null && upiId.isNotEmpty) {
        setState(() {
          _driverUpiId = upiId;
          _driverName = ride.driverName;
        });
      }
    } catch (_) {
      // The next poll tries again; meanwhile the cash card is shown.
    }
  }

  Future<void> _payDriverByUpi(Uri link) async {
    await openExternalOrNotify(context, ref, link, failureMessage: UpiDirectPaymentStrings.noUpiApp);
  }

  Future<void> _loadWalletBalance() async {
    try {
      final summary = await ref.read(walletCreditsRepositoryProvider).getSummary();
      if (mounted) setState(() => _walletBalance = summary.balance.doubleValue);
    } catch (_) {}
  }

  Future<void> _promptRating() async {
    if (_ratingShown || !mounted) return;
    _ratingShown = true;
    final flow = ref.read(bookingFlowProvider);
    final store = ref.read(rideRatingStoreProvider);
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.transparent,
      builder: (_) => _RatingSheet(
        driverName: flow.driverAssignment?.driverName,
        driverId: flow.driverAssignment?.driverId,
        rideId: flow.rideId,
        onSubmit: (rating, comment) async {
          final userId =
              await ref.read(secureStorageProvider).getUserId() ?? '';
          if (userId.isEmpty || flow.rideId == null) return;
          try {
            final repository = ref.read(bookingRepositoryProvider);
            // A ride restored after the trip (payment due) carries no driver assignment: read the driver from the ride,
            // otherwise the rating would be dropped silently.
            var driverId = flow.driverAssignment?.driverId;
            if (driverId == null || driverId.isEmpty) {
              driverId = (await repository.fetchRideStatus(flow.rideId!)).driverId;
            }
            await repository.submitFeedback(
                  userId: userId,
                  rideId: flow.rideId!,
                  driverId: driverId,
                  rating: rating,
                  content: comment,
                );
            if (mounted) setState(() => _ratingSubmitted = true);
          } catch (_) {}
        },
      ),
    );
    // Submitted, skipped or swiped away: this ride's sheet never opens by itself again (9.9).
    final rideId = flow.rideId;
    if (rideId != null) await store.markHandled(rideId);
  }

  @override
  void dispose() {
    _cashPoll?.cancel();
    if (!kIsWeb) _razorpay?.clear();
    super.dispose();
  }

  // ── Razorpay handlers ───────────────────────────────────────────────────

  void _onPaymentSuccess(PaymentSuccessResponse response) {
    if (!mounted) return;
    _completePayment(
      razorpayPaymentId: response.paymentId ?? '',
      razorpayOrderId: response.orderId ?? _pendingRazorpayOrderId ?? '',
      razorpaySignature: response.signature ?? '',
    );
  }

  void _onPaymentError(PaymentFailureResponse response) {
    if (!mounted) return;
    setState(() {
      _paymentState = _PaymentState.failed;
      _paymentError =
          response.message ?? 'Payment failed. You can retry or pay in cash.';
    });
  }

  void _onExternalWallet(ExternalWalletResponse response) {
    if (!mounted) return;
    setState(() {
      _paymentState = _PaymentState.failed;
      _paymentError =
          'External wallet: ${response.walletName}. Complete payment in the wallet app.';
    });
  }

  // ── Payment logic ───────────────────────────────────────────────────────

  Future<void> _submitPaymentResult({
    required String razorpayPaymentId,
    required String razorpayOrderId,
    required String razorpaySignature,
  }) async {
    final paymentId = _paymentId;
    if (paymentId == null || paymentId.isEmpty) {
      throw StateError('Payment was not created. Please retry.');
    }

    // The payment is settled by the payment service, which asks Razorpay for the order's outcome (the signature and
    // ids from checkout are Razorpay's own proof and are not re-sent). Razorpay can take a moment to report the
    // capture, so ask a few times before giving up.
    final dio = ref.read(paymentServiceDioProvider);
    for (var attempt = 0; attempt < PaymentStatuses.confirmAttempts; attempt++) {
      final response = await dio.post(PaymentServiceEndpoints.paymentReconcile(paymentId));
      final body = Map<String, dynamic>.from(response.data as Map);
      final object = body['object'] is Map ? Map<String, dynamic>.from(body['object'] as Map) : const <String, dynamic>{};
      final status = object['status']?.toString() ?? '';
      if (PaymentStatuses.paid.contains(status)) return;
      if (PaymentStatuses.failed.contains(status)) {
        throw StateError('Payment was not completed ($status).');
      }
      await Future<void>.delayed(PaymentStatuses.confirmDelay);
    }
    throw StateError('We are still confirming your payment. Check your trip history shortly.');
  }

  Future<void> _completePayment({
    required String razorpayPaymentId,
    required String razorpayOrderId,
    required String razorpaySignature,
  }) async {
    if (!mounted) return;
    setState(() {
      _paymentState = _PaymentState.loading;
      _paymentError = null;
    });
    try {
      await _submitPaymentResult(
        razorpayPaymentId: razorpayPaymentId,
        razorpayOrderId: razorpayOrderId,
        razorpaySignature: razorpaySignature,
      );
      if (!mounted) return;
      setState(() {
        _paymentState = _PaymentState.success;
        _razorpayPaymentId = razorpayPaymentId;
      });
      Future.delayed(const Duration(milliseconds: 800), _maybeAutoPromptRating);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _paymentState = _PaymentState.failed;
        _paymentError = _paymentFailureMessage(e);
      });
    }
  }

  Future<void> _initiatePayment() async {
    if (!mounted) return;
    setState(() {
      _paymentState = _PaymentState.loading;
      _paymentError = null;
    });

    final flow = ref.read(bookingFlowProvider);
    final amount = flow.finalAmount ?? flow.selectedTotal ?? 0;
    final rideId = flow.rideId;
    final userId = await ref.read(secureStorageProvider).getUserId() ?? '';
    if (rideId == null || rideId.isEmpty) {
      if (mounted) {
        setState(() {
          _paymentState = _PaymentState.failed;
          _paymentError = 'Ride ID is missing. Please reopen the trip.';
        });
      }
      return;
    }

    Map<String, dynamic> profile = const {};
    try {
      if (userId.isNotEmpty) {
        profile = await ref.read(authRepositoryProvider).getUserProfile(userId);
      }
    } catch (_) {}

    final prefill = {
      'name': profile['name']?.toString() ??
          profile['fullName']?.toString() ??
          '',
      'contact': profile['mobile']?.toString() ??
          profile['phone']?.toString() ??
          '',
      'email': profile['email']?.toString() ?? '',
    };

    Map<String, dynamic> options;
    try {
      final paymentDio = ref.read(paymentServiceDioProvider);
      final response = await paymentDio.post(PaymentServiceEndpoints.payments(), data: {
        'rideId': rideId,
        'customerId': userId,
        // {code, value}; the value is rounded to the currency's decimal places.
        'amount': Money.of(amount).toJson(),
        'method': 'RAZORPAY',
        'gateway': 'RAZORPAY',
        // One payment per ride: reopening the screen or retrying returns the same payment instead of a second one.
        'idempotencyKey': 'ride-$rideId',
        'customerName': prefill['name'],
        'customerMobile': prefill['contact'],
        'customerEmail': prefill['email'],
      });
      final body = Map<String, dynamic>.from(response.data as Map);
      final object = Map<String, dynamic>.from(body['object'] as Map);
      final order = object['razorpayOrder'] is Map
          ? Map<String, dynamic>.from(object['razorpayOrder'] as Map)
          : const <String, dynamic>{};
      final orderId = order['orderId']?.toString() ?? '';
      if (orderId.isEmpty) {
        throw StateError('Razorpay order was not created');
      }
      _paymentId = object['paymentId']?.toString();
      options = <String, dynamic>{
        'key': (order['keyId']?.toString().isNotEmpty ?? false) ? order['keyId'] : AppConfig.razorpayKeyId,
        'amount': order['amountInPaise'],
        'currency': order['currency']?.toString() ?? 'INR',
        'name': 'BEST RIDE',
        'description': 'Ride payment',
        'order_id': orderId,
        'prefill': {
          'name': prefill['name'],
          'email': prefill['email'],
          'contact': prefill['contact'],
        },
        'theme': {'color': AppColors.primaryLightHex},
      };
      _pendingRazorpayOrderId = orderId;
    } catch (e) {
      if (mounted) {
        setState(() {
          _paymentState = _PaymentState.failed;
          _paymentError = _paymentFailureMessage(e);
        });
      }
      return;
    }

    final method = flow.paymentMethod;
    if (PaymentMethods.same(method, PaymentMethods.upi)) {
      options['method'] = {
        'upi': true,
        'card': false,
        'netbanking': false,
      };
    } else if (PaymentMethods.same(method, PaymentMethods.card)) {
      options['method'] = {
        'card': true,
        'upi': false,
        'netbanking': false,
      };
    }

    if (!mounted) return;

    try {
      if (kIsWeb) {
        openRazorpayWeb(
          options,
          (paymentId, orderId, signature) {
            _completePayment(
              razorpayPaymentId: paymentId,
              razorpayOrderId: orderId.isNotEmpty
                  ? orderId
                  : (_pendingRazorpayOrderId ?? ''),
              razorpaySignature: signature,
            );
          },
          (message) {
            if (!mounted) return;
            setState(() {
              _paymentState = _PaymentState.failed;
              _paymentError = message;
            });
          },
        );
      } else {
        _razorpay!.open(options);
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _paymentState = _PaymentState.failed;
          _paymentError = e.toString();
        });
      }
    }
  }

  String _paymentFailureMessage(Object error) {
    if (error is DioException) {
      final data = error.response?.data;
      if (data is Map) {
        final message = data['errorMsg'] ?? data['message'] ?? data['error'];
        if (message != null && message.toString().isNotEmpty) {
          return message.toString();
        }
      }
      return error.message ?? 'Payment verification failed. Please retry.';
    }
    return error.toString().replaceFirst('Bad state: ', '');
  }

  // ── Build ───────────────────────────────────────────────────────────────

  @override
  Widget build(BuildContext context) {
    final flow = ref.watch(bookingFlowProvider);
    final amount = flow.finalAmount ?? flow.selectedTotal ?? 0;
    final method = flow.paymentMethod;
    // Cash and UPI rides are paid to the driver directly.
    final isCash = PaymentMethods.isDirectCollection(method);
    final isWallet = PaymentMethods.isWallet(method);
    final upiId = _driverUpiId;
    final driverName = _driverName ?? flow.driverAssignment?.driverName;
    final palette = context.palette;

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Ride Summary',
            subtitle: 'Completed trip and payment details',
          ),
          // ── Success hero ──────────────────────────────────────────────
          Container(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: [AppColors.primaryDark, AppColors.primary],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
            ),
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(24, 24, 24, 32),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    // Checkmark
                    Container(
                      width: 72,
                      height: 72,
                      decoration: BoxDecoration(
                        color: AppColors.white.withValues(alpha: 0.15),
                        shape: BoxShape.circle,
                        border: Border.all(
                          color: AppColors.white.withValues(alpha: 0.30),
                          width: 2,
                        ),
                      ),
                      child: Icon(Icons.check_rounded,
                          color: AppColors.white, size: 38),
                    ),
                    const SizedBox(height: 16),
                    Text(
                      'Ride Completed!',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 24,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      '₹${amount.toStringAsFixed(0)}',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 40,
                        fontWeight: FontWeight.w900,
                        letterSpacing: -1,
                      ),
                    ),
                    if ((flow.longPickupFee ?? 0) > 0) ...[
                      const SizedBox(height: 4),
                      Text(
                        ServiceAreaStrings.longPickupFeeIncluded(
                            formatFare(flow.longPickupFee!)),
                        style: TextStyle(
                          color: AppColors.white.withValues(alpha: 0.85),
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                    if ((flow.waitingCharge ?? 0) > 0) ...[
                      const SizedBox(height: 4),
                      Text(
                        WaitingStrings.includedInFare(formatFare(flow.waitingCharge!)),
                        style: TextStyle(
                          color: AppColors.white.withValues(alpha: 0.85),
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                    const SizedBox(height: 6),
                    Text(
                      '${flow.pickup?.label ?? ''} → ${flow.drop?.label ?? ''}',
                      style: TextStyle(
                        color: AppColors.white.withValues(alpha: 0.80),
                        fontSize: 13,
                        height: 1.5,
                      ),
                      textAlign: TextAlign.center,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ],
                ),
              ),
            ),
          ),

          // ── Scrollable body ───────────────────────────────────────────
          Expanded(
            child: SingleChildScrollView(
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.fromLTRB(20, 20, 20, 40),
              child: Column(
                children: [
                  // Early-drop dispute under review / its outcome (F3).
                  const RideDisputeBanner(),
                  // Payment section
                  if (isCash && !flow.isRidePaid && upiId != null && flow.rideId != null) ...[
                    UpiDirectPaymentCard(
                      amount: amount,
                      upiId: upiId,
                      rideId: flow.rideId!,
                      driverName: driverName,
                      onPay: (link) => unawaited(_payDriverByUpi(link)),
                    ),
                  ] else if (isCash) ...[
                    CashPaymentCard(amount: amount, paid: flow.isRidePaid, upi: PaymentMethods.isUpi(method)),
                  ] else if (isWallet) ...[
                    _WalletPaymentCard(
                      amount: amount,
                      balance: _walletBalance,
                      palette: palette,
                    ),
                  ] else ...[
                    _DigitalPaymentCard(
                      method: method,
                      amount: amount,
                      rideId: flow.rideId,
                      paymentState: _paymentState,
                      paymentId: _razorpayPaymentId,
                      error: _paymentError,
                      onRetry: _initiatePayment,
                      palette: palette,
                    ),
                  ],

                  const SizedBox(height: 20),

                  // Rate driver: the customer opens the sheet on purpose (it only opens by itself once per ride).
                  if (_ratingSubmitted) ...[
                    Text(
                      RideRatingStrings.rated,
                      textAlign: TextAlign.center,
                      style: TextStyle(color: palette.textSecondary, fontWeight: FontWeight.w600),
                    ),
                    const SizedBox(height: 10),
                  ] else if (isCash || isWallet || _paymentState == _PaymentState.success) ...[
                    SizedBox(
                      width: double.infinity,
                      child: OutlinedButton.icon(
                        key: const ValueKey('rate-driver'),
                        onPressed: () {
                          _ratingShown = false;
                          _promptRating();
                        },
                        style: OutlinedButton.styleFrom(
                          minimumSize: const Size.fromHeight(48),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                        ),
                        icon: Icon(Icons.star_outline_rounded),
                        label: Text(
                          RideRatingStrings.rateDriver,
                          style: TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ),
                    ),
                    const SizedBox(height: 10),
                  ],

                  // Need help with this ride (9.10).
                  if (flow.rideId != null && flow.rideId!.isNotEmpty) ...[
                    NeedHelpWithRideButton(rideId: flow.rideId!),
                    const SizedBox(height: 10),
                  ],

                  if (_paymentState == _PaymentState.success) ...[
                    Row(
                      children: [
                        Expanded(
                          child: OutlinedButton.icon(
                            onPressed: () => context.go('/my-trips'),
                            style: OutlinedButton.styleFrom(
                              minimumSize: const Size.fromHeight(50),
                            ),
                            icon: const Icon(Icons.receipt_long_rounded),
                            label: const Text('View trips'),
                          ),
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: FilledButton.icon(
                            onPressed: () => context.go('/home'),
                            style: FilledButton.styleFrom(
                              minimumSize: const Size.fromHeight(50),
                            ),
                            icon: const Icon(Icons.home_rounded),
                            label: const Text('Back home'),
                          ),
                        ),
                      ],
                    ),
                  ] else
                    SizedBox(
                      width: double.infinity,
                      child: TextButton(
                        onPressed: () => context.go('/home'),
                        child: Text(
                          'Back to home',
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ── Wallet payment card ───────────────────────────────────────────────────

class _WalletPaymentCard extends StatelessWidget {
  const _WalletPaymentCard({
    required this.amount,
    required this.palette,
    this.balance,
  });

  final double amount;
  final double? balance;
  final AppPalette palette;

  @override
  Widget build(BuildContext context) {
    final sufficient = balance == null || balance! >= amount;
    final balanceColor = sufficient ? AppColors.success : AppColors.error;

    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(
          color: sufficient
              ? AppColors.primary.withValues(alpha: 0.30)
              : AppColors.error.withValues(alpha: 0.40),
        ),
      ),
      child: Column(
        children: [
          Container(
            width: 52,
            height: 52,
            decoration: BoxDecoration(
              color: AppColors.primary.withValues(alpha: 0.10),
              shape: BoxShape.circle,
            ),
            child: Icon(Icons.account_balance_wallet_rounded,
                color: AppColors.primary, size: 28),
          ),
          const SizedBox(height: 12),
          Text(
            '₹${amount.toStringAsFixed(0)} deducted from BEST RIDE Wallet',
            style: TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w900,
              color: AppColors.primary,
            ),
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 14),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
            decoration: BoxDecoration(
              color: balanceColor.withValues(alpha: 0.08),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: balanceColor.withValues(alpha: 0.25)),
            ),
            child: balance == null
                ? Row(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      SizedBox(
                        width: 14,
                        height: 14,
                        child: CircularProgressIndicator(
                            strokeWidth: 2, color: palette.textMuted),
                      ),
                      const SizedBox(width: 8),
                      Text('Fetching balance…',
                          style: TextStyle(
                              color: palette.textMuted,
                              fontWeight: FontWeight.w600)),
                    ],
                  )
                : Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text('Wallet balance',
                          style: TextStyle(
                              color: palette.textSecondary,
                              fontWeight: FontWeight.w600,
                              fontSize: 13)),
                      Text(
                        '₹${balance!.toStringAsFixed(0)}',
                        style: TextStyle(
                          color: balanceColor,
                          fontWeight: FontWeight.w900,
                          fontSize: 15,
                        ),
                      ),
                    ],
                  ),
          ),
          if (balance != null && !sufficient) ...[
            const SizedBox(height: 10),
            Text(
              'Insufficient balance — top up in Profile › Wallet before your next ride.',
              style: TextStyle(
                  color: AppColors.error,
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  height: 1.4),
              textAlign: TextAlign.center,
            ),
          ],
        ],
      ),
    );
  }
}

// ── Digital payment card ──────────────────────────────────────────────────

class _DigitalPaymentCard extends StatelessWidget {
  const _DigitalPaymentCard({
    required this.method,
    required this.amount,
    required this.rideId,
    required this.paymentState,
    required this.onRetry,
    required this.palette,
    this.paymentId,
    this.error,
  });

  final String method;
  final double amount;
  final String? rideId;
  final _PaymentState paymentState;
  final VoidCallback onRetry;
  final AppPalette palette;
  final String? paymentId;
  final String? error;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: palette.border),
      ),
      child: switch (paymentState) {
        _PaymentState.idle || _PaymentState.loading => Column(
            children: [
              const CircularProgressIndicator(),
              const SizedBox(height: 14),
              Text(
                'Opening $method payment…',
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  fontSize: 15,
                  color: palette.textPrimary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                '₹${amount.toStringAsFixed(0)} will be charged via $method',
                style: TextStyle(color: palette.textSecondary, fontSize: 13),
                textAlign: TextAlign.center,
              ),
            ],
          ),
        _PaymentState.success => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Container(
                    width: 54,
                    height: 54,
                    decoration: BoxDecoration(
                      color: AppColors.success.withValues(alpha: 0.10),
                      shape: BoxShape.circle,
                    ),
                    child: Icon(
                      Icons.check_circle_rounded,
                      color: AppColors.success,
                      size: 34,
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Payment successful',
                          style: TextStyle(
                            fontSize: 18,
                            fontWeight: FontWeight.w900,
                            color: AppColors.success,
                          ),
                        ),
                        const SizedBox(height: 3),
                        Text(
                          'Your ride payment has been verified.',
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontSize: 12,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 18),
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: AppColors.success.withValues(alpha: 0.06),
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(
                    color: AppColors.success.withValues(alpha: 0.18),
                  ),
                ),
                child: Column(
                  children: [
                    Text(
                      '₹${amount.toStringAsFixed(0)}',
                      style: TextStyle(
                        color: palette.textPrimary,
                        fontSize: 30,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      'Paid via $method',
                      style: TextStyle(
                        color: palette.textSecondary,
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 14),
              _PaymentDetailRow(
                label: 'Status',
                value: 'Paid',
                valueColor: AppColors.success,
              ),
              _PaymentDetailRow(label: 'Payment method', value: method),
              if (rideId != null && rideId!.isNotEmpty)
                _PaymentDetailRow(
                  label: 'Ride reference',
                  value: rideId!,
                ),
              if (paymentId != null && paymentId!.isNotEmpty)
                _PaymentDetailRow(
                  label: 'Transaction ID',
                  value: paymentId!,
                ),
              const SizedBox(height: 12),
              Text(
                'A receipt is available in My Trips. Keep the transaction '
                'reference for any payment-related support request.',
                style: TextStyle(
                  color: palette.textMuted,
                  fontSize: 12,
                  height: 1.45,
                ),
                textAlign: TextAlign.center,
              ),
            ],
          ),
        _PaymentState.failed => Column(
            children: [
              Icon(Icons.error_outline_rounded,
                  color: AppColors.error, size: 44),
              const SizedBox(height: 10),
              Text(
                'Payment not completed',
                style: TextStyle(
                  fontSize: 17,
                  fontWeight: FontWeight.w900,
                  color: AppColors.error,
                ),
              ),
              if (error != null) ...[
                const SizedBox(height: 6),
                Text(
                  error!,
                  style: TextStyle(
                      color: palette.textSecondary, fontSize: 13),
                  textAlign: TextAlign.center,
                ),
              ],
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  onPressed: onRetry,
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.primary,
                    minimumSize: const Size.fromHeight(44),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(12),
                    ),
                  ),
                  icon: Icon(Icons.refresh_rounded),
                  label: Text('Retry Payment',
                      style: TextStyle(fontWeight: FontWeight.w800)),
                ),
              ),
              const SizedBox(height: 8),
              Text(
                'Or pay in cash to the driver if retry fails.',
                style: TextStyle(fontSize: 12, color: palette.textMuted),
                textAlign: TextAlign.center,
              ),
            ],
          ),
      },
    );
  }
}

class _PaymentDetailRow extends StatelessWidget {
  const _PaymentDetailRow({
    required this.label,
    required this.value,
    this.valueColor,
  });

  final String label;
  final String value;
  final Color? valueColor;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Text(
              label,
              style: TextStyle(color: palette.textMuted, fontSize: 12),
            ),
          ),
          const SizedBox(width: 12),
          Flexible(
            child: Text(
              value,
              textAlign: TextAlign.end,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: valueColor ?? palette.textPrimary,
                fontSize: 12,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

enum _PaymentState { idle, loading, success, failed }

// ── Post-ride rating sheet ────────────────────────────────────────────────────

class _RatingSheet extends StatefulWidget {
  const _RatingSheet({
    this.driverName,
    this.driverId,
    this.rideId,
    required this.onSubmit,
  });

  final String? driverName;
  final String? driverId;
  final String? rideId;
  final Future<void> Function(int rating, String? comment) onSubmit;

  @override
  State<_RatingSheet> createState() => _RatingSheetState();
}

class _RatingSheetState extends State<_RatingSheet> {
  int _stars = 0;
  final _commentCtrl = TextEditingController();
  bool _submitting = false;

  static const _quickTags = RideRatingStrings.quickTags;

  @override
  void dispose() {
    _commentCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_stars == 0) return;
    setState(() => _submitting = true);
    await widget.onSubmit(_stars, _commentCtrl.text.trim().isEmpty ? null : _commentCtrl.text.trim());
    if (mounted) Navigator.of(context).pop();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.of(context).viewInsets.bottom),
      child: Container(
        decoration: BoxDecoration(
          color: palette.background,
          borderRadius: const BorderRadius.vertical(top: Radius.circular(26)),
        ),
        padding: const EdgeInsets.fromLTRB(24, 16, 24, 32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 36, height: 4,
              decoration: BoxDecoration(color: palette.border, borderRadius: BorderRadius.circular(2)),
            ),
            const SizedBox(height: 20),
            Text(
              RideRatingStrings.title,
              style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900, color: palette.textPrimary),
            ),
            if (widget.driverName != null) ...[
              const SizedBox(height: 4),
              Text(
                RideRatingStrings.subtitle(widget.driverName!),
                style: TextStyle(fontSize: 13, color: palette.textSecondary),
                textAlign: TextAlign.center,
              ),
            ],
            const SizedBox(height: 22),
            // Star row
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: List.generate(5, (i) {
                final filled = i < _stars;
                return GestureDetector(
                  onTap: () => setState(() => _stars = i + 1),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 6),
                    child: Icon(
                      filled ? Icons.star_rounded : Icons.star_outline_rounded,
                      size: 44,
                      color: filled ? AppColors.uiFFFFC107 : palette.border,
                    ),
                  ),
                );
              }),
            ),
            if (_stars > 0) ...[
              const SizedBox(height: 6),
              Text(
                RideRatingStrings.starLabels[_stars],
                style: TextStyle(
                  fontSize: 13,
                  fontWeight: FontWeight.w700,
                  color: _stars >= 4 ? AppColors.success : _stars <= 2 ? AppColors.error : palette.textSecondary,
                ),
              ),
            ],
            const SizedBox(height: 16),
            // Quick tags (shown for 4+ stars)
            if (_stars >= 4)
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: _quickTags.map((tag) {
                  final selected = _commentCtrl.text.contains(tag);
                  return GestureDetector(
                    onTap: () {
                      final current = _commentCtrl.text;
                      setState(() {
                        _commentCtrl.text = selected
                            ? current.replaceAll(tag, '').replaceAll('  ', ' ').trim()
                            : (current.isEmpty ? tag : '$current, $tag');
                      });
                    },
                    child: Container(
                      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
                      decoration: BoxDecoration(
                        color: selected ? AppColors.primary.withValues(alpha: 0.10) : palette.card,
                        borderRadius: BorderRadius.circular(20),
                        border: Border.all(
                          color: selected ? AppColors.primary.withValues(alpha: 0.40) : palette.border,
                        ),
                      ),
                      child: Text(
                        tag,
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                          color: selected ? AppColors.primary : palette.textSecondary,
                        ),
                      ),
                    ),
                  );
                }).toList(),
              ),
            const SizedBox(height: 14),
            TextField(
              controller: _commentCtrl,
              decoration: InputDecoration(
                hintText: RideRatingStrings.commentHint,
                hintStyle: TextStyle(color: palette.textMuted),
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
                contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
              ),
              maxLines: 2,
              style: TextStyle(color: palette.textPrimary, fontSize: 13),
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 18),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton(
                    onPressed: _submitting ? null : () => Navigator.of(context).pop(),
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size.fromHeight(48),
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                    ),
                    key: const ValueKey('rating-skip'),
                    child: const Text(RideRatingStrings.skip),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  flex: 2,
                  child: FilledButton(
                    onPressed: (_stars == 0 || _submitting) ? null : _submit,
                    style: FilledButton.styleFrom(
                      minimumSize: const Size.fromHeight(48),
                      backgroundColor: AppColors.primary,
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                    ),
                    child: _submitting
                        ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2, color: AppColors.white))
                        : const Text(RideRatingStrings.submit, style: TextStyle(fontWeight: FontWeight.w800)),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
