import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:razorpay_flutter/razorpay_flutter.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/payment/razorpay_launcher.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../shared/widgets/address_card.dart';
import '../../../shared/widgets/app_button.dart';
import '../../orders/presentation/order_success_screen.dart';
import '../../profile/presentation/addresses_screen.dart';

class CheckoutScreen extends ConsumerStatefulWidget {
  const CheckoutScreen({super.key});
  @override
  ConsumerState<CheckoutScreen> createState() => _CheckoutScreenState();
}

class _CheckoutScreenState extends ConsumerState<CheckoutScreen> {
  Razorpay? razorpay;
  List<Map<String, dynamic>> addresses = [];
  String? selected;
  bool loading = true;
  String? orderId;
  Map<String, dynamic>? checkoutSnapshot;
  @override
  void initState() {
    super.initState();
    if (!kIsWeb) {
      razorpay =
          Razorpay()
            ..on(Razorpay.EVENT_PAYMENT_SUCCESS, _success)
            ..on(Razorpay.EVENT_PAYMENT_ERROR, _failure);
    }
    load();
  }

  @override
  void dispose() {
    razorpay?.clear();
    super.dispose();
  }

  Future<void> load() async {
    if (mounted) setState(() => loading = true);
    try {
      addresses = await ref.read(appRepositoryProvider).addresses();
      if (addresses.isNotEmpty) {
        selected =
            (addresses.firstWhere(
                  (a) => a['isDefault'] == true,
                  orElse: () => addresses.first,
                )['addressId'])
                as String;
        checkoutSnapshot = await ref
            .read(appRepositoryProvider)
            .checkout(selected!);
      }
    } catch (error) {
      _showMessage('$error');
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> pay() async {
    if (selected == null) {
      await _openAddresses();
      return;
    }
    setState(() => loading = true);
    try {
      checkoutSnapshot = await ref
          .read(appRepositoryProvider)
          .checkout(selected!);
      final order =
          orderId != null
              ? await ref.read(appRepositoryProvider).order(orderId!)
              : await ref
                  .read(appRepositoryProvider)
                  .createOrder(
                    checkoutSnapshot!['checkoutSessionId'] as String,
                    selected!,
                    '',
                  );
      orderId = order['orderId'] as String;
      final payment = await ref
          .read(appRepositoryProvider)
          .createPayment(orderId!);
      final options = <String, dynamic>{
        'key': payment['keyId'],
        'order_id': payment['razorpayOrderId'],
        'amount': payment['amount'],
        'currency': payment['currency'],
        'name': 'Foodora',
        'description': order['orderNumber'],
        'theme': {'color': '#247451'},
      };
      if (kIsWeb) {
        openRazorpayWeb(
          options,
          (paymentId, razorpayOrderId, signature) => unawaited(
            _verifyAndFinish(paymentId, razorpayOrderId, signature),
          ),
          (_, message) => _showPaymentFailure(message),
        );
      } else {
        razorpay!.open(options);
      }
    } catch (e) {
      _showPaymentFailure('$e');
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> _success(PaymentSuccessResponse r) async {
    await _verifyAndFinish(r.paymentId, r.orderId, r.signature);
  }

  void _failure(PaymentFailureResponse r) {
    _showPaymentFailure(r.message ?? 'Your payment could not be completed.');
  }

  Future<void> _verifyAndFinish(
    String? paymentId,
    String? razorpayOrderId,
    String? signature,
  ) async {
    if (paymentId == null ||
        paymentId.isEmpty ||
        razorpayOrderId == null ||
        razorpayOrderId.isEmpty ||
        signature == null ||
        signature.isEmpty) {
      _showMessage('Razorpay returned an incomplete payment response.');
      return;
    }
    if (mounted) setState(() => loading = true);
    try {
      await ref.read(appRepositoryProvider).verifyPayment({
        'razorpayPaymentId': paymentId,
        'razorpayOrderId': razorpayOrderId,
        'razorpaySignature': signature,
      });
      ref.invalidate(ordersProvider);
      await ref.read(cartProvider.notifier).load();
      if (mounted) {
        await Navigator.pushReplacement(
          context,
          MaterialPageRoute(
            builder: (_) => OrderSuccessScreen(orderId: orderId!),
          ),
        );
      }
    } catch (error) {
      _showPaymentFailure('$error');
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  void _showMessage(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _openAddresses() async {
    await Navigator.push(
      context,
      MaterialPageRoute(
        builder: (_) => const AddressesScreen(openAddOnStart: true),
      ),
    );
    if (mounted) await load();
  }

  void _showPaymentFailure(String message) {
    if (!mounted) return;
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder:
          (sheetContext) => SafeArea(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(24, 8, 24, 28),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    width: 76,
                    height: 76,
                    decoration: const BoxDecoration(
                      color: AppColors.errorSurface,
                      shape: BoxShape.circle,
                    ),
                    child: const Icon(
                      Icons.close_rounded,
                      size: 44,
                      color: AppColors.error,
                    ),
                  ),
                  const SizedBox(height: 20),
                  Text(
                    'Payment unsuccessful',
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 10),
                  Text(
                    message,
                    textAlign: TextAlign.center,
                    style: const TextStyle(color: AppColors.textSecondary),
                  ),
                  const SizedBox(height: 24),
                  AppButton(
                    label: 'Try payment again',
                    icon: Icons.refresh_rounded,
                    onPressed: () {
                      Navigator.pop(sheetContext);
                      pay();
                    },
                  ),
                  TextButton(
                    onPressed: () => Navigator.pop(sheetContext),
                    child: const Text('Review order'),
                  ),
                ],
              ),
            ),
          ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final cart = ref.watch(cartProvider).valueOrNull;
    return Scaffold(
      appBar: AppBar(title: const Text('Checkout')),
      body:
          loading
              ? const Center(child: CircularProgressIndicator())
              : ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  Text(
                    'Delivery address',
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  const SizedBox(height: 12),
                  if (addresses.isEmpty)
                    Container(
                      padding: const EdgeInsets.all(20),
                      decoration: BoxDecoration(
                        color: Colors.white,
                        borderRadius: AppRadius.lgAll,
                        border: Border.all(color: AppColors.border),
                      ),
                      child: Column(
                        children: [
                          Container(
                            width: 72,
                            height: 72,
                            decoration: const BoxDecoration(
                              color: AppColors.primaryLight,
                              shape: BoxShape.circle,
                            ),
                            child: const Icon(
                              Icons.add_location_alt_rounded,
                              size: 34,
                              color: AppColors.primary,
                            ),
                          ),
                          const SizedBox(height: 14),
                          Text(
                            'Add a delivery address',
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                          const SizedBox(height: 6),
                          const Text(
                            'Choose your location and enter delivery details now.',
                            textAlign: TextAlign.center,
                            style: TextStyle(color: AppColors.textSecondary),
                          ),
                          const SizedBox(height: 16),
                          AppButton(
                            label: 'Add address',
                            icon: Icons.add_rounded,
                            onPressed: _openAddresses,
                          ),
                        ],
                      ),
                    )
                  else
                    ...addresses.map(
                      (a) => AddressCard(
                        address: a,
                        selectable: true,
                        selected: selected == a['addressId'],
                        onTap:
                            () => setState(() {
                              selected = a['addressId'] as String;
                              orderId = null;
                            }),
                      ),
                    ),
                  if (addresses.isNotEmpty)
                    Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton.icon(
                        onPressed: _openAddresses,
                        icon: const Icon(Icons.add_location_alt_outlined),
                        label: const Text('Add another address'),
                      ),
                    ),
                  const SizedBox(height: 8),
                  Container(
                    padding: const EdgeInsets.all(16),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: AppRadius.lgAll,
                      border: Border.all(color: AppColors.border),
                    ),
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text(
                          'Payable amount',
                          style: TextStyle(fontWeight: FontWeight.w600),
                        ),
                        Text(
                          '₹${cart?.grandTotal.toStringAsFixed(2) ?? '0.00'}',
                          style: Theme.of(context).textTheme.titleLarge,
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 18),
                  AppButton(
                    label: 'Pay securely with Razorpay',
                    onPressed: pay,
                  ),
                ],
              ),
    );
  }
}
