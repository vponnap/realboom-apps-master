import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/map/app_map.dart';
import '../../../../core/map/app_map_controller.dart';
import '../../../../core/map/map_provider.dart';
import '../../../../core/storage/saved_places_provider.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_profile_avatar.dart';
import '../../../auth/data/auth_repository.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../cab_booking/data/booking_repository.dart';
import '../../../cab_booking/data/device_location.dart';
import '../../../cab_booking/domain/map_models.dart';
import '../../../cab_booking/place_search_constants.dart';
import '../../../cab_booking/presentation/screens/place_search_screen.dart';
import '../../../cab_booking/presentation/widgets/favorite_places.dart';
import '../../../cab_booking/providers/booking_flow_provider.dart';
import '../../home_constants.dart';
import '../widgets/home_highlights_strip.dart';
import '../widgets/home_recent_drops.dart';

/// Home (contract 9.3): the map on top ([HomeLayout.mapFlex]) with a fixed "Pickup point" pin in its centre. The
/// pickup starts as the current location; dragging the map makes the point under the pin the pickup (named by reverse
/// geocoding when the map stops: "Locating…" meanwhile, never raw coordinates). The pickup pill at the map's bottom
/// edge opens the trip planner on the pickup. Below, a panel with "Where do you want to go?", the saved-place chips, the last 3
/// drop searches (with a favorite heart) and the highlights strip.
class HomeScreen extends ConsumerStatefulWidget {
  const HomeScreen({super.key, this.mapProvider, this.loadProfile = true});

  /// Overrides the build's map library. For tests.
  final MapProvider? mapProvider;

  /// False in tests: the profile name in the drawer comes from the customer service.
  final bool loadProfile;

