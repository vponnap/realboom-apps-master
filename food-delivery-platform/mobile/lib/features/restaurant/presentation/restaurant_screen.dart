import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../shared/models/catalog_models.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/food_image.dart';
import '../../../shared/widgets/price_view.dart';
import '../../../shared/widgets/rating_badge.dart';
import '../../cart/presentation/cart_screen.dart';

final restaurantMenuProvider = FutureProvider.autoDispose
    .family<List<FoodModel>, String>(
      (ref, id) => ref.watch(appRepositoryProvider).menu(id),
    );

class RestaurantScreen extends ConsumerWidget {
  const RestaurantScreen({required this.restaurant, super.key});
  final RestaurantModel restaurant;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final provider = restaurantMenuProvider(restaurant.id);
    final menu = ref.watch(provider);
    return Scaffold(
      appBar: AppBar(title: Text(restaurant.name)),
      bottomNavigationBar: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: FilledButton.icon(
            onPressed:
                () => Navigator.push(
                  context,
                  MaterialPageRoute(builder: (_) => const CartScreen()),
                ),
            icon: const Icon(Icons.shopping_bag_rounded, size: 18),
            label: const Text('View cart'),
          ),
        ),
      ),
      body: menu.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error:
            (e, _) => AsyncErrorPanel(e, retry: () => ref.invalidate(provider)),
        data:
            (foods) => ListView(
              padding: const EdgeInsets.all(16),
              children: [
                ClipRRect(
                  borderRadius: AppRadius.lgAll,
                  child: FoodImage(
                    restaurant.coverImage,
                    width: double.infinity,
                    height: 190,
                    fallbackLabel:
                        '${restaurant.name} ${restaurant.cuisines.join(' ')}',
                  ),
                ),
                const SizedBox(height: 18),
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Expanded(
                      child: Text(
                        restaurant.name,
                        style: Theme.of(context).textTheme.headlineSmall,
                      ),
                    ),
                    RatingBadge(restaurant.rating, filled: true),
                  ],
                ),
                const SizedBox(height: 8),
                Text(
                  restaurant.description,
                  style: const TextStyle(color: AppColors.textSecondary),
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Flexible(
                      child: Text(
                        restaurant.cuisines.join(', '),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: AppColors.textSecondary,
                          fontSize: 13,
                        ),
                      ),
                    ),
                    const Text(
                      ' • ',
                      style: TextStyle(color: AppColors.textSecondary),
                    ),
                    Icon(
                      Icons.access_time_rounded,
                      size: 14,
                      color: AppColors.textSecondary,
                    ),
                    const SizedBox(width: 3),
                    Text(
                      '${restaurant.deliveryTime} min',
                      style: const TextStyle(
                        color: AppColors.textSecondary,
                        fontSize: 13,
                      ),
                    ),
                  ],
                ),
                const Divider(height: 32),
                Text(
                  'Full menu',
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                ...foods.map((food) => _FoodTile(food)),
              ],
            ),
      ),
    );
  }
}

class _FoodTile extends ConsumerWidget {
  const _FoodTile(this.food);
  final FoodModel food;
  @override
  Widget build(BuildContext context, WidgetRef ref) => Container(
    margin: const EdgeInsets.only(bottom: 12),
    padding: const EdgeInsets.all(10),
    decoration: BoxDecoration(
      color: Colors.white,
      borderRadius: AppRadius.lgAll,
      border: Border.all(color: AppColors.border),
    ),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Stack(
          children: [
            ClipRRect(
              borderRadius: AppRadius.mdAll,
              child: FoodImage(
                food.imageUrl,
                width: 82,
                height: 90,
                fallbackLabel: food.name,
              ),
            ),
            Positioned(
              left: 4,
              top: 4,
              child: Icon(
                food.vegetarian
                    ? Icons.stop_circle_outlined
                    : Icons.change_history_rounded,
                size: 15,
                color: food.vegetarian ? AppColors.primary : AppColors.error,
              ),
            ),
          ],
        ),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(food.name, style: Theme.of(context).textTheme.titleMedium),
              const SizedBox(height: 4),
              Row(
                children: [
                  PriceView(food.payable, originalAmount: food.price, size: 14),
                  const SizedBox(width: 8),
                  RatingBadge(food.rating, dense: true),
                ],
              ),
              const SizedBox(height: 4),
              Text(
                food.description,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(
                  color: AppColors.textSecondary,
                  fontSize: 12.5,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(width: 8),
        FilledButton.tonal(
          onPressed: () => _customize(context, ref),
          style: FilledButton.styleFrom(minimumSize: const Size(0, 36)),
          child: const Text('Add'),
        ),
      ],
    ),
  );

  Future<void> _customize(BuildContext context, WidgetRef ref) async {
    String? variant =
        food.variants.isEmpty ? null : food.variants.first['name']?.toString();
    final addons = <String>{};
    final confirmed = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      builder:
          (context) => StatefulBuilder(
            builder:
                (context, setSheetState) => SingleChildScrollView(
                  child: Padding(
                    padding: const EdgeInsets.all(20),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        ClipRRect(
                          borderRadius: AppRadius.lgAll,
                          child: FoodImage(
                            food.imageUrl,
                            height: 170,
                            width: double.infinity,
                            fallbackLabel: food.name,
                          ),
                        ),
                        const SizedBox(height: 16),
                        Text(
                          'Customize ${food.name}',
                          style: Theme.of(context).textTheme.titleLarge,
                        ),
                        const SizedBox(height: 4),
                        if (food.variants.isNotEmpty)
                          Padding(
                            padding: const EdgeInsets.only(top: 8, bottom: 4),
                            child: Text(
                              'Choose your option',
                              style: Theme.of(context).textTheme.labelLarge,
                            ),
                          ),
                        for (final item in food.variants)
                          RadioListTile<String>(
                            contentPadding: EdgeInsets.zero,
                            value: item['name'].toString(),
                            groupValue: variant,
                            onChanged:
                                (value) => setSheetState(() => variant = value),
                            title: Text('${item['name']} · ₹${item['price']}'),
                          ),
                        if (food.addons.isNotEmpty)
                          Padding(
                            padding: const EdgeInsets.only(top: 8, bottom: 4),
                            child: Text(
                              'Add-ons',
                              style: Theme.of(context).textTheme.labelLarge,
                            ),
                          ),
                        for (final item in food.addons)
                          CheckboxListTile(
                            contentPadding: EdgeInsets.zero,
                            value: addons.contains(item['name']),
                            title: Text('${item['name']} · ₹${item['price']}'),
                            onChanged:
                                (selected) => setSheetState(() {
                                  if (selected == true)
                                    addons.add(item['name'].toString());
                                  else
                                    addons.remove(item['name']);
                                }),
                          ),
                        const SizedBox(height: 12),
                        SizedBox(
                          width: double.infinity,
                          child: FilledButton(
                            onPressed: () => Navigator.pop(context, true),
                            child: const Text('Add to cart'),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
          ),
    );
    if (confirmed == true) {
      await ref
          .read(cartProvider.notifier)
          .add(food.id, variant: variant, addons: addons.toList());
      if (context.mounted) {
        final state = ref.read(cartProvider);
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              state.hasError ? '${state.error}' : '${food.name} added to cart',
            ),
          ),
        );
      }
    }
  }
}
