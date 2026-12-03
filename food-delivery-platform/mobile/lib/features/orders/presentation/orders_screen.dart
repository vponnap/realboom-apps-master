import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/brand.dart';
import '../../../shared/widgets/food_image.dart';
import '../../../shared/widgets/loading_skeleton.dart';
import '../../cart/presentation/cart_screen.dart';
import 'order_detail_screen.dart';

class OrdersScreen extends ConsumerStatefulWidget {
  const OrdersScreen({super.key});
  @override
  ConsumerState<OrdersScreen> createState() => _OrdersScreenState();
}

class _OrdersScreenState extends ConsumerState<OrdersScreen> {
  String filter = 'All';
  bool busy = false;
  Future<void> reorder(Map<String, dynamic> order) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder:
          (dialog) => AlertDialog(
            title: const Text('Order Again?'),
            content: const Text(
              'Add these dishes to a new cart? Your current cart will be replaced. Prices and availability will be checked again.',
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(dialog, false),
                child: const Text('Go Back'),
              ),
              FilledButton(
                onPressed: () => Navigator.pop(dialog, true),
                child: const Text('Add to Cart'),
              ),
            ],
          ),
    );
    if (confirmed != true) return;
    setState(() => busy = true);
    try {
      await ref
          .read(appRepositoryProvider)
          .reorder(order['orderId'].toString());
      await ref.read(cartProvider.notifier).load();
      if (mounted)
        await Navigator.push(
          context,
          MaterialPageRoute(builder: (_) => const CartScreen()),
        );
    } catch (e) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$e')));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Your Orders')),
    body: Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(
            AppSpacing.screen,
            AppSpacing.sm,
            AppSpacing.screen,
            AppSpacing.sm,
          ),
          child: Row(
            children: [
              for (final value in ['All', 'Delivered', 'Cancelled'])
                Padding(
                  padding: const EdgeInsets.only(right: AppSpacing.sm),
                  child: ChoiceChip(
                    label: Text(value),
                    selected: filter == value,
                    onSelected: (_) => setState(() => filter = value),
                  ),
                ),
            ],
          ),
        ),
        Expanded(
          child: ref
              .watch(ordersProvider)
              .when(
                loading:
                    () => ListView(
                      padding: const EdgeInsets.all(AppSpacing.screen),
                      children: const [
                        CardSkeleton(),
                        CardSkeleton(),
                        CardSkeleton(),
                      ],
                    ),
                error:
                    (e, _) => AsyncErrorPanel(
                      e,
                      retry: () => ref.invalidate(ordersProvider),
                    ),
                data: (all) {
                  final orders =
                      all
                          .where(
                            (o) =>
                                filter == 'All' ||
                                o['orderStatus'] == filter.toUpperCase(),
                          )
                          .toList();
                  if (orders.isEmpty)
                    return const FoodoraState(
                      title: 'No Orders Yet',
                      message: 'Your delicious journey begins here!',
                    );
                  return RefreshIndicator(
                    onRefresh: () => ref.refresh(ordersProvider.future),
                    child: ListView.builder(
                      padding: const EdgeInsets.all(AppSpacing.screen),
                      itemCount: orders.length,
                      itemBuilder: (_, i) {
                        final o = orders[i];
                        final items = o['items'] as List? ?? [];
                        final first =
                            items.isEmpty
                                ? <String, dynamic>{}
                                : items.first as Map<String, dynamic>;
                        final status = o['orderStatus'].toString();
                        return Card(
                          margin: const EdgeInsets.only(bottom: AppSpacing.md),
                          clipBehavior: Clip.antiAlias,
                          child: InkWell(
                            onTap:
                                () => Navigator.push(
                                  context,
                                  MaterialPageRoute(
                                    builder:
                                        (_) => OrderDetailScreen(
                                          orderId: o['orderId'].toString(),
                                        ),
                                  ),
                                ),
                            child: Padding(
                              padding: const EdgeInsets.all(AppSpacing.md),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      ClipRRect(
                                        borderRadius: AppRadius.mdAll,
                                        child: FoodImage(
                                          first['imageUrl']?.toString() ?? '',
                                          width: 64,
                                          height: 64,
                                          fallbackLabel:
                                              first['foodName']?.toString() ??
                                              '',
                                        ),
                                      ),
                                      const SizedBox(width: AppSpacing.md),
                                      Expanded(
                                        child: Column(
                                          crossAxisAlignment:
                                              CrossAxisAlignment.start,
                                          children: [
                                            Text(
                                              first['foodName']?.toString() ??
                                                  o['orderNumber']
                                                      ?.toString() ??
                                                  'Order',
                                              maxLines: 1,
                                              overflow: TextOverflow.ellipsis,
                                              style: const TextStyle(
                                                fontWeight: FontWeight.w700,
                                                fontSize: 15.5,
                                              ),
                                            ),
                                            const SizedBox(
                                              height: AppSpacing.xs,
                                            ),
                                            Text(
                                              '₹${o['totalAmount']}',
                                              style: const TextStyle(
                                                color: AppColors.textSecondary,
                                                fontWeight: FontWeight.w600,
                                              ),
                                            ),
                                            const SizedBox(
                                              height: AppSpacing.xs,
                                            ),
                                            _OrderStatusBadge(status),
                                          ],
                                        ),
                                      ),
                                      const Icon(
                                        Icons.chevron_right_rounded,
                                        color: AppColors.textMuted,
                                      ),
                                    ],
                                  ),
                                  const SizedBox(height: AppSpacing.sm),
                                  Align(
                                    alignment: Alignment.centerRight,
                                    child: FilledButton(
                                      onPressed: busy ? null : () => reorder(o),
                                      child: const Text('Reorder'),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        );
                      },
                    ),
                  );
                },
              ),
        ),
      ],
    ),
  );
}

/// Small pill recoloring an order's status consistently: green for
/// delivered/in-progress states, error-red for cancelled, accent for
/// refund-related states. Does not invent any new status values.
class _OrderStatusBadge extends StatelessWidget {
  const _OrderStatusBadge(this.status);
  final String status;

  @override
  Widget build(BuildContext context) {
    Color background;
    Color foreground;
    switch (status) {
      case 'CANCELLED':
        background = AppColors.errorSurface;
        foreground = AppColors.error;
        break;
      case 'REFUND_PENDING':
      case 'REFUNDED':
        background = AppColors.accentSurface;
        foreground = AppColors.accentDark;
        break;
      default:
        background = AppColors.primarySurface;
        foreground = AppColors.primary;
    }
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: background,
        borderRadius: AppRadius.pillAll,
      ),
      child: Text(
        status.replaceAll('_', ' '),
        style: TextStyle(
          color: foreground,
          fontWeight: FontWeight.w700,
          fontSize: 11.5,
        ),
      ),
    );
  }
}
