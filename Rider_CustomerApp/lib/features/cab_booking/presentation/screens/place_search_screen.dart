import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/theme/app_theme.dart';
import '../../domain/map_models.dart';
import '../../place_search_constants.dart';
import '../../providers/booking_flow_provider.dart';
import '../../providers/place_search_provider.dart';
import '../widgets/favorite_places.dart';

/// Records [place] as the trip's pickup or drop (and as a recent of that mode). Never navigates: the trip planner
/// shows both ends and only its Continue button moves on to vehicle selection (contract 9.3). The route and fares
/// load in the background; the flow state already holds the new place when this returns.
void setTripPlace(WidgetRef ref, PlaceMode mode, PlaceSuggestion place) {
  final flow = ref.read(bookingFlowProvider.notifier);
  unawaited(ref.read(recentPlacesProvider.notifier).add(mode, place));
  unawaited(mode == PlaceMode.pickup ? flow.setPickup(place) : flow.setDrop(place));
}

/// True when [pickup] and [drop] are both set and far enough apart to be a trip.
bool tripPlacesReady(PlaceSuggestion? pickup, PlaceSuggestion? drop) =>
    pickup != null && drop != null && !samePlace(pickup, drop);

/// True when the two places are closer than [PlaceSearchConfig.samePlaceMeters].
bool samePlace(PlaceSuggestion a, PlaceSuggestion b) =>
    const Distance().as(LengthUnit.Meter, a.point, b.point) < PlaceSearchConfig.samePlaceMeters;

/// The trip planner (route `/place-search?mode=pickup|drop`): a card with the pickup (green) and the drop (red) field,
/// both always visible, and a swap button. The focused field drives the list below it: favorites, the last 3
/// recents of that mode, search as you type, "Use current location" (pickup) and "Choose on map". Picking a place
/// fills the focused field and moves to the other one while it is empty; "Continue" opens vehicle selection once both
/// ends are set and apart. [mode] is the field focused first; [newTrip] forgets an earlier trip's drop first.
class PlaceSearchScreen extends ConsumerStatefulWidget {
  const PlaceSearchScreen({super.key, required this.mode, this.newTrip = false});

  final PlaceMode mode;
  final bool newTrip;

  @override
  ConsumerState<PlaceSearchScreen> createState() => _PlaceSearchScreenState();
}

class _PlaceSearchScreenState extends ConsumerState<PlaceSearchScreen> {
  final _pickupText = TextEditingController();
  final _dropText = TextEditingController();
  final _pickupFocus = FocusNode();
  final _dropFocus = FocusNode();
  late PlaceMode _focus = widget.mode;
  bool _locating = false;

  TextEditingController _textOf(PlaceMode mode) => mode == PlaceMode.pickup ? _pickupText : _dropText;
  FocusNode _nodeOf(PlaceMode mode) => mode == PlaceMode.pickup ? _pickupFocus : _dropFocus;
  PlaceSuggestion? _placeOf(BookingFlowState flow, PlaceMode mode) =>
      mode == PlaceMode.pickup ? flow.pickup : flow.drop;

