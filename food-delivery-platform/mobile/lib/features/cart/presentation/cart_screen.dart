import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/quantity_stepper.dart';
import '../../checkout/presentation/checkout_screen.dart';
import '../../../shared/widgets/brand.dart';
import 'coupon_screen.dart';
import '../../../shared/widgets/food_image.dart';

class CartScreen extends ConsumerWidget {
  const CartScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(cartProvider);
    return Scaffold(
      appBar: AppBar(title: const Text('Your cart')),
      body: state.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error:
            (e, _) => AsyncErrorPanel(
              e,
              retry: () => ref.read(cartProvider.notifier).load(),
            ),
        data: (cart) {
          if (cart == null || cart.items.isEmpty) {
            return FoodoraState(
              title: 'Your cart is empty',
              message: 'Your delicious journey begins here!',
              action: () => Navigator.pop(context),
            );
          }
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              for (final item in cart.items)
                Container(
                  margin: const EdgeInsets.only(bottom: 12),
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: AppRadius.lgAll,
                    border: Border.all(color: AppColors.border),
                  ),
                  child: Row(
                    children: [
                      ClipRRect(
                        borderRadius: AppRadius.mdAll,
                        child: FoodImage(
                          item.imageUrl,
                          width: 56,
                          height: 56,
                          fallbackLabel: item.foodName,
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              item.foodName,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: const TextStyle(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              '₹${item.unitPrice}',
                              style: const TextStyle(
                                color: AppColors.textSecondary,
                                fontSize: 13,
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 8),
                      QuantityStepper(
                        quantity: item.quantity,
                        onDecrement:
                            () => ref
                                .read(cartProvider.notifier)
                                .quantity(item.foodItemId, item.quantity - 1),
                        onIncrement:
                            () => ref
                                .read(cartProvider.notifier)
                                .quantity(item.foodItemId, item.quantity + 1),
                      ),
                    ],
                  ),
                ),
              InkWell(
                borderRadius: AppRadius.lgAll,
                onTap:
                    () => Navigator.push(
                      context,
                      MaterialPageRoute(builder: (_) => const CouponScreen()),
                    ),
                child: Container(
                  margin: const EdgeInsets.only(bottom: 16),
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: AppColors.accentSurface,
                    borderRadius: AppRadius.lgAll,
                  ),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.local_offer_rounded,
                        color: AppColors.accent,
                      ),
                      const SizedBox(width: 12),
                      const Expanded(
                        child: Text(
                          'Apply Coupon',
                          style: TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ),
                      const Icon(
                        Icons.chevron_right_rounded,
                        color: AppColors.accent,
                      ),
                    ],
                  ),
                ),
              ),
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: AppRadius.lgAll,
                  border: Border.all(color: AppColors.border),
                ),
                child: Column(
                  children: [
                    _price('Subtotal', cart.subtotal),
                    _price('Discount', -cart.discount),
                    _price('Tax', cart.tax),
                    _price('Delivery', cart.deliveryFee),
                    _price('Packing', cart.packingCharge),
                    _price('Platform fee', cart.platformFee),
                    const Divider(height: 24),
                    _price('To pay', cart.grandTotal, bold: true),
                  ],
                ),
              ),
              const SizedBox(height: 20),
              FilledButton(
                onPressed:
                    () => Navigator.push(
                      context,
                      MaterialPageRoute(builder: (_) => const CheckoutScreen()),
                    ),
                child: const Text('Proceed to Checkout'),
              ),
            ],
          );
        },
      ),
    );
  }

  Widget _price(String label, num value, {bool bold = false}) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 5),
    child: Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        Text(
          label,
          style: TextStyle(
            fontWeight: bold ? FontWeight.w800 : FontWeight.w500,
            color: bold ? AppColors.textPrimary : AppColors.textSecondary,
            fontSize: bold ? 16 : 14,
          ),
        ),
        Text(
          '₹${value.toStringAsFixed(2)}',
          style: TextStyle(
            fontWeight: bold ? FontWeight.w800 : FontWeight.w600,
            fontSize: bold ? 16 : 14,
          ),
        ),
      ],
    ),
  );
}
