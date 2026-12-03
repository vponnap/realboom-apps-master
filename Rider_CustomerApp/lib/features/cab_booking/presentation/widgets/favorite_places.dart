import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/storage/saved_places_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../domain/map_models.dart';
import '../../place_search_constants.dart';

/// Saved places (Home / Work / custom labels such as Hostel) as a row of chips (contract 9.5). Places stored without
/// coordinates are left out: they cannot be booked to.
class FavoriteChips extends ConsumerWidget {
  const FavoriteChips({super.key, required this.onSelected, this.padding = EdgeInsets.zero});

  final ValueChanged<PlaceSuggestion> onSelected;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final places = ref.watch(savedPlacesProvider).where((p) => p.hasPoint).toList()
      ..sort((a, b) => favoriteOrder(a.label).compareTo(favoriteOrder(b.label)));
    if (places.isEmpty) return const SizedBox.shrink();
    return SizedBox(
      height: 40,
      child: ListView.separated(
        padding: padding,
        scrollDirection: Axis.horizontal,
        itemCount: places.length,
        separatorBuilder: (_, __) => const SizedBox(width: 8),
        itemBuilder: (context, index) {
          final place = places[index];
          return ActionChip(
            key: ValueKey('favorite-${place.key}'),
            avatar: Icon(favoriteIcon(place.label), size: 18, color: context.palette.accent),
            label: Text(place.label, maxLines: 1, overflow: TextOverflow.ellipsis),
            onPressed: () => onSelected(savedPlaceToSuggestion(place)),
          );
        },
      ),
    );
  }
}

/// Home first, then Work, then the custom labels.
int favoriteOrder(String label) => switch (label.trim().toLowerCase()) {
      'home' => 0,
      'work' => 1,
      _ => 2,
    };

IconData favoriteIcon(String label) => switch (label.trim().toLowerCase()) {
      'home' => Icons.home_rounded,
      'work' => Icons.work_rounded,
      _ => Icons.star_rounded,
    };

PlaceSuggestion savedPlaceToSuggestion(SavedPlace place) => PlaceSuggestion(
      name: place.label,
      label: place.address.isEmpty ? place.label : place.address,
      point: place.point,
    );

/// Asks for a label (Home, Work or a custom one) and saves [place] under it through the saved-places API. Returns
/// true when it was saved.
Future<bool> showSaveFavoriteSheet(BuildContext context, WidgetRef ref, PlaceSuggestion place) async {
  final label = await showModalBottomSheet<String>(
    context: context,
    isScrollControlled: true,
    builder: (_) => SaveFavoriteSheet(place: place),
  );
  if (label == null || label.trim().isEmpty) return false;
  await ref.read(savedPlacesProvider.notifier).save(SavedPlace(
        key: label.trim().toLowerCase(),
        label: label.trim(),
        address: place.label,
        point: place.point,
      ));
  if (context.mounted) {
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text(FavoriteStrings.saved)));
  }
  return true;
}

/// The label picker: Home / Work chips, or "Other" with a free text name. Pops with the chosen label.
class SaveFavoriteSheet extends StatefulWidget {
  const SaveFavoriteSheet({super.key, required this.place});

  final PlaceSuggestion place;

  @override
  State<SaveFavoriteSheet> createState() => _SaveFavoriteSheetState();
}

class _SaveFavoriteSheetState extends State<SaveFavoriteSheet> {
  final _custom = TextEditingController();
  String _choice = FavoriteStrings.home;

  @override
  void dispose() {
    _custom.dispose();
    super.dispose();
  }

  String get _label => _choice == FavoriteStrings.other ? _custom.text.trim() : _choice;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 20, 20, 20 + MediaQuery.viewInsetsOf(context).bottom),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(FavoriteStrings.sheetTitle,
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800, color: palette.textPrimary)),
          const SizedBox(height: 6),
          Text(widget.place.label,
              maxLines: 2, overflow: TextOverflow.ellipsis, style: TextStyle(color: palette.textSecondary)),
          const SizedBox(height: 16),
          Wrap(
            spacing: 8,
            children: [
              for (final option in [...FavoriteStrings.presetLabels, FavoriteStrings.other])
                ChoiceChip(
                  label: Text(option),
                  selected: _choice == option,
                  onSelected: (_) => setState(() => _choice = option),
                ),
            ],
          ),
          if (_choice == FavoriteStrings.other) ...[
            const SizedBox(height: 12),
            TextField(
              key: const ValueKey('favorite-custom-label'),
              controller: _custom,
              autofocus: true,
              textCapitalization: TextCapitalization.words,
              decoration: const InputDecoration(hintText: FavoriteStrings.customLabelHint),
              onChanged: (_) => setState(() {}),
            ),
          ],
          const SizedBox(height: 20),
          Row(
            children: [
              Expanded(
                child: OutlinedButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: const Text(FavoriteStrings.cancel),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: FilledButton(
                  onPressed: _label.isEmpty ? null : () => Navigator.of(context).pop(_label),
                  child: const Text(FavoriteStrings.save),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