  @override
  void initState() {
    super.initState();
    final flow = ref.read(bookingFlowProvider);
    // A new trip forgets an earlier drop; the provider cannot change while the tree builds, so it is cleared after.
    final drop = widget.newTrip && flow.rideId == null ? null : flow.drop;
    if (widget.newTrip) Future.microtask(() => ref.read(bookingFlowProvider.notifier).startNewTrip());
    _pickupText.text = flow.pickup?.name ?? '';
    _dropText.text = drop?.name ?? '';
    _pickupFocus.addListener(() => _onFocusChanged(PlaceMode.pickup));
    _dropFocus.addListener(() => _onFocusChanged(PlaceMode.drop));
    // With both ends already set (e.g. a recent drop chosen on Home) the keyboard stays down.
    if (flow.pickup == null || drop == null) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _nodeOf(widget.mode).requestFocus();
      });
    }
  }

  @override
  void dispose() {
    _pickupText.dispose();
    _dropText.dispose();
    _pickupFocus.dispose();
    _dropFocus.dispose();
    super.dispose();
  }

  void _onFocusChanged(PlaceMode mode) {
    if (!mounted) return;
    final node = _nodeOf(mode);
    if (node.hasFocus) {
      if (_focus != mode) {
        // The other field shows its chosen place again, and the list starts over for this one.
        _restoreText(_focus);
        ref.read(placeSearchControllerProvider.notifier).onQueryChanged('');
      }
      final text = _textOf(mode);
      text.selection = TextSelection(baseOffset: 0, extentOffset: text.text.length);
      setState(() => _focus = mode);
    } else if (ref.read(placeSearchControllerProvider).query.isEmpty) {
      // Left without choosing anything: the field shows its place again.
      _restoreText(mode);
      setState(() {});
    }
  }

  void _restoreText(PlaceMode mode) {
    _textOf(mode).text = _placeOf(ref.read(bookingFlowProvider), mode)?.name ?? '';
  }

  /// Fills the focused field with [place]; while the other end is still empty the focus moves there.
  void _select(PlaceSuggestion place, {PlaceMode? mode, bool record = true}) {
    final target = mode ?? _focus;
    if (record) setTripPlace(ref, target, place);
    _textOf(target).text = place.name;
    ref.read(placeSearchControllerProvider.notifier).onQueryChanged('');
    final flow = ref.read(bookingFlowProvider);
    if (_placeOf(flow, target.other) == null) {
      _nodeOf(target.other).requestFocus();
      setState(() => _focus = target.other);
    } else {
      FocusScope.of(context).unfocus();
      setState(() => _focus = target);
    }
  }

  Future<void> _useCurrentLocation() async {
    setState(() => _locating = true);
    await ref.read(bookingFlowProvider.notifier).useCurrentLocationAsPickup();
    if (!mounted) return;
    setState(() => _locating = false);
    final flow = ref.read(bookingFlowProvider);
    if (flow.pickup != null && flow.error == null) {
      _select(flow.pickup!, mode: PlaceMode.pickup, record: false);
    } else if (flow.error != null) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(flow.error!)));
    }
  }

  Future<void> _chooseOnMap() async {
    final mode = _focus;
    final picked = await context.push<PlaceSuggestion>(PlaceRoutes.chooseOnMapFor(mode));
    if (picked != null && mounted) _select(picked, mode: mode);
  }

  Future<void> _swap() async {
    FocusScope.of(context).unfocus();
    ref.read(placeSearchControllerProvider.notifier).onQueryChanged('');
    final swapping = ref.read(bookingFlowProvider.notifier).swapPickupAndDrop();
    _restoreText(PlaceMode.pickup);
    _restoreText(PlaceMode.drop);
    setState(() {});
    await swapping;
  }

  void _onBack() {
    if (context.canPop()) {
      context.pop();
    } else {
      context.go(PlaceRoutes.home);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final search = ref.watch(placeSearchControllerProvider);
    final flow = ref.watch(bookingFlowProvider);
    // A place set from elsewhere (the GPS pickup resolving, a swap) shows in its field unless the user is typing there.
    ref.listen(bookingFlowProvider.select((s) => (s.pickup, s.drop)), (previous, next) {
      for (final mode in PlaceMode.values) {
        final typing = _nodeOf(mode).hasFocus && ref.read(placeSearchControllerProvider).query.isNotEmpty;
        if (!typing) _restoreText(mode);
      }
    });
    final recents = ref.watch(recentPlacesProvider).where((r) => r.mode == _focus).map((r) => r.place).toList();
    final showStart = search.query.isEmpty;
    final pickup = flow.pickup;
    final drop = flow.drop;
    final same = pickup != null && drop != null && samePlace(pickup, drop);
    final ready = tripPlacesReady(pickup, drop);
    final pickupLocating = pickup == null && (flow.isLoading || _locating);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        leading: IconButton(icon: const Icon(Icons.arrow_back_rounded), onPressed: _onBack),
        title: const Text(PlaceSearchStrings.plannerTitle),
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
            child: Material(
              color: palette.card,
              elevation: 2,
              borderRadius: BorderRadius.circular(16),
              child: Padding(
                padding: const EdgeInsets.fromLTRB(12, 8, 4, 8),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          _PlaceField(
                            key: const ValueKey('planner-pickup'),
                            fieldKey: const ValueKey('planner-pickup-field'),
                            controller: _pickupText,
                            focusNode: _pickupFocus,
                            focused: _focus == PlaceMode.pickup,
                            dotColor: AppColors.success,
                            hint: pickupLocating ? PlaceSearchStrings.locating : PlaceSearchStrings.pickupHint,
                            onChanged: _onTyping,
                            onClear: _clearTyping,
                          ),
                          Divider(height: 1, indent: 28, color: palette.border),
                          _PlaceField(
                            key: const ValueKey('planner-drop'),
                            fieldKey: const ValueKey('planner-drop-field'),
                            controller: _dropText,
                            focusNode: _dropFocus,
                            focused: _focus == PlaceMode.drop,
                            dotColor: AppColors.error,
                            hint: PlaceSearchStrings.dropHint,
                            onChanged: _onTyping,
                            onClear: _clearTyping,
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      key: const ValueKey('planner-swap'),
                      tooltip: PlaceSearchStrings.swap,
                      onPressed: pickup != null && drop != null ? _swap : null,
                      icon: Icon(Icons.swap_vert_rounded, color: palette.accent),
                    ),
                  ],
                ),
              ),
            ),
          ),
          if (search.status == PlaceSearchStatus.loading) const LinearProgressIndicator(minHeight: 2),
          Expanded(
            child: ListView(
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              children: [
                if (showStart) ...[
                  FavoriteChips(onSelected: _select, padding: const EdgeInsets.symmetric(horizontal: 16)),
                  if (_focus == PlaceMode.pickup)
                    ListTile(
                      key: const ValueKey('use-current-location'),
                      leading: _locating
                          ? const SizedBox(width: 24, height: 24, child: CircularProgressIndicator(strokeWidth: 2))
                          : Icon(Icons.my_location_rounded, color: palette.accent),
                      title: const Text(PlaceSearchStrings.useCurrentLocation),
                      onTap: _locating ? null : _useCurrentLocation,
                    ),
                  _ChooseOnMapTile(onTap: _chooseOnMap),
                  if (recents.isNotEmpty) ...[
                    _SectionLabel(PlaceSearchStrings.recents),
                    for (final place in recents)
                      _PlaceTile(
                        key: ValueKey('recent-${place.name}'),
                        place: place,
                        icon: Icons.history_rounded,
                        onTap: () => _select(place),
                      ),
                  ],
                ] else
                  ..._searchBody(search),
              ],
            ),
          ),
          SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (same)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 8),
                      child: Text(
                        PlaceSearchStrings.samePlace,
                        key: const ValueKey('planner-same-place'),
                        textAlign: TextAlign.center,
                        style: TextStyle(color: AppColors.error, fontWeight: FontWeight.w600),
                      ),
                    ),
                  FilledButton(
                    key: const ValueKey('planner-continue'),
                    onPressed: ready ? () => context.push(PlaceRoutes.vehicleSelect) : null,
                    style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(52)),
                    child: const Text(PlaceSearchStrings.continueLabel),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  void _onTyping(String value) {
    ref.read(placeSearchControllerProvider.notifier).onQueryChanged(value);
    setState(() {});
  }

  void _clearTyping() {
    _textOf(_focus).clear();
    _onTyping('');
  }

  List<Widget> _searchBody(PlaceSearchState search) {
    switch (search.status) {
      case PlaceSearchStatus.idle:
        return [const _Message(PlaceSearchStrings.typeMore)];
      case PlaceSearchStatus.error:
        return [
          const _Message(PlaceSearchStrings.searchFailed, key: ValueKey('search-error')),
          Center(
            child: TextButton.icon(
              onPressed: () => ref.read(placeSearchControllerProvider.notifier).retry(),
              icon: const Icon(Icons.refresh_rounded),
              label: const Text(PlaceSearchStrings.retry),
            ),
          ),
          _ChooseOnMapTile(onTap: _chooseOnMap),
        ];
      case PlaceSearchStatus.empty:
        return [
          const _Message(PlaceSearchStrings.noResults, key: ValueKey('search-empty')),
          _ChooseOnMapTile(onTap: _chooseOnMap),
        ];
      case PlaceSearchStatus.loading:
      case PlaceSearchStatus.results:
        return [
          for (final place in search.results)
            _PlaceTile(
              key: ValueKey('result-${place.name}-${place.point.latitude}'),
              place: place,
              icon: Icons.location_on_outlined,
              onTap: () => _select(place),
              onSave: () => showSaveFavoriteSheet(context, ref, place),
            ),
          if (search.status == PlaceSearchStatus.results) _ChooseOnMapTile(onTap: _chooseOnMap),
        ];
    }
  }
}

