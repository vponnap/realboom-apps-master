import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../shared/models/catalog_models.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/food_image.dart';
import '../../../shared/widgets/app_search_bar.dart';
import '../../../shared/widgets/rating_badge.dart';
import '../../../shared/widgets/restaurant_card.dart';
import '../../../shared/widgets/section_header.dart';
import '../../cart/presentation/cart_screen.dart';
import '../../restaurant/presentation/restaurant_screen.dart';
import '../../restaurant/presentation/restaurant_listing_screen.dart';
import '../../search/presentation/search_screen.dart';
import '../../profile/presentation/addresses_screen.dart';
import '../../profile/presentation/account_lists_screen.dart';
import 'categories_screen.dart';

class HomeScreen extends ConsumerWidget {
  const HomeScreen({required this.name, super.key});
  final String name;
  void open(BuildContext context, Widget page) =>
      Navigator.push(context, MaterialPageRoute(builder: (_) => page));
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(homeProvider);
    final addresses = ref.watch(deliveryAddressesProvider).valueOrNull ?? [];
    final address =
        addresses.isEmpty
            ? null
            : addresses.firstWhere(
              (a) => a['isDefault'] == true,
              orElse: () => addresses.first,
            );
    return Scaffold(
      appBar: AppBar(
        title: InkWell(
          onTap: () async {
            await Navigator.push(
              context,
              MaterialPageRoute(builder: (_) => const AddressesScreen()),
            );
            ref.invalidate(deliveryAddressesProvider);
          },
          child: Row(
            children: [
              const Icon(
                Icons.location_on_rounded,
                color: AppColors.primary,
                size: 22,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text(
                      'Delivering to',
                      style: TextStyle(
                        fontSize: 11,
                        color: AppColors.textSecondary,
                      ),
                    ),
                    Text(
                      address == null
                          ? 'Choose delivery address'
                          : '${address['label'] ?? 'Home'} · ${address['area'] ?? address['city'] ?? ''}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        fontSize: 14,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
              ),
              const Icon(Icons.expand_more_rounded, size: 18),
            ],
          ),
        ),
        actions: [
          IconButton(
            onPressed: () => open(context, const CartScreen()),
            icon: const Icon(Icons.shopping_bag_outlined),
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () => ref.refresh(homeProvider.future),
        child: state.when(
          loading: () => const Center(child: CircularProgressIndicator()),
          error:
              (e, _) =>
                  AsyncErrorPanel(e, retry: () => ref.invalidate(homeProvider)),
          data:
              (home) => ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  AppSearchBar(
                    readOnly: true,
                    onTap:
                        () =>
                            open(context, const SearchScreen(autofocus: true)),
                    hintText: 'Search for restaurants, dishes...',
                  ),
                  const SizedBox(height: 18),
                  if (home.offers.isNotEmpty)
                    InkWell(
                      onTap:
                          () => open(
                            context,
                            const AccountListScreen(
                              type: AccountListType.coupons,
                            ),
                          ),
                      borderRadius: AppRadius.lgAll,
                      child: Container(
                        padding: const EdgeInsets.all(22),
                        clipBehavior: Clip.antiAlias,
                        decoration: BoxDecoration(
                          borderRadius: AppRadius.lgAll,
                          gradient: const LinearGradient(
                            colors: AppColors.gradientOrange,
                          ),
                        ),
                        child: Row(
                          children: [
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  const Text(
                                    'A little treat for you',
                                    style: TextStyle(
                                      color: Colors.white,
                                      fontSize: 22,
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                  const SizedBox(height: 8),
                                  Text(
                                    home.offers.first['description']
                                            ?.toString() ??
                                        'Discover today\'s offers',
                                    style: const TextStyle(color: Colors.white),
                                  ),
                                  const SizedBox(height: 10),
                                  Text(
                                    'Use ${home.offers.first['code'] ?? ''}  →',
                                    style: const TextStyle(
                                      color: Colors.white,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            if (home.foods.isNotEmpty)
                              ClipOval(
                                child: FoodImage(
                                  home.foods.first.imageUrl,
                                  width: 88,
                                  height: 88,
                                  fallbackLabel: home.foods.first.name,
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  SectionHeader(
                    'What are you craving?',
                    onAction: () => open(context, const CategoriesScreen()),
                  ),
                  SizedBox(
                    height: 106,
                    child: ListView.separated(
                      scrollDirection: Axis.horizontal,
                      itemCount: home.categories.length,
                      separatorBuilder: (_, __) => const SizedBox(width: 14),
                      itemBuilder:
                          (_, i) => SizedBox(
                            width: 76,
                            child: InkWell(
                              onTap:
                                  () => open(
                                    context,
                                    CategoriesScreen(
                                      selected: home.categories[i],
                                    ),
                                  ),
                              child: Column(
                                children: [
                                  ClipOval(
                                    child: FoodImage(
                                      home.categories[i].imageUrl,
                                      width: 66,
                                      height: 66,
                                      fallbackLabel: home.categories[i].name,
                                    ),
                                  ),
                                  const SizedBox(height: 9),
                                  Text(
                                    home.categories[i].name,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: const TextStyle(fontSize: 12),
                                  ),
                                ],
                              ),
                            ),
                          ),
                    ),
                  ),
                  SectionHeader(
                    'Recommended for you',
                    onAction:
                        () => open(context, const RestaurantListingScreen()),
                  ),
                  for (final value in home.recommended) RestaurantCard(value),
                  if (home.topRated.isNotEmpty) ...[
                    const SectionHeader('Top rated'),
                    for (final value in home.topRated.take(4))
                      RestaurantCard(value),
                  ],
                  if (home.foods.isNotEmpty)
                    const SectionHeader('Popular dishes'),
                  for (final food in home.foods)
                    Card(
                      margin: const EdgeInsets.only(bottom: 12),
                      child: ListTile(
                        contentPadding: const EdgeInsets.all(10),
                        leading: ClipRRect(
                          borderRadius: AppRadius.mdAll,
                          child: FoodImage(
                            food.imageUrl,
                            width: 60,
                            height: 60,
                            fallbackLabel: food.name,
                          ),
                        ),
                        title: Text(
                          food.name,
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                        subtitle: Padding(
                          padding: const EdgeInsets.only(top: 4),
                          child: Row(
                            children: [
                              Text(
                                '₹${food.payable}',
                                style: const TextStyle(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              const SizedBox(width: 8),
                              RatingBadge(food.rating, dense: true),
                            ],
                          ),
                        ),
                        onTap: () async {
                          final data = await ref
                              .read(appRepositoryProvider)
                              .restaurant(food.restaurantId);
                          if (context.mounted)
                            open(
                              context,
                              RestaurantScreen(
                                restaurant: RestaurantModel.fromJson(
                                  data['restaurant'] as Map<String, dynamic>,
                                ),
                              ),
                            );
                        },
                        trailing: const Icon(Icons.chevron_right_rounded),
                      ),
                    ),
                  if (home.favorites.isNotEmpty) ...[
                    const SectionHeader('Your favorites'),
                    for (final value in home.favorites) RestaurantCard(value),
                  ],
                  const SizedBox(height: 24),
                  const Text(
                    'Good food, delivered fast.',
                    textAlign: TextAlign.center,
                    style: TextStyle(color: AppColors.textMuted),
                  ),
                ],
              ),
        ),
      ),
    );
  }
}