  @override
  ConsumerState<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends ConsumerState<HomeScreen> {
  static const _distance = Distance();

  final _scaffoldKey = GlobalKey<ScaffoldState>();
  final _map = AppMapController();
  String _profileName = kHomeDefaultProfileName;
  String _profileImageUrl = '';
  bool _locating = false;

  /// Set while the point under the pin is being named.
  bool _resolvingPin = false;
  Timer? _pinSettle;
  int _pinGeneration = 0;

  @override
  void initState() {
    super.initState();
    Future.microtask(() {
      if (!mounted) return;
      // A new trip starts here: nothing of an earlier trip is shown as current (contract 9.14).
      ref.read(bookingFlowProvider.notifier).startNewTrip();
      ref.read(savedPlacesProvider.notifier).reload();
      if (ref.read(bookingFlowProvider).pickup == null) _locatePickup();
      if (widget.loadProfile) _loadProfile();
    });
  }

  @override
  void dispose() {
    _pinSettle?.cancel();
    super.dispose();
  }

  Future<void> _locatePickup() async {
    if (_locating) return;
    // A pin lookup still running would overwrite the GPS pickup.
    _pinSettle?.cancel();
    _pinGeneration++;
    setState(() {
      _locating = true;
      _resolvingPin = false;
    });
    await ref.read(bookingFlowProvider.notifier).useCurrentLocationAsPickup();
    if (!mounted) return;
    setState(() => _locating = false);
    final pickup = ref.read(bookingFlowProvider).pickup;
    if (pickup != null) _map.moveTo(pickup.point, BookingMapConfig.streetZoom);
  }

  /// The map stopped: the point under the pin becomes the pickup once it has settled (contract 9.4). Ignored until a
  /// pickup is known (the map still shows the country-wide start view) and when the map only re-centred on the pickup.
  void _onCameraIdle(LatLng center) {
    if (_locating) return;
    final pickup = ref.read(bookingFlowProvider).pickup;
    if (pickup == null) return;
    if (_distance.as(LengthUnit.Meter, pickup.point, center) <= HomeMapConfig.samePickupMeters) return;
    _pinSettle?.cancel();
    final generation = ++_pinGeneration;
    setState(() => _resolvingPin = true);
    _pinSettle = Timer(BookingMapConfig.pinSettle, () => _resolvePin(center, generation));
  }

  Future<void> _resolvePin(LatLng center, int generation) async {
    PlaceSuggestion place;
    try {
      place = await ref.read(bookingRepositoryProvider).reverseGeocode(center);
    } catch (_) {
      place = PlaceSuggestion(name: ChooseOnMapStrings.unknownPlace, label: nearLabel(center), point: center);
    }
    if (!mounted || generation != _pinGeneration) return;
    setState(() => _resolvingPin = false);
    // The pin's point is what gets booked, even when the provider snapped the name to a nearby feature.
    await ref
        .read(bookingFlowProvider.notifier)
        .setPickup(PlaceSuggestion(name: place.name, label: place.label, point: center));
  }

  Future<void> _loadProfile() async {
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (userId == null || userId.isEmpty) return;
    try {
      final profile = await ref.read(authRepositoryProvider).getUserProfile(userId);
      if (!mounted) return;
      final profileImage = profile['profileImage'];
      setState(() {
        final loadedName = profile['name']?.toString().trim() ?? '';
        if (loadedName.isNotEmpty) _profileName = loadedName;
        _profileImageUrl =
            profileImage is Map ? AppConfig.resolveBookingUrl(profileImage['filePath']?.toString() ?? '') : '';
      });
    } catch (_) {
      // The initial is still a valid fallback when profile loading fails.
    }
  }

  void _navigate(String route) {
    if (kHomeShellRoutes.contains(route)) {
      context.go(route);
    } else {
      context.push(route);
    }
  }

  Future<void> _logout() async {
    await ref.read(authStateProvider.notifier).logout();
    if (mounted) context.go('/login');
  }

  /// Opens the trip planner with [mode]'s field focused; both ends are always shown there (contract 9.3).
  void _openPlanner(PlaceMode mode) => context.push(PlaceRoutes.search(mode));

  /// A recent drop or favorite chosen on Home becomes the drop; the planner then shows both ends to confirm.
  void _planWithDrop(PlaceSuggestion place) {
    setTripPlace(ref, PlaceMode.drop, place);
    _openPlanner(PlaceMode.drop);
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final flow = ref.watch(bookingFlowProvider);
    ref.listen(bookingFlowProvider.select((s) => s.pickup?.point), (previous, next) {
      if (next != null && next != previous) _map.moveTo(next, BookingMapConfig.streetZoom);
    });
    final pickup = flow.pickup;
    final locating = _resolvingPin || (pickup == null && (_locating || flow.isLoading));
    final pickupText = locating
        ? HomeBookingStrings.locating
        : pickup?.name ?? (flow.error != null ? HomeBookingStrings.locationOff : HomeBookingStrings.pickupPlaceholder);

    return Scaffold(
      key: _scaffoldKey,
      backgroundColor: palette.background,
      drawer: _RiderDrawer(
        items: kHomeMenuItems,
        profileName: _profileName,
        profileImageUrl: _profileImageUrl,
        onNavigate: _navigate,
        onLogout: _logout,
      ),
      // Map on top, booking panel below (HomeLayout), so the map is always fully visible.
      body: Column(
        children: [
          Expanded(
            flex: HomeLayout.mapFlex,
            child: Stack(
              children: [
                Positioned.fill(
                  child: AppMap(
                    initialCenter:
                        pickup?.point ?? const LatLng(BookingMapConfig.defaultLat, BookingMapConfig.defaultLng),
                    initialZoom: pickup == null ? BookingMapConfig.defaultZoom : BookingMapConfig.streetZoom,
                    controller: _map,
                    provider: widget.mapProvider,
                    onCameraIdle: _onCameraIdle,
                  ),
                ),
                const IgnorePointer(child: Center(child: _PickupPin())),
                Positioned(
                  top: MediaQuery.paddingOf(context).top + HomeLayout.topButtonsInset,
                  left: HomeLayout.sideInset,
                  right: HomeLayout.sideInset,
                  child: Row(
                    children: [
                      Material(
                        color: palette.card,
                        shape: const CircleBorder(),
                        elevation: 3,
                        child: InkWell(
                          customBorder: const CircleBorder(),
                          onTap: () => _scaffoldKey.currentState?.openDrawer(),
                          child: Padding(
                            padding: const EdgeInsets.all(4),
                            child: Tooltip(
                              message: HomeBookingStrings.menu,
                              child: AppProfileAvatar(
                                name: _profileName,
                                imageUrl: _profileImageUrl,
                                radius: 20,
                                backgroundColor: MainShellColors.accentSoft,
                                foregroundColor: MainShellColors.primaryDark,
                                fontSize: 16,
                              ),
                            ),
                          ),
                        ),
                      ),
                      const Spacer(),
                      Material(
                        color: palette.card,
                        shape: const CircleBorder(),
                        elevation: 3,
                        child: IconButton(
                          tooltip: HomeBookingStrings.notifications,
                          onPressed: () => context.push('/notifications'),
                          icon: Icon(Icons.notifications_active_rounded, color: palette.accent),
                        ),
                      ),
                    ],
                  ),
                ),
                Positioned(
                  right: HomeLayout.sideInset,
                  bottom: HomeLayout.myLocationBottom,
                  child: FloatingActionButton.small(
                    heroTag: 'home-my-location',
                    tooltip: HomeBookingStrings.myLocation,
                    backgroundColor: palette.card,
                    onPressed: _locating ? null : _locatePickup,
                    child: Icon(Icons.my_location_rounded, color: palette.accent),
                  ),
                ),
                Positioned(
                  left: HomeLayout.sideInset,
                  right: HomeLayout.sideInset,
                  bottom: HomeLayout.pillBottom,
                  child: Center(
                    child: _PickupPill(
                      text: pickupText,
                      onTap: () => _openPlanner(PlaceMode.pickup),
                    ),
                  ),
                ),
              ],
            ),
          ),
          Expanded(
            flex: HomeLayout.panelFlex,
            child: _BookingPanel(
              onWhereToTap: () => _openPlanner(PlaceMode.drop),
              onPlaceSelected: _planWithDrop,
              onOpenRoute: _navigate,
            ),
          ),
        ],
      ),
    );
  }
}

/// The fixed centre pin with its "Pickup point" label; lifted so the pin's tip is exactly on the map centre.
class _PickupPin extends StatelessWidget {
  const _PickupPin();

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Padding(
      padding: const EdgeInsets.only(bottom: HomeLayout.pinLift),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            height: HomeLayout.pinLabelHeight,
            padding: const EdgeInsets.symmetric(horizontal: 10),
            alignment: Alignment.center,
            decoration: BoxDecoration(
              color: palette.textPrimary,
              borderRadius: BorderRadius.circular(HomeLayout.pinLabelHeight / 2),
            ),
            child: Text(
              HomeStrings.pickupPoint,
              style: TextStyle(color: palette.card, fontSize: 12, fontWeight: FontWeight.w700),
            ),
          ),
          const SizedBox(height: HomeLayout.pinLabelGap),
          Icon(Icons.location_on_rounded,
              key: const ValueKey('home-center-pin'), size: HomeLayout.pinSize, color: AppColors.success),
        ],
      ),
    );
  }
}