/// One row of the planner card: a coloured dot and a text field; the focused row is tinted.
class _PlaceField extends StatelessWidget {
  const _PlaceField({
    super.key,
    required this.fieldKey,
    required this.controller,
    required this.focusNode,
    required this.focused,
    required this.dotColor,
    required this.hint,
    required this.onChanged,
    required this.onClear,
  });

  final Key fieldKey;
  final TextEditingController controller;
  final FocusNode focusNode;
  final bool focused;
  final Color dotColor;
  final String hint;
  final ValueChanged<String> onChanged;
  final VoidCallback onClear;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      decoration: BoxDecoration(
        color: focused ? palette.backgroundSoft : null,
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        children: [
          const SizedBox(width: 8),
          Container(width: 10, height: 10, decoration: BoxDecoration(color: dotColor, shape: BoxShape.circle)),
          const SizedBox(width: 10),
          Expanded(
            child: TextField(
              key: fieldKey,
              controller: controller,
              focusNode: focusNode,
              textInputAction: TextInputAction.search,
              maxLines: 1,
              style: TextStyle(fontWeight: FontWeight.w600, color: palette.textPrimary),
              decoration: InputDecoration(
                hintText: hint,
                border: InputBorder.none,
                enabledBorder: InputBorder.none,
                focusedBorder: InputBorder.none,
                filled: false,
                isDense: true,
                contentPadding: const EdgeInsets.symmetric(vertical: 14),
                suffixIcon: focused && controller.text.isNotEmpty && focusNode.hasFocus
                    ? IconButton(
                        tooltip: PlaceSearchStrings.clear,
                        icon: const Icon(Icons.close_rounded, size: 18),
                        onPressed: onClear,
                      )
                    : null,
              ),
              onChanged: onChanged,
            ),
          ),
        ],
      ),
    );
  }
}

