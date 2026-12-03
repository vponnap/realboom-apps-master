import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../shared/models/catalog_models.dart';
import '../../../shared/widgets/food_image.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/restaurant_card.dart';

class CategoriesScreen extends ConsumerStatefulWidget {
  const CategoriesScreen({this.selected, super.key});
  final CategoryModel? selected;
  @override
  ConsumerState<CategoriesScreen> createState() => _CategoriesScreenState();
}

class _CategoriesScreenState extends ConsumerState<CategoriesScreen> {
  late final Future<List<Map<String, dynamic>>> data =
      widget.selected == null
          ? ref.read(appRepositoryProvider).categories()
          : ref
              .read(appRepositoryProvider)
              .categoryRestaurants(widget.selected!.id);
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(widget.selected?.name ?? 'Food Categories')),
    body: FutureBuilder<List<Map<String, dynamic>>>(
      future: data,
      builder: (context, snapshot) {
        if (snapshot.hasError)
          return AsyncErrorPanel(
            snapshot.error!,
            retry: () => Navigator.pop(context),
          );
        if (!snapshot.hasData)
          return const Center(child: CircularProgressIndicator());
        final values = snapshot.data!;
        if (widget.selected != null)
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (values.isEmpty)
                const Padding(
                  padding: EdgeInsets.only(top: 80),
                  child: Center(
                    child: Text(
                      'No restaurants available in this category.',
                      style: TextStyle(color: AppColors.textSecondary),
                    ),
                  ),
                ),
              for (final value in values)
                RestaurantCard(RestaurantModel.fromJson(value)),
            ],
          );
        return GridView.builder(
          padding: const EdgeInsets.all(16),
          itemCount: values.length,
          gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: 3,
            mainAxisSpacing: 12,
            crossAxisSpacing: 12,
            childAspectRatio: .85,
          ),
          itemBuilder: (_, i) {
            final category = CategoryModel.fromJson(values[i]);
            return Card(
              clipBehavior: Clip.antiAlias,
              child: InkWell(
                onTap:
                    () => Navigator.push(
                      context,
                      MaterialPageRoute(
                        builder: (_) => CategoriesScreen(selected: category),
                      ),
                    ),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    ClipOval(
                      child: FoodImage(
                        category.imageUrl,
                        width: 64,
                        height: 64,
                        fallbackLabel: category.name,
                      ),
                    ),
                    const SizedBox(height: 10),
                    Text(
                      category.name,
                      textAlign: TextAlign.center,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(fontWeight: FontWeight.w600),
                    ),
                  ],
                ),
              ),
            );
          },
        );
      },
    ),
  );
}
