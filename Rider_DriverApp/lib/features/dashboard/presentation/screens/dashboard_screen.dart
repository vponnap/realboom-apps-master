import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import 'package:go_router/go_router.dart';
import 'package:latlong2/latlong.dart';

import '../../../../core/map/app_map.dart';
import '../../../../core/map/map_models.dart';
import '../../../../core/models/money.dart';
import '../../../../core/notifications/in_app_notification_store.dart';
import '../../../../core/permissions/background_tracking_permissions_provider.dart';
import '../../../../core/socket/driver_socket_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../../core/constants/app_constants.dart';
import '../../../trips/domain/booking_details.dart';
import '../../../trips/presentation/widgets/cash_pending_card.dart';
import '../../../demand/presentation/widgets/drive_here_card.dart';
import '../../../demand/providers/drive_here_provider.dart';
import '../../../subscription/presentation/widgets/go_online_refusal_banner.dart';
import '../../../subscription/subscription_constants.dart';
import '../../data/dashboard_repository.dart';
import '../../providers/dashboard_provider.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

class DashboardScreen extends ConsumerStatefulWidget {
  const DashboardScreen({super.key});

  @override
  ConsumerState<DashboardScreen> createState() => _DashboardScreenState();
}

class _DashboardScreenState extends ConsumerState<DashboardScreen> {
  bool _showBanner = true;
  final _heroController = PageController();
  int _heroIndex = 0;
  Timer? _autoRotateTimer;

  // ── Live position (replaces the static hero background with a real map,
  // matching the map-first home screen pattern Uber/Ola/Rapido use) ────────
  final AppMapController _mapController = AppMapController();
  StreamSubscription<Position>? _positionSub;
  LatLng? _driverPoint;
  bool _mapReady = false;
  String? _locationError;
  // Tracks whether the first successful load has landed, so the loading
  // skeleton only shows before any data exists — not on top of stale data
  // during a pull-to-refresh (which already has its own spinner).
  bool _hasLoadedOnce = false;

  // Hero slide count must match `_heroSlides` below — used by the auto-rotate
  // timer, which runs outside build() and has no theme-aware palette to read.
  static const _heroSlideCount = 4;

  // Built from the live palette on every build so decorative tint colors
  // follow theme/style switches instead of freezing at first evaluation.
  List<_HeroSlide> _buildHeroSlides(AppPalette p) => <_HeroSlide>[
        _HeroSlide(
          tag: 'IRCTC Verified',
          title: 'Drive Smart,\nEarn Together',
          quadrant: Alignment.topLeft,
          tintColor: p.primaryDark,
        ),
        _HeroSlide(
          tag: 'Live Requests',
          title: 'New Rides\nWaiting for You',
          quadrant: Alignment.topRight,
          tintColor: p.secondary,
        ),
        _HeroSlide(
          tag: 'Daily Payouts',
          title: 'Track Every\nRupee You Earn',
          quadrant: Alignment.bottomLeft,
          tintColor: p.requestOrange,
        ),
        _HeroSlide(
          tag: '24/7 Support',
          title: "We've Got You\nCovered, Always",
          quadrant: Alignment.bottomRight,
          tintColor: p.supportPurple,
        ),
      ];

  List<_QuickItem> _buildQuickItems(AppPalette p) => <_QuickItem>[
        _QuickItem(
          icon: Icons.assignment_rounded,
          label: 'Ride Requests',
          subtitle: 'View & accept',
          route: '/ride-requests',
          color: p.accent,
        ),
        _QuickItem(
          icon: Icons.bar_chart_rounded,
          label: 'Earnings',
          subtitle: 'Daily reports',
          route: '/detail/earnings',
          color: p.statusGreen,
        ),
        _QuickItem(
          icon: Icons.route_rounded,
          label: 'My Trips',
          subtitle: 'Trip history',
          route: '/my-rides',
          color: p.supportPurple,
        ),
        _QuickItem(
          icon: Icons.account_balance_wallet_rounded,
          label: 'Wallet',
          subtitle: 'Balance & payouts',
          route: '/detail/wallet',
          color: p.accentBlue,
        ),
        _QuickItem(
          icon: Icons.star_rounded,
          label: 'Performance',
          subtitle: 'Rating & feedback',
          route: '/detail/performance',
          color: p.ratingGold,
        ),
      ];

  @override
  void dispose() {
    _autoRotateTimer?.cancel();
    _heroController.dispose();
    _positionSub?.cancel();
    super.dispose();
  }

  @override
  void initState() {
    super.initState();
    Future.microtask(() => ref.read(dashboardProvider.notifier).load());
    Future.microtask(() => ref.read(drivePromptProvider.notifier).check());
    _autoRotateTimer = Timer.periodic(const Duration(seconds: 4), (_) {
      if (!mounted) return;
      final next = (_heroIndex + 1) % _heroSlideCount;
      _heroController.animateToPage(
        next,
        duration: const Duration(milliseconds: 500),
        curve: Curves.easeInOut,
      );
    });
    _startLocationTracking();
  }