/// The pickup address at the map's bottom edge: green dot + one line; opens the pickup search.
class _PickupPill extends StatelessWidget {
  const _PickupPill({required this.text, required this.onTap});

  final String text;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: palette.card,
      elevation: 4,
      shape: const StadiumBorder(),
      child: InkWell(
        key: const ValueKey('home-pickup'),
        customBorder: const StadiumBorder(),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 10,
                height: 10,
                decoration: BoxDecoration(color: AppColors.success, shape: BoxShape.circle),
              ),
              const SizedBox(width: 10),
              Flexible(
                child: Text(
                  text,
                  key: const ValueKey('home-pickup-text'),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: palette.textPrimary),
                ),
              ),
              const SizedBox(width: 6),
              Icon(Icons.chevron_right_rounded, size: 18, color: palette.textMuted),
            ],
          ),
        ),
      ),
    );
  }
}

class _BookingPanel extends StatelessWidget {
  const _BookingPanel({required this.onWhereToTap, required this.onPlaceSelected, required this.onOpenRoute});

  final VoidCallback onWhereToTap;
  final ValueChanged<PlaceSuggestion> onPlaceSelected;
  final ValueChanged<String> onOpenRoute;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: const BorderRadius.vertical(top: Radius.circular(HomeLayout.panelRadius)),
        boxShadow: [
          BoxShadow(color: AppColors.black.withValues(alpha: 0.12), blurRadius: 24, offset: const Offset(0, -4)),
        ],
      ),
      // The panel scrolls when its content is taller than the space under the map.
      child: SingleChildScrollView(
        padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + MediaQuery.paddingOf(context).bottom),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Material(
              color: palette.backgroundSoft,
              borderRadius: BorderRadius.circular(16),
              child: InkWell(
                key: const ValueKey('home-where-to'),
                onTap: onWhereToTap,
                borderRadius: BorderRadius.circular(16),
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
                  child: Row(
                    children: [
                      Icon(Icons.search_rounded, color: palette.primary),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Text(
                          HomeStrings.whereToGo,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800, color: palette.textPrimary),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
            const SizedBox(height: 12),
            FavoriteChips(onSelected: onPlaceSelected),
            const SizedBox(height: 4),
            HomeRecentDrops(onSelected: onPlaceSelected),
            const SizedBox(height: 12),
            HomeHighlightsStrip(onOpen: onOpenRoute),
          ],
        ),
      ),
    );
  }
}