class _PlaceTile extends StatelessWidget {
  const _PlaceTile({super.key, required this.place, required this.icon, required this.onTap, this.onSave});

  final PlaceSuggestion place;
  final IconData icon;
  final VoidCallback onTap;
  final VoidCallback? onSave;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final secondary = place.label == place.name ? null : place.label;
    return ListTile(
      leading: Icon(icon, color: palette.textMuted),
      title: Text(place.name, maxLines: 1, overflow: TextOverflow.ellipsis),
      subtitle: secondary == null ? null : Text(secondary, maxLines: 2, overflow: TextOverflow.ellipsis),
      trailing: onSave == null
          ? null
          : IconButton(
              tooltip: PlaceSearchStrings.saveAsFavorite,
              icon: Icon(Icons.star_border_rounded, color: palette.textMuted),
              onPressed: onSave,
            ),
      onTap: onTap,
    );
  }
}

class _ChooseOnMapTile extends StatelessWidget {
  const _ChooseOnMapTile({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      key: const ValueKey('choose-on-map'),
      leading: Icon(Icons.map_rounded, color: context.palette.accent),
      title: const Text(PlaceSearchStrings.chooseOnMap),
      onTap: onTap,
    );
  }
}

class _SectionLabel extends StatelessWidget {
  const _SectionLabel(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
      child: Text(
        text.toUpperCase(),
        style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: context.palette.textMuted),
      ),
    );
  }
}

class _Message extends StatelessWidget {
  const _Message(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(24, 24, 24, 8),
      child: Text(text, textAlign: TextAlign.center, style: TextStyle(color: context.palette.textSecondary)),
    );
  }
}
