import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../shared/models/catalog_models.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/restaurant_card.dart';

class RestaurantListingScreen extends ConsumerStatefulWidget {
  const RestaurantListingScreen({super.key});

  @override
  ConsumerState<RestaurantListingScreen> createState() =>
      _RestaurantListingScreenState();
}

class _RestaurantListingScreenState
    extends ConsumerState<RestaurantListingScreen> {
  final scroll = ScrollController();
  final values = <RestaurantModel>[];
  int page = 0;
  bool loading = false;
  bool more = true;
  Object? error;
  double? rating;
  bool? vegetarian;
  int? deliveryTime;
  String sort = 'rating';

  @override
  void initState() {
    super.initState();
    load();
    scroll.addListener(() {
      if (scroll.position.extentAfter < 250) load();
    });
  }

  @override
  void dispose() {
    scroll.dispose();
    super.dispose();
  }

  Future<void> load({bool reset = false}) async {
    if (loading || (!more && !reset)) return;
    if (reset) {
      page = 0;
      more = true;
      values.clear();
    }
    setState(() => loading = true);
    try {
      final result = await ref
          .read(appRepositoryProvider)
          .restaurants(
            page: page,
            rating: rating,
            vegetarian: vegetarian,
            deliveryTime: deliveryTime,
            sort: sort,
          );
      if (mounted)
        setState(() {
          values.addAll(result);
          page++;
          more = result.length == 10;
          loading = false;
          error = null;
        });
    } catch (e) {
      if (mounted)
        setState(() {
          loading = false;
          error = e;
        });
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Restaurants')),
    body: Column(
      children: [
        Container(
          padding: const EdgeInsets.symmetric(vertical: 12),
          decoration: const BoxDecoration(
            color: Colors.white,
            border: Border(bottom: BorderSide(color: AppColors.border)),
          ),
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Row(
              children: [
                FilterChip(
                  label: const Text('4+ rating'),
                  selected: rating == 4,
                  onSelected: (value) {
                    rating = value ? 4 : null;
                    load(reset: true);
                  },
                ),
                const SizedBox(width: 8),
                FilterChip(
                  label: const Text('Pure veg'),
                  selected: vegetarian == true,
                  onSelected: (value) {
                    vegetarian = value ? true : null;
                    load(reset: true);
                  },
                ),
                const SizedBox(width: 8),
                FilterChip(
                  label: const Text('Under 30 min'),
                  selected: deliveryTime == 30,
                  onSelected: (value) {
                    deliveryTime = value ? 30 : null;
                    load(reset: true);
                  },
                ),
                const SizedBox(width: 8),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  decoration: BoxDecoration(
                    color: AppColors.primarySurface,
                    borderRadius: AppRadius.pillAll,
                    border: Border.all(color: AppColors.border),
                  ),
                  child: DropdownButtonHideUnderline(
                    child: DropdownButton<String>(
                      value: sort,
                      icon: const Icon(Icons.expand_more_rounded, size: 18),
                      style: const TextStyle(
                        fontWeight: FontWeight.w600,
                        color: AppColors.textPrimary,
                        fontSize: 13,
                      ),
                      items: const [
                        DropdownMenuItem(
                          value: 'rating',
                          child: Text('Top rated'),
                        ),
                        DropdownMenuItem(
                          value: 'delivery_time',
                          child: Text('Fastest'),
                        ),
                        DropdownMenuItem(
                          value: 'price_asc',
                          child: Text('Price low to high'),
                        ),
                        DropdownMenuItem(
                          value: 'popularity',
                          child: Text('Popular'),
                        ),
                      ],
                      onChanged: (value) {
                        if (value != null) {
                          sort = value;
                          load(reset: true);
                        }
                      },
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        Expanded(
          child:
              error != null
                  ? AsyncErrorPanel(error!, retry: () => load(reset: true))
                  : RefreshIndicator(
                    onRefresh: () => load(reset: true),
                    child: ListView.builder(
                      controller: scroll,
                      padding: const EdgeInsets.all(16),
                      itemCount: values.length + (loading ? 1 : 0),
                      itemBuilder: (context, index) {
                        if (index == values.length)
                          return const Padding(
                            padding: EdgeInsets.all(20),
                            child: Center(child: CircularProgressIndicator()),
                          );
                        return RestaurantCard(values[index]);
                      },
                    ),
                  ),
        ),
      ],
    ),
  );
}