  Future<void> _startLocationTracking() async {
    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied || permission == LocationPermission.deniedForever) {
      if (mounted) setState(() => _locationError = 'Enable location to see yourself on the map.');
      return;
    }
    try {
      final current = await Geolocator.getCurrentPosition();
      _publishPosition(current, recenter: true);
    } catch (_) {
      // Fall through to the stream below — a single fix can fail transiently.
    }
    _positionSub = Geolocator.getPositionStream(
      locationSettings: const LocationSettings(accuracy: LocationAccuracy.high, distanceFilter: 15),
    ).listen((position) => _publishPosition(position, recenter: _driverPoint == null));
  }

  void _publishPosition(Position position, {bool recenter = false}) {
    if (!mounted) return;
    final point = LatLng(position.latitude, position.longitude);
    setState(() {
      _driverPoint = point;
      _locationError = null;
    });
    if (recenter && _mapReady) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted && _mapReady) _mapController.moveTo(point, 15.5);
      });
    }
  }

  void _recenter() {
    final point = _driverPoint;
    if (point == null || !_mapReady) return;
    _mapController.moveTo(point, 15.5);
  }

  @override
  Widget build(BuildContext context) {
    final auth = ref.watch(authStateProvider);
    final dashboard = ref.watch(dashboardProvider);
    final requests = ref.watch(driverSocketProvider).requests;
    final notifications = ref.watch(inAppNotificationsProvider);
    final data = dashboard.data;
    final p = context.palette;
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final heroSlides = _buildHeroSlides(p);
    final quickItems = _buildQuickItems(p);
    if (!dashboard.isLoading) _hasLoadedOnce = true;
    final showInitialSkeleton = dashboard.isLoading && !_hasLoadedOnce;

    final driverName = auth.user?.name?.trim();
    final displayName =
        driverName?.isNotEmpty == true ? driverName! : 'Driver Partner';
    final initials = displayName
        .split(' ')
        .where((part) => part.trim().isNotEmpty)
        .take(2)
        .map((part) => part[0].toUpperCase())
        .join();

    final notifCount = notifications.length + requests.length;
    final statusBarH = MediaQuery.of(context).padding.top;
    final screenH = MediaQuery.of(context).size.height;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: isDark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark,
      child: Scaffold(
        backgroundColor: p.background,
        body: SizedBox.expand(
          child: Stack(
            children: [
            // ── Live map + hero carousel overlay (behind) ─────────────────
            SizedBox(
              height: screenH * 0.46,
              child: Stack(
                fit: StackFit.expand,
                children: [
                  // Real, live map — driver's actual position, not a static
                  // hero image. The carousel content (tag/title/dots) floats
                  // on top of it, same as the map-first pattern in Uber/Ola.
                  AppMap(
                    controller: _mapController,
                    initialCenter: _driverPoint ?? const LatLng(20.5937, 78.9629),
                    initialZoom: _driverPoint != null ? 15.5 : 4.2,
                    interaction: AppMapInteraction.panZoom,
                    onMapReady: () => setState(() => _mapReady = true),
                    markers: [
                      if (_driverPoint != null)
                        AppMapMarker(
                          id: 'driver',
                          point: _driverPoint!,
                          color: p.primary,
                          size: 54,
                          child: _PulsingDriverDot(color: p.primary),
                        ),
                    ],
                  ),
                  // Slides — carousel content over the live map, background
                  // now transparent so the map shows through everywhere.
                  PageView.builder(
                    controller: _heroController,
                    itemCount: heroSlides.length,
                    onPageChanged: (i) => setState(() => _heroIndex = i),
                    itemBuilder: (context, index) =>
                        _HeroSlideWidget(slide: heroSlides[index]),
                  ),
                  if (_locationError != null)
                    Positioned(
                      top: statusBarH + 66,
                      left: 16,
                      right: 16,
                      child: _MapNotice(text: _locationError!),
                    ),
                  Positioned(
                    right: 16,
                    bottom: screenH * 0.13 + 26,
                    child: _RecenterButton(onTap: _recenter),
                  ),
                  // Top scrim (status bar area)
                  Positioned(
                    top: 0, left: 0, right: 0,
                    height: statusBarH + 80,
                    child: Container(
                      decoration: const BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topCenter,
                          end: Alignment.bottomCenter,
                          colors: [Color(0xBB000000), Colors.transparent],
                        ),
                      ),
                    ),
                  ),
                  // Profile avatar — top-left
                  Positioned(
                    top: statusBarH + 14,
                    left: 16,
                    child: GestureDetector(
                      onTap: () => context.push('/profile'),
                      child: Container(
                        width: 46,
                        height: 46,
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          color: Colors.white.withValues(alpha: 0.20),
                          border: Border.all(color: Colors.white, width: 2),
                        ),
                        alignment: Alignment.center,
                        child: Text(
                          initials.isEmpty ? 'RD' : initials,
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 16,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                      ),
                    ),
                  ),
                  // Slide title — centred, under status bar
                  Positioned(
                    top: statusBarH + 16,
                    left: 74,
                    right: 74,
                    child: AnimatedSwitcher(
                      duration: const Duration(milliseconds: 300),
                      child: Text(
                        key: ValueKey(_heroIndex),
                        heroSlides[_heroIndex].title,
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 18,
                          fontWeight: FontWeight.w900,
                          height: 1.22,
                          shadows: [
                            Shadow(blurRadius: 14, color: Colors.black54),
                          ],
                        ),
                      ),
                    ),
                  ),
                  // Notification bell — top-right
                  Positioned(
                    top: statusBarH + 14,
                    right: 16,
                    child: GestureDetector(
                      onTap: () =>
                          context.push('/detail/notifications'),
                      child: Stack(
                        clipBehavior: Clip.none,
                        children: [
                          Container(
                            width: 46,
                            height: 46,
                            decoration: BoxDecoration(
                              shape: BoxShape.circle,
                              color:
                                  Colors.white.withValues(alpha: 0.20),
                              border: Border.all(
                                color:
                                    Colors.white.withValues(alpha: 0.5),
                              ),
                            ),
                            child: const Icon(
                              Icons.notifications_rounded,
                              color: Colors.white,
                              size: 22,
                            ),
                          ),
                          if (notifCount > 0)
                            Positioned(
                              top: -2,
                              right: -2,
                              child: Container(
                                width: 18,
                                height: 18,
                                decoration: BoxDecoration(
                                  color: AppColors.requestOrange,
                                  shape: BoxShape.circle,
                                ),
                                alignment: Alignment.center,
                                child: Text(
                                  notifCount > 9 ? '9+' : '$notifCount',
                                  style: const TextStyle(
                                    color: Colors.white,
                                    fontSize: 9,
                                    fontWeight: FontWeight.w900,
                                  ),
                                ),
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                  // Page dots — above the content panel
                  Positioned(
                    bottom: screenH * 0.13,
                    left: 0,
                    right: 0,
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: List.generate(
                        heroSlides.length,
                        (i) => AnimatedContainer(
                          duration: const Duration(milliseconds: 250),
                          width: i == _heroIndex ? 22 : 6,
                          height: 6,
                          margin: const EdgeInsets.symmetric(horizontal: 3),
                          decoration: BoxDecoration(
                            color: i == _heroIndex
                                ? Colors.white
                                : Colors.white.withValues(alpha: 0.38),
                            borderRadius: BorderRadius.circular(3),
                          ),
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),

            // ── Scrollable content panel (overlaps hero) ─────────────────
            Positioned.fill(
              top: screenH * 0.33,
              child: Container(
                decoration: BoxDecoration(
                  color: p.background,
                  borderRadius:
                      const BorderRadius.vertical(top: Radius.circular(28)),
                  boxShadow: [
                    BoxShadow(
                      color: Colors.black.withValues(alpha: 0.14),
                      blurRadius: 20,
                      offset: const Offset(0, -4),
                    ),
                  ],
                ),
                child: ClipRRect(
                  borderRadius:
                      const BorderRadius.vertical(top: Radius.circular(28)),
                  child: RefreshIndicator(
                    onRefresh: () =>
                        ref.read(dashboardProvider.notifier).load(),
                    child: SingleChildScrollView(
                      physics: const AlwaysScrollableScrollPhysics(),
                      // DriverShell's outer Scaffold already reserves space
                      // above its bottomNavigationBar for this body.
                      padding: const EdgeInsets.only(bottom: 24),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          // Drag handle
                          Center(
                            child: Container(
                              width: 36,
                              height: 4,
                              margin: const EdgeInsets.symmetric(vertical: 12),
                              decoration: BoxDecoration(
                                color: p.border,
                                borderRadius: BorderRadius.circular(2),
                              ),
                            ),
                          ),
                          // Online / offline toggle
                          Padding(
                            padding: const EdgeInsets.fromLTRB(16, 0, 16, 0),
                            child: _StatusPanel(
                              isOnline: data.isOnline,
                              requestCount: requests.length,
                              onToggle: () async {
                                if (data.isOnline) {
                                  ref.read(dashboardProvider.notifier).toggleOnline();
                                  return;
                                }
                                // Location is all going online needs. With it already allowed the driver goes online at
                                // once; the setup screen (where the overlay and battery options are offered as optional)
                                // only opens when location still has to be allowed.
                                if (await hasTrackingLocationPermission()) {
                                  ref.read(dashboardProvider.notifier).toggleOnline();
                                } else if (context.mounted) {
                                  context.push('/enable-background-tracking');
                                }
                              },
                              onViewRequests: () =>
                                  context.push('/ride-requests'),
                            ),
                          ),

                      if (dashboard.error != null)
                        Padding(
                          padding:
                              const EdgeInsets.fromLTRB(16, 12, 16, 0),
                          child: AppErrorBanner(message: dashboard.error!),
                        ),

                      if (dashboard.subscriptionRefusal != null)
                        Padding(
                          padding:
                              const EdgeInsets.fromLTRB(16, 12, 16, 0),
                          child: GoOnlineRefusalBanner(
                            refusal: dashboard.subscriptionRefusal!,
                            onOpenSubscription: () {
                              ref.read(dashboardProvider.notifier).clearSubscriptionRefusal();
                              context.push(SubscriptionRoutes.mySubscription);
                            },
                            onRetry: () => ref.read(dashboardProvider.notifier).toggleOnline(),
                          ),
                        ),

                      if (_showBanner)
                        Padding(
                          padding:
                              const EdgeInsets.fromLTRB(16, 12, 16, 0),
                          child: _AlertBanner(
                            icon: Icons.gps_fixed_rounded,
                            title: 'GPS Required',
                            body:
                                'Enable location access to receive nearby ride requests from passengers.',
                            color: AppColors.secondary,
                            onDismiss: () =>
                                setState(() => _showBanner = false),
                          ),
                        ),

                      // "Want to drive here?" when the driver is in a place no franchise runs rides in.
                      const DriveHereCard(),

                      if (showInitialSkeleton)
                        const Padding(
                          padding: EdgeInsets.fromLTRB(16, 16, 16, 0),
                          child: Column(
                            children: [
                              SkeletonCard(height: 96),
                              SizedBox(height: 12),
                              SkeletonCard(height: 96),
                            ],
                          ),
                        ),

                      // Quick access heading
                      Padding(
                        padding:
                            const EdgeInsets.fromLTRB(16, 22, 16, 4),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Quick access',
                              style: TextStyle(
                                color: p.textPrimary,
                                fontSize: 20,
                                fontWeight: FontWeight.w900,
                              ),
                            ),
                            const SizedBox(height: 3),
                            Text(
                              'Your most-used rider services',
                              style: TextStyle(
                                color: p.textSecondary,
                                fontSize: 13,
                                fontWeight: FontWeight.w500,
                              ),
                            ),
                          ],
                        ),
                      ),

                      // Quick access grid
                      Padding(
                        padding:
                            const EdgeInsets.fromLTRB(16, 12, 16, 0),
                        child: GridView.builder(
                          shrinkWrap: true,
                          physics:
                              const NeverScrollableScrollPhysics(),
                          gridDelegate:
                              const SliverGridDelegateWithFixedCrossAxisCount(
                            crossAxisCount: 2,
                            crossAxisSpacing: 12,
                            mainAxisSpacing: 12,
                            childAspectRatio: 2.3,
                          ),
                          itemCount: quickItems.length,
                          itemBuilder: (context, index) {
                            final item = quickItems[index];
                            final badge =
                                item.route == '/ride-requests'
                                    ? requests.length
                                    : 0;
                            return _QuickCard(
                              item: item,
                              badge: badge,
                              onTap: () => context.push(item.route),
                            );
                          },
                        ),
                      ),

                      // Active ride
                      if (auth.driverId != null) ...[
                        const SizedBox(height: 16),
                        Padding(
                          padding: const EdgeInsets.symmetric(
                              horizontal: 16),
                          child: _ActiveRideBanner(
                              driverId: auth.driverId!),
                        ),
                      ],

                      // Earnings banner
                      Padding(
                        padding:
                            const EdgeInsets.fromLTRB(16, 14, 16, 0),
                        child: _EarningsBanner(
                          daily: data.earnings.daily,
                          weekly: data.earnings.weekly,
                          monthly: data.earnings.monthly,
                          onTap: () =>
                              context.push('/detail/earnings'),
                        ),
                      ),

                      // Today's stats
                      Padding(
                        padding:
                            const EdgeInsets.fromLTRB(16, 12, 16, 0),
                        child: _TodaysStatRow(
                          trips: data.todayTrips,
                          hours: data.onlineHours,
                          requestCount: requests.length,
                          onViewRequests: () =>
                              context.push('/ride-requests'),
                        ),
                      ),

                      // Recent activity
                      if (auth.driverId != null) ...[
                        Padding(
                          padding: const EdgeInsets.fromLTRB(
                              16, 22, 16, 10),
                          child: _SectionHeader(
                            title: 'Recent Activity',
                            action: 'See all',
                            onAction: () =>
                                context.push('/my-rides'),
                          ),
                        ),
                        Padding(
                          padding: const EdgeInsets.symmetric(
                              horizontal: 16),
                          child: _RecentRidesSection(
                              driverId: auth.driverId!),
                        ),
                      ],

                      // Performance strip
                      Padding(
                        padding:
                            const EdgeInsets.fromLTRB(16, 14, 16, 0),
                        child: _PerformanceStrip(
                          rating: data.performance.averageRating,
                          feedbackCount:
                              data.performance.feedbackCount,
                          missedRides:
                              data.performance.missedRides,
                          declinedRides:
                              data.performance.declinedRides,
                          onTap: () =>
                              context.push('/detail/performance'),
                        ),
                      ),

                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Hero slide widget — carousel copy overlaid on the live map behind it
// ─────────────────────────────────────────────────────────────────────────────

class _HeroSlideWidget extends StatelessWidget {
  const _HeroSlideWidget({required this.slide});
  final _HeroSlide slide;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Stack(
      fit: StackFit.expand,
      children: [
        // Brand-tinted scrim so the live map stays visible but the white
        // carousel text remains readable against it — no background image
        // anymore, the map underneath IS the background.
        IgnorePointer(
          child: DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [
                  slide.tintColor.withValues(alpha: 0.30),
                  slide.tintColor.withValues(alpha: 0.12),
                  slide.tintColor.withValues(alpha: 0.34),
                ],
              ),
            ),
          ),
        ),
        // Tag chip — bottom-left
            Positioned(
              bottom: 96,
              left: 16,
              child: Container(
                padding: const EdgeInsets.symmetric(
                    horizontal: 10, vertical: 5),
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.18),
                  borderRadius: BorderRadius.circular(20),
                  border: Border.all(
                      color: Colors.white.withValues(alpha: 0.32)),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Container(
                      width: 6,
                      height: 6,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: p.primary,
                      ),
                    ),
                    const SizedBox(width: 5),
                    Text(
                      slide.tag,
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 11,
                        fontWeight: FontWeight.w700,
                        letterSpacing: 0.3,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Live-map support widgets — driver dot, recenter button, permission notice
// ─────────────────────────────────────────────────────────────────────────────

class _PulsingDriverDot extends StatefulWidget {
  const _PulsingDriverDot({required this.color});
  final Color color;

  @override
  State<_PulsingDriverDot> createState() => _PulsingDriverDotState();
}

class _PulsingDriverDotState extends State<_PulsingDriverDot> with SingleTickerProviderStateMixin {
  late final AnimationController _controller =
      AnimationController(vsync: this, duration: const Duration(milliseconds: 1600))..repeat();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: _controller,
      builder: (context, _) {
        final t = _controller.value;
        return Stack(
          alignment: Alignment.center,
          children: [
            Opacity(
              opacity: (1 - t).clamp(0, 1),
              child: Container(
                width: 54 * (0.4 + t),
                height: 54 * (0.4 + t),
                decoration: BoxDecoration(shape: BoxShape.circle, color: widget.color.withValues(alpha: 0.25)),
              ),
            ),
            Container(
              width: 18,
              height: 18,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: widget.color,
                border: Border.all(color: Colors.white, width: 3),
                boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.25), blurRadius: 6)],
              ),
            ),
          ],
        );
      },
    );
  }
}

class _RecenterButton extends StatelessWidget {
  const _RecenterButton({required this.onTap});
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        width: 40,
        height: 40,
        decoration: BoxDecoration(
          shape: BoxShape.circle,
          color: Colors.white,
          boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.2), blurRadius: 8)],
        ),
        child: Icon(Icons.my_location_rounded, color: context.palette.primary, size: 20),
      ),
    );
  }
}

class _MapNotice extends StatelessWidget {
  const _MapNotice({required this.text});
  final String text;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      decoration: BoxDecoration(
        color: Colors.black.withValues(alpha: 0.55),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.location_off_rounded, color: Colors.white, size: 14),
          const SizedBox(width: 6),
          Flexible(
            child: Text(
              text,
              style: const TextStyle(color: Colors.white, fontSize: 11, fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Quick access card
// ─────────────────────────────────────────────────────────────────────────────

class _QuickCard extends StatelessWidget {
  const _QuickCard({
    required this.item,
    required this.badge,
    required this.onTap,
  });

  final _QuickItem item;
  final int badge;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
        decoration: BoxDecoration(
          color: p.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: p.border),
        ),
        child: Row(
          children: [
            Container(
              width: 42,
              height: 42,
              decoration: BoxDecoration(
                color: item.color.withValues(alpha: 0.15),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Icon(item.icon, color: item.color, size: 20),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(
                    item.label,
                    style: TextStyle(
                      color: p.textPrimary,
                      fontSize: 13,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  Text(
                    item.subtitle,
                    style: TextStyle(
                      color: p.textSecondary,
                      fontSize: 11,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                ],
              ),
            ),
            if (badge > 0)
              Container(
                padding: const EdgeInsets.symmetric(
                    horizontal: 7, vertical: 3),
                decoration: BoxDecoration(
                  color: item.color,
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Text(
                  badge > 9 ? '9+' : '$badge',
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 10,
                    fontWeight: FontWeight.w900,
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Status Panel (Online / Offline toggle)
// ─────────────────────────────────────────────────────────────────────────────

class _StatusPanel extends StatelessWidget {
  const _StatusPanel({
    required this.isOnline,
    required this.requestCount,
    required this.onToggle,
    required this.onViewRequests,
  });

  final bool isOnline;
  final int requestCount;
  final VoidCallback onToggle;
  final VoidCallback onViewRequests;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [context.palette.primaryDark, context.palette.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(AppRadius.cardLg),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.14),
                  borderRadius: BorderRadius.circular(AppRadius.md),
                ),
                child: Icon(
                  isOnline
                      ? Icons.wifi_tethering_rounded
                      : Icons.power_settings_new_rounded,
                  color: Colors.white,
                  size: 22,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      isOnline ? 'Ready for Trips' : 'You are Offline',
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 18,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      isOnline
                          ? '$requestCount request${requestCount == 1 ? '' : 's'} waiting'
                          : 'Go online to receive ride requests',
                      style: TextStyle(
                        color: Colors.white.withValues(alpha: 0.75),
                        fontSize: 12,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ],
                ),
              ),
              GestureDetector(
                behavior: HitTestBehavior.opaque,
                onTap: onToggle,
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: AnimatedContainer(
                  duration: const Duration(milliseconds: 250),
                  width: 54,
                  height: 30,
                  decoration: BoxDecoration(
                    color: isOnline
                        ? AppColors.statusGreen
                        : Colors.white.withValues(alpha: 0.20),
                    borderRadius: BorderRadius.circular(AppRadius.cardMd),
                  ),
                  padding: const EdgeInsets.all(3),
                  alignment: isOnline
                      ? Alignment.centerRight
                      : Alignment.centerLeft,
                  child: Container(
                    width: 24,
                    height: 24,
                    decoration: const BoxDecoration(
                      color: Colors.white,
                      shape: BoxShape.circle,
                    ),
                  ),
                ),
                ),
              ),
            ],
          ),
          if (isOnline && requestCount > 0) ...[
            const SizedBox(height: 12),
            GestureDetector(
              onTap: onViewRequests,
              child: Container(
                padding: const EdgeInsets.symmetric(
                    horizontal: 14, vertical: 10),
                decoration: BoxDecoration(
                  color: Colors.white.withValues(alpha: 0.10),
                  borderRadius: BorderRadius.circular(AppRadius.md),
                  border: Border.all(
                      color: Colors.white.withValues(alpha: 0.15)),
                ),
                child: Row(
                  children: [
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 8, vertical: 2),
                      decoration: BoxDecoration(
                        color: AppColors.requestOrange,
                        borderRadius:
                            BorderRadius.circular(AppRadius.badge),
                      ),
                      child: Text(
                        '$requestCount',
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 12,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    const Expanded(
                      child: Text(
                        'Ride requests pending — tap to review',
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                    Icon(
                      Icons.chevron_right_rounded,
                      color: Colors.white.withValues(alpha: 0.7),
                      size: 16,
                    ),
                  ],
                ),
              ),
            ),
          ] else if (!isOnline) ...[
            const SizedBox(height: 12),
            Container(
              padding:
                  const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
              decoration: BoxDecoration(
                color: Colors.white.withValues(alpha: 0.08),
                borderRadius: BorderRadius.circular(AppRadius.md),
              ),
              child: Row(
                children: [
                   Icon(Icons.shield_rounded,
                      color: AppColors.secondary, size: 16),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      'Keep GPS on and verify passenger OTP before every trip.',
                      style: TextStyle(
                        color: Colors.white.withValues(alpha: 0.85),
                        fontSize: 12,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Alert Banner
// ─────────────────────────────────────────────────────────────────────────────

class _AlertBanner extends StatelessWidget {
  const _AlertBanner({
    required this.icon,
    required this.title,
    required this.body,
    required this.color,
    required this.onDismiss,
  });

  final IconData icon;
  final String title;
  final String body;
  final Color color;
  final VoidCallback onDismiss;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.fromLTRB(14, 12, 10, 12),
      decoration: BoxDecoration(
        color: color,
        borderRadius: BorderRadius.circular(AppRadius.cardSm),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: Colors.white, size: 20),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  body,
                  style: TextStyle(
                    color: Colors.white.withValues(alpha: 0.88),
                    fontSize: 12,
                    height: 1.4,
                  ),
                ),
              ],
            ),
          ),
          GestureDetector(
            onTap: onDismiss,
            child: Padding(
              padding: const EdgeInsets.only(left: 8),
              child: Icon(Icons.close_rounded,
                  color: Colors.white.withValues(alpha: 0.8), size: 18),
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Active Ride Banner
// ─────────────────────────────────────────────────────────────────────────────

class _ActiveRideBanner extends ConsumerWidget {
  const _ActiveRideBanner({required this.driverId});
  final String driverId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final p = context.palette;
    return FutureBuilder<BookingList>(
      future:
          ref.read(dashboardRepositoryProvider).fetchDriverBookings(driverId),
      builder: (context, snap) {
        if (snap.connectionState != ConnectionState.done) {
          return const SizedBox.shrink();
        }
        // Every status the driver is still working on (RIDE_STARTED, not the
        // monolith's old STARTED, so a started ride resumes to the live trip).
        final active = snap.data?.activeBookings;
        if (active == null || active.isEmpty) {
          // No trip in progress: a finished cash ride still waiting for the driver's cash confirmation is resumed here.
          final cashPending = snap.data?.tripHistory.where((b) => b.isCashPaymentPending).firstOrNull;
          return cashPending == null ? const SizedBox.shrink() : CashPendingCard(booking: cashPending);
        }

        final ride = active.first;
        final isStarted = ride.isInTrip;
        final color =
            isStarted ? AppColors.statusGreen : AppColors.requestOrange;

        return Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: p.card,
            borderRadius: BorderRadius.circular(AppRadius.lg),
            border: Border.all(color: p.border),
          ),
          child: InkWell(
            borderRadius: BorderRadius.circular(AppRadius.cardSm),
            onTap: () {
              context.push(ride.resumeRoute, extra: ride.toRideRequest());
            },
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Container(
                      width: 40,
                      height: 40,
                      decoration: BoxDecoration(
                        color: color.withValues(alpha: 0.15),
                        borderRadius:
                            BorderRadius.circular(AppRadius.item),
                      ),
                      child: Icon(
                        isStarted
                            ? Icons.flag_rounded
                            : Icons.directions_car_rounded,
                        color: color,
                        size: 20,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Active Ride',
                            style: TextStyle(
                              color: p.textSecondary,
                              fontSize: 11,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            ride.dropLocation ?? 'Drop location',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: p.textPrimary,
                              fontSize: 14,
                              fontWeight: FontWeight.w900,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 9, vertical: 4),
                      decoration: BoxDecoration(
                        color: color.withValues(alpha: 0.15),
                        borderRadius: BorderRadius.circular(AppRadius.xl),
                      ),
                      child: Text(
                        isStarted ? 'ONGOING' : 'EN ROUTE',
                        style: TextStyle(
                          color: color,
                          fontSize: 10,
                          fontWeight: FontWeight.w900,
                          letterSpacing: 0.3,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                ClipRRect(
                  borderRadius: BorderRadius.circular(AppRadius.xs),
                  child: LinearProgressIndicator(
                    value: isStarted ? 0.72 : 0.35,
                    minHeight: 6,
                    backgroundColor: p.border,
                    valueColor: AlwaysStoppedAnimation<Color>(color),
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  isStarted ? 'Trip in progress' : 'Heading to pickup',
                  style: TextStyle(
                    color: p.textSecondary,
                    fontSize: 12,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Recent Rides
// ─────────────────────────────────────────────────────────────────────────────

class _RecentRidesSection extends ConsumerWidget {
  const _RecentRidesSection({required this.driverId});
  final String driverId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final p = context.palette;
    return FutureBuilder<BookingList>(
      future:
          ref.read(dashboardRepositoryProvider).fetchDriverBookings(driverId),
      builder: (context, snap) {
        if (snap.connectionState != ConnectionState.done) {
          return Container(
            height: 70,
            decoration: BoxDecoration(
              color: p.card,
              borderRadius: BorderRadius.circular(AppRadius.md),
            ),
          );
        }

        final rides = [
          ...(snap.data?.activeBookings ?? []),
          ...(snap.data?.tripHistory ?? []),
        ].take(2).toList();

        if (rides.isEmpty) {
          return Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: p.card,
              borderRadius: BorderRadius.circular(AppRadius.cardSm),
              border: Border.all(color: p.border),
            ),
            child: Text(
              'Completed rides will appear here.',
              style: TextStyle(color: p.textSecondary, fontSize: 13),
            ),
          );
        }

        return Column(
          children: rides.map((r) => _RideFeedCard(ride: r)).toList(),
        );
      },
    );
  }
}

class _RideFeedCard extends StatelessWidget {
  const _RideFeedCard({required this.ride});
  final BookingDetails ride;

  Color get _color {
    return switch (ride.status) {
      'COMPLETED' || RideStatuses.rideCompleted || RideStatuses.closed => AppColors.statusGreen,
      'CANCELLED' => AppColors.error,
      'STARTED' || RideStatuses.rideStarted || RideStatuses.earlyDropRequested => AppColors.driverBlue,
      _ => AppColors.requestOrange,
    };
  }

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: p.card,
        borderRadius: BorderRadius.circular(AppRadius.cardSm),
        border: Border.all(color: p.border),
      ),
      child: Row(
        children: [
          Container(
            width: 44,
            height: 44,
            decoration: BoxDecoration(
              color: _color.withValues(alpha: 0.12),
              borderRadius: BorderRadius.circular(AppRadius.md),
            ),
            child: Icon(Icons.local_taxi_rounded, color: _color, size: 22),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '${ride.pickupLocation ?? 'Pickup'} → ${ride.dropLocation ?? 'Drop'}',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: p.textPrimary,
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 3),
                Text(
                  '${ride.vehicleType ?? 'Cab'} · ${Money.formatOrZero(ride.totalAmount, decimalDigits: 0)} · ${(ride.distanceKm ?? 0).toStringAsFixed(1)} km',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: p.textSecondary,
                    fontSize: 12,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(width: 8),
          Container(
            padding:
                const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
            decoration: BoxDecoration(
              color: _color.withValues(alpha: 0.12),
              borderRadius: BorderRadius.circular(AppRadius.xl),
            ),
            child: Text(
              ride.status.replaceAll('_', ' '),
              style: TextStyle(
                  color: _color,
                  fontSize: 10,
                  fontWeight: FontWeight.w800),
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Earnings Banner
// ─────────────────────────────────────────────────────────────────────────────

class _EarningsBanner extends StatelessWidget {
  const _EarningsBanner({
    required this.daily,
    required this.weekly,
    required this.monthly,
    required this.onTap,
  });

  final Money? daily;
  final Money? weekly;
  final Money? monthly;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: p.card,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: p.border),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: AppColors.statusGreen.withValues(alpha: 0.15),
                    borderRadius: BorderRadius.circular(AppRadius.item),
                  ),
                  child:  Icon(Icons.trending_up_rounded,
                      color: AppColors.statusGreen, size: 20),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    "Today's Earnings",
                    style: TextStyle(
                      color: p.textSecondary,
                      fontSize: 13,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                Text(
                  'View details',
                  style: TextStyle(
                    color: p.primary,
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                Icon(Icons.chevron_right_rounded,
                    color: p.primary, size: 16),
              ],
            ),
            const SizedBox(height: 10),
            Text(
              Money.formatOrZero(daily, decimalDigits: 0),
              style: TextStyle(
                color: p.textPrimary,
                fontSize: 32,
                fontWeight: FontWeight.w900,
                height: 1,
              ),
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                Expanded(
                    child: _EarningChip(label: 'This Week', value: weekly)),
                const SizedBox(width: 10),
                Expanded(
                    child:
                        _EarningChip(label: 'This Month', value: monthly)),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _EarningChip extends StatelessWidget {
  const _EarningChip({required this.label, required this.value});
  final String label;
  final Money? value;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: p.backgroundSoft,
        borderRadius: BorderRadius.circular(AppRadius.md),
        border: Border.all(color: p.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label,
              style: TextStyle(
                  color: p.textSecondary,
                  fontSize: 11,
                  fontWeight: FontWeight.w600)),
          const SizedBox(height: 2),
          Text(
            Money.formatOrZero(value, decimalDigits: 0),
            style: TextStyle(
              color: p.textPrimary,
              fontSize: 15,
              fontWeight: FontWeight.w900,
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Today's Stats Row
// ─────────────────────────────────────────────────────────────────────────────

class _TodaysStatRow extends StatelessWidget {
  const _TodaysStatRow({
    required this.trips,
    required this.hours,
    required this.requestCount,
    required this.onViewRequests,
  });

  final int trips;
  final double hours;
  final int requestCount;
  final VoidCallback onViewRequests;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Container(
      padding: const EdgeInsets.fromLTRB(14, 12, 10, 12),
      decoration: BoxDecoration(
        color: p.card,
        borderRadius: BorderRadius.circular(AppRadius.cardSm),
        border: Border.all(color: p.border),
      ),
      child: Row(
        children: [
          Expanded(
            child: _StatCell(
              icon: Icons.local_taxi_rounded,
              value: '$trips',
              label: "Today's Trips",
              color: AppColors.primary,
            ),
          ),
          Container(width: 1, height: 40, color: p.border),
          Expanded(
            child: _StatCell(
              icon: Icons.schedule_rounded,
              value: '${hours.toStringAsFixed(1)}h',
              label: 'Online Time',
              color: AppColors.statusGreen,
            ),
          ),
          if (requestCount > 0) ...[
            Container(width: 1, height: 40, color: p.border),
            GestureDetector(
              onTap: onViewRequests,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10),
                child: Column(
                  children: [
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 10, vertical: 4),
                      decoration: BoxDecoration(
                        color: AppColors.requestOrange,
                        borderRadius:
                            BorderRadius.circular(AppRadius.sm),
                      ),
                      child: Text(
                        '$requestCount',
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 14,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      'Requests',
                      style: TextStyle(
                        color: p.textSecondary,
                        fontSize: 11,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _StatCell extends StatelessWidget {
  const _StatCell({
    required this.icon,
    required this.value,
    required this.label,
    required this.color,
  });

  final IconData icon;
  final String value;
  final String label;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 10),
      child: Row(
        children: [
          Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: color.withValues(alpha: 0.14),
              borderRadius: BorderRadius.circular(AppRadius.item),
            ),
            child: Icon(icon, color: color, size: 18),
          ),
          const SizedBox(width: 8),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                value,
                style: TextStyle(
                  color: p.textPrimary,
                  fontSize: 18,
                  fontWeight: FontWeight.w900,
                  height: 1,
                ),
              ),
              Text(
                label,
                style: TextStyle(
                  color: p.textSecondary,
                  fontSize: 11,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Performance Strip
// ─────────────────────────────────────────────────────────────────────────────

class _PerformanceStrip extends StatelessWidget {
  const _PerformanceStrip({
    required this.rating,
    required this.feedbackCount,
    required this.missedRides,
    required this.declinedRides,
    required this.onTap,
  });

  final double rating;
  final int feedbackCount;
  final int missedRides;
  final int declinedRides;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(AppRadius.cardSm),
      child: Container(
        padding: const EdgeInsets.fromLTRB(14, 12, 10, 12),
        decoration: BoxDecoration(
          color: p.card,
          borderRadius: BorderRadius.circular(AppRadius.cardSm),
          border: Border.all(color: p.border),
        ),
        child: Row(
          children: [
            _MiniMetric(
              icon: Icons.star_rounded,
              label: feedbackCount == 0
                  ? 'No feedback'
                  : '$feedbackCount feedback',
              value: rating == 0 ? '-' : rating.toStringAsFixed(1),
              color: AppColors.ratingGold,
            ),
            Container(width: 1, height: 40, color: p.border),
            _MiniMetric(
              icon: Icons.call_missed_outgoing_rounded,
              label: 'Missed',
              value: '$missedRides',
              color: AppColors.error,
            ),
            Container(width: 1, height: 40, color: p.border),
            _MiniMetric(
              icon: Icons.do_not_disturb_on_outlined,
              label: 'Declined',
              value: '$declinedRides',
              color: AppColors.requestOrange,
            ),
            Icon(Icons.chevron_right_rounded, color: p.textSecondary),
          ],
        ),
      ),
    );
  }
}

class _MiniMetric extends StatelessWidget {
  const _MiniMetric({
    required this.icon,
    required this.label,
    required this.value,
    required this.color,
  });

  final IconData icon;
  final String label;
  final String value;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Expanded(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8),
        child: Row(
          children: [
            Icon(icon, color: color, size: 20),
            const SizedBox(width: 6),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    value,
                    style: TextStyle(
                      color: p.textPrimary,
                      fontSize: 17,
                      fontWeight: FontWeight.w900,
                      height: 1,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: p.textSecondary,
                      fontSize: 10,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Section Header
// ─────────────────────────────────────────────────────────────────────────────

class _SectionHeader extends StatelessWidget {
  const _SectionHeader({
    required this.title,
    required this.action,
    required this.onAction,
  });

  final String title;
  final String action;
  final VoidCallback onAction;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return Row(
      children: [
        Expanded(
          child: Text(
            title,
            style: TextStyle(
              color: p.textPrimary,
              fontSize: 15,
              fontWeight: FontWeight.w900,
            ),
          ),
        ),
        TextButton(
          onPressed: onAction,
          style: TextButton.styleFrom(
            foregroundColor: p.primary,
            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
            minimumSize: Size.zero,
            tapTargetSize: MaterialTapTargetSize.shrinkWrap,
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(action,
                  style: const TextStyle(
                      fontSize: 12, fontWeight: FontWeight.w700)),
              const SizedBox(width: 2),
              const Icon(Icons.chevron_right_rounded, size: 14),
            ],
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Data models
// ─────────────────────────────────────────────────────────────────────────────

class _HeroSlide {
  const _HeroSlide({
    required this.tag,
    required this.title,
    required this.quadrant,
    required this.tintColor,
  });

  final String tag;
  final String title;
  final Alignment quadrant;
  final Color tintColor;
}

class _QuickItem {
  const _QuickItem({
    required this.icon,
    required this.label,
    required this.subtitle,
    required this.route,
    required this.color,
  });

  final IconData icon;
  final String label;
  final String subtitle;
  final String route;
  final Color color;
}