class _RiderDrawer extends StatelessWidget {
  const _RiderDrawer({
    required this.items,
    required this.profileName,
    required this.profileImageUrl,
    required this.onNavigate,
    required this.onLogout,
  });

  final List<HomeMenuItem> items;
  final String profileName;
  final String profileImageUrl;
  final ValueChanged<String> onNavigate;
  final VoidCallback onLogout;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final groupedItems = <String, List<HomeMenuItem>>{};
    for (final item in items) {
      groupedItems.putIfAbsent(item.section, () => []).add(item);
    }

    return Drawer(
      backgroundColor: palette.card,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.horizontal(right: Radius.circular(26)),
      ),
      child: SafeArea(
        child: Column(
          children: [
            ColoredBox(
              color: MainShellColors.primary,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(20, 18, 12, 18),
                child: Row(
                  children: [
                    AppProfileAvatar(
                      name: profileName,
                      imageUrl: profileImageUrl,
                      radius: 25,
                      backgroundColor: MainShellColors.accentSoft,
                      foregroundColor: MainShellColors.primaryDark,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            profileName,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(
                              color: MainShellColors.onPrimary,
                              fontSize: 16,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const Text(
                            HomeStrings.viewProfile,
                            style: TextStyle(
                              color: Color(0xBFFFFFFF),
                              fontSize: 12,
                            ),
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      onPressed: () => Navigator.pop(context),
                      color: MainShellColors.onPrimary,
                      icon: const Icon(Icons.close_rounded),
                    ),
                  ],
                ),
              ),
            ),
            const Divider(height: 1),
            Expanded(
              child: ListView(
                padding: const EdgeInsets.symmetric(vertical: 10),
                children: [
                  for (final group in groupedItems.entries) ...[
                    Padding(
                      padding: const EdgeInsets.fromLTRB(24, 16, 24, 6),
                      child: Text(
                        group.key.toUpperCase(),
                        style: TextStyle(
                          color: AppColors.gray600,
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 1.1,
                        ),
                      ),
                    ),
                    for (final item in group.value)
                      Material(
                        color: palette.card,
                        child: ListTile(
                          onTap: () {
                            Navigator.of(context).pop();
                            onNavigate(item.route);
                          },
                          minTileHeight: 52,
                          leading: Container(
                            width: 38,
                            height: 38,
                            decoration: BoxDecoration(
                              color: MainShellColors.accentSoft,
                              borderRadius: BorderRadius.circular(11),
                            ),
                            child: Icon(
                              item.icon,
                              color: item.route == '/delete-account' ? MainShellColors.danger : MainShellColors.primary,
                              size: 21,
                            ),
                          ),
                          title: Text(
                            item.label,
                            style: TextStyle(
                              fontWeight: FontWeight.w600,
                              color: item.route == '/delete-account' ? MainShellColors.danger : palette.textPrimary,
                            ),
                          ),
                          trailing: Icon(Icons.chevron_right_rounded, size: 20),
                        ),
                      ),
                  ],
                ],
              ),
            ),
            const Divider(height: 1),
            Material(
              color: palette.card,
              child: ListTile(
                onTap: () {
                  Navigator.of(context).pop();
                  onLogout();
                },
                contentPadding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
                leading: const Icon(
                  Icons.logout_rounded,
                  color: MainShellColors.danger,
                ),
                title: const Text(
                  HomeStrings.logout,
                  style: TextStyle(
                    color: MainShellColors.danger,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
