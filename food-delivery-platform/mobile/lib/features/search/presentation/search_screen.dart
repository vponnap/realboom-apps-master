import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/models/catalog_models.dart';
import '../../../shared/widgets/app_search_bar.dart';
import '../../../shared/widgets/food_image.dart';
import '../../../shared/widgets/price_view.dart';
import '../../../shared/widgets/rating_badge.dart';
import '../../../shared/widgets/restaurant_card.dart';

class SearchScreen extends ConsumerStatefulWidget {
  const SearchScreen({this.autofocus = false, super.key});
  final bool autofocus;
  @override
  ConsumerState<SearchScreen> createState() => _SearchScreenState();
}

class _SearchScreenState extends ConsumerState<SearchScreen> {
  final controller = TextEditingController();
  Timer? timer;
  bool loading = false;
  Object? error;
  List<RestaurantModel> restaurants = [];
  List<FoodModel> foods = [];

  @override
  void dispose() {
    controller.dispose();
    timer?.cancel();
    super.dispose();
  }

  void search(String query) {
    timer?.cancel();
    final value = query.trim();
    if (value.length < 2) {
      setState(() {
        restaurants = [];
        foods = [];
        error = null;
        loading = false;
      });
      return;
    }
    timer = Timer(const Duration(milliseconds: 350), () async {
      setState(() => loading = true);
      try {
        final data = await ref.read(appRepositoryProvider).search(value);
        if (!mounted || controller.text.trim() != value) return;
        setState(() {
          restaurants =
              (data['restaurants'] as List? ?? [])
                  .map(
                    (item) =>
                        RestaurantModel.fromJson(item as Map<String, dynamic>),
                  )
                  .toList();
          foods =
              (data['foods'] as List? ?? [])
                  .map(
                    (item) => FoodModel.fromJson(item as Map<String, dynamic>),
                  )
                  .toList();
          error = null;
        });
      } catch (exception) {
        if (mounted && controller.text.trim() == value)
          setState(() => error = exception);
      } finally {
        if (mounted && controller.text.trim() == value)
          setState(() => loading = false);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final hasQuery = controller.text.trim().length >= 2;
    final isEmpty =
        hasQuery &&
        !loading &&
        error == null &&
        restaurants.isEmpty &&
        foods.isEmpty;
    return Scaffold(
      appBar: AppBar(title: const Text('Search food')),
      body: ListView(
        keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 32),
        children: [
          AppSearchBar(
            controller: controller,
            autofocus: widget.autofocus,
            onChanged: search,
            onSubmitted: search,
            hintText: 'Search dishes or restaurants',
            trailing:
                controller.text.isEmpty
                    ? null
                    : IconButton(
                      tooltip: 'Clear search',
                      onPressed: () {
                        controller.clear();
                        search('');
                      },
                      icon: const Icon(Icons.close_rounded),
                    ),
          ),
          if (loading)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: ClipRRect(
                borderRadius: AppRadius.smAll,
                child: const LinearProgressIndicator(
                  minHeight: 3,
                  backgroundColor: AppColors.primaryLight,
                  color: AppColors.primary,
                ),
              ),
            ),
          if (!hasQuery)
            const _SearchMessage(
              icon: Icons.manage_search_rounded,
              title: 'Find your next meal',
              message:
                  'Type at least two characters to search restaurants and dishes.',
            ),
          if (error != null)
            _SearchMessage(
              icon: Icons.cloud_off_rounded,
              title: 'Search is unavailable',
              message: '$error',
            ),
          if (isEmpty)
            const _SearchMessage(
              icon: Icons.search_off_rounded,
              title: 'No matches found',
              message: 'Try another dish, cuisine or restaurant name.',
            ),
          if (restaurants.isNotEmpty) ...[
            const _SectionTitle('Restaurants'),
            for (final restaurant in restaurants) RestaurantCard(restaurant),
          ],
          if (foods.isNotEmpty) ...[
            const _SectionTitle('Dishes'),
            for (final food in foods)
              Card(
                margin: const EdgeInsets.only(bottom: AppSpacing.sm),
                child: ListTile(
                  contentPadding: const EdgeInsets.all(AppSpacing.sm),
                  leading: _NetworkThumb(
                    url: food.imageUrl,
                    fallback: Icons.lunch_dining_rounded,
                  ),
                  title: Text(
                    food.name,
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                  subtitle: Padding(
                    padding: const EdgeInsets.only(top: 4),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        PriceView(food.payable, size: 14),
                        const SizedBox(width: 10),
                        RatingBadge(food.rating, dense: true),
                      ],
                    ),
                  ),
                  trailing: FilledButton.tonal(
                    onPressed:
                        () => ref.read(cartProvider.notifier).add(food.id),
                    child: const Text('Add'),
                  ),
                ),
              ),
          ],
        ],
      ),
    );
  }
}

class _NetworkThumb extends StatelessWidget {
  const _NetworkThumb({required this.url, required this.fallback});
  final String url;
  final IconData fallback;
  @override
  Widget build(BuildContext context) => ClipRRect(
    borderRadius: BorderRadius.circular(12),
    child: url.isEmpty ? _fallback() : FoodImage(url, width: 58, height: 58),
  );
  Widget _fallback() => Container(
    width: 58,
    height: 58,
    color: AppColors.primaryLight,
    child: Icon(fallback, color: AppColors.primary),
  );
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle(this.title);
  final String title;
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(2, 24, 2, 12),
    child: Text(
      title,
      style: Theme.of(
        context,
      ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
    ),
  );
}

class _SearchMessage extends StatelessWidget {
  const _SearchMessage({
    required this.icon,
    required this.title,
    required this.message,
  });
  final IconData icon;
  final String title;
  final String message;
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: 100),
    child: Column(
      children: [
        Icon(icon, size: 64, color: AppColors.textMuted),
        const SizedBox(height: 16),
        Text(
          title,
          style: Theme.of(
            context,
          ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 8),
        Text(
          message,
          textAlign: TextAlign.center,
          style: const TextStyle(color: AppColors.textSecondary),
        ),
      ],
    ),
  );
}
