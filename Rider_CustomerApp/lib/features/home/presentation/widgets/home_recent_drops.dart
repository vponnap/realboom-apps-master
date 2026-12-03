import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/storage/saved_places_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../cab_booking/data/recent_places_store.dart';
import '../../../cab_booking/domain/map_models.dart';
import '../../../cab_booking/place_search_constants.dart';
import '../../../cab_booking/presentation/widgets/favorite_places.dart';
import '../../../cab_booking/providers/place_search_provider.dart';
import '../../home_constants.dart';

/// The saved place that is the same place as [place] (same name and address, or a few metres apart), if any.
SavedPlace? favoriteMatching(List<SavedPlace> saved, PlaceSuggestion place) {
  for (final favorite in saved) {
    if (favorite.hasPoint && RecentPlacesStore.isSamePlace(savedPlaceToSuggestion(favorite), place)) return favorite;
  }
  return null;
}

/// The last [HomeLayout.recentDropCount] drop searches, newest first (contract 9.2): history icon, name, address and a
/// heart that saves the place as a favorite (or removes it when it already is one). Tapping a row calls [onSelected].
class HomeRecentDrops extends ConsumerWidget {
  const HomeRecentDrops({super.key, required this.onSelected});

  final ValueChanged<PlaceSuggestion> onSelected;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final recents = ref
        .watch(recentPlacesProvider)
        .where((r) => r.mode == PlaceMode.drop)
        .take(HomeLayout.recentDropCount)
        .map((r) => r.place)
        .toList();
    if (recents.isEmpty) return const SizedBox.shrink();
    final saved = ref.watch(savedPlacesProvider);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (var i = 0; i < recents.length; i++)
          _RecentRow(
            index: i,
            place: recents[i],
            favorite: favoriteMatching(saved, recents[i]),
            onTap: () => onSelected(recents[i]),
            onToggleFavorite: () => _toggleFavorite(context, ref, recents[i], favoriteMatching(saved, recents[i])),
          ),
      ],
    );
  }

  Future<void> _toggleFavorite(BuildContext context, WidgetRef ref, PlaceSuggestion place, SavedPlace? favorite) async {
    final messenger = ScaffoldMessenger.maybeOf(context);
    final places = ref.read(savedPlacesProvider.notifier);
    if (favorite != null) {
      await places.remove(favorite.key);
      messenger?.showSnackBar(const SnackBar(content: Text(HomeStrings.favoriteRemoved)));
      return;
    }
    final label = place.name.trim();
    await places.save(SavedPlace(key: label.toLowerCase(), label: label, address: place.label, point: place.point));
    messenger?.showSnackBar(const SnackBar(content: Text(HomeStrings.favoriteSaved)));
  }
}

class _RecentRow extends StatelessWidget {
  const _RecentRow({
    required this.index,
    required this.place,
    required this.favorite,
    required this.onTap,
    required this.onToggleFavorite,
  });

  final int index;
  final PlaceSuggestion place;
  final SavedPlace? favorite;
  final VoidCallback onTap;
  final VoidCallback onToggleFavorite;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final isFavorite = favorite != null;
    final showAddress = place.label.trim().isNotEmpty && place.label != place.name;
    return InkWell(
      key: ValueKey('home-recent-$index'),
      onTap: onTap,
      borderRadius: BorderRadius.circular(12),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 6),
        child: Row(
          children: [
            Container(
              width: 36,
              height: 36,
              decoration: BoxDecoration(color: palette.backgroundSoft, shape: BoxShape.circle),
              child: Icon(Icons.history_rounded, size: 20, color: palette.textSecondary),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    place.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: palette.textPrimary),
                  ),
                  if (showAddress)
                    Text(
                      place.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(fontSize: 12, color: palette.textSecondary),
                    ),
                ],
              ),
            ),
            IconButton(
              key: ValueKey('home-recent-favorite-$index'),
              tooltip: isFavorite ? HomeStrings.removeFavorite : HomeStrings.addFavorite,
              onPressed: onToggleFavorite,
              icon: Icon(
                isFavorite ? Icons.favorite_rounded : Icons.favorite_border_rounded,
                color: isFavorite ? palette.error : palette.textMuted,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
