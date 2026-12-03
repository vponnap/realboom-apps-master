import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import 'firebase_options.dart';

import 'core/notifications/fcm_message_router.dart';
import 'core/notifications/fcm_token_service.dart';
import 'core/notifications/notification_service.dart';
import 'core/analytics/screen_view_provider.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
import 'core/theme/theme_controller.dart';
import 'core/network/token_refresh_service.dart';
import 'auth/providers/auth_provider.dart';
import 'core/map/map_startup.dart';
import 'features/cab_booking/providers/booking_flow_provider.dart';
import 'features/cab_booking/services/active_ride_restorer.dart';
import 'features/cab_booking/services/ride_rating_store.dart';
import 'features/call/call_state.dart';
import 'features/call/incoming_call_overlay.dart';

@pragma('vm:entry-point')
Future<void> _firebaseMessagingBackgroundHandler(RemoteMessage message) async {
  await NotificationService.initialize();
  await FcmMessageRouter.handle(message);
}

final _container = ProviderContainer();

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  GoogleFonts.config.allowRuntimeFetching = true;
  await NotificationService.initialize();
  FcmMessageRouter.container = _container;
  // Wire notification tap → Riverpod state so background/terminated call invites work.
  NotificationService.onCallInviteTapped = (rideId, callerRole) {
    _container.read(callInviteProvider.notifier).state = CallInvite(
      rideId: rideId,
      callerRole: callerRole,
    );
  };
  try {
    await Firebase.initializeApp(options: DefaultFirebaseOptions.currentPlatform);
    FirebaseMessaging.onBackgroundMessage(_firebaseMessagingBackgroundHandler);
    await FcmMessageRouter.setup();
  } catch (_) {
    // Firebase not configured — add google-services.json to android/app/
    // and run: flutterfire configure
  }
  // Google Maps: on the web, load the Maps JavaScript API with the build's key (falls back to OpenStreetMap).
  await prepareMaps();
  // Fire any call invite that arrived while the app was terminated.
  NotificationService.drainPendingCallInvite();
  runApp(UncontrolledProviderScope(container: _container, child: const riderApp()));
}

class riderApp extends ConsumerStatefulWidget {
  const riderApp({super.key});

  @override
  ConsumerState<riderApp> createState() => _riderAppState();
}

class _riderAppState extends ConsumerState<riderApp>
    with WidgetsBindingObserver {
  /// A ride screen to open once the user reaches a screen it may replace
  /// (e.g. the restore finished while the splash or sign-in was still showing).
  String? _pendingRideRoute;
  GoRouter? _listenedRouter;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    // Tapping a ride push / ride notification opens that ride.
    FcmMessageRouter.onRidePushOpened = (_) => unawaited(_restoreActiveRide(fromTap: true));
    NotificationService.onRideNotificationTapped = (_) => unawaited(_restoreActiveRide(fromTap: true));
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _listenedRouter?.routerDelegate.removeListener(_onRouteChanged);
    FcmMessageRouter.onRidePushOpened = null;
    NotificationService.onRideNotificationTapped = null;
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed) return;
    if (!ref.read(authStateProvider).isAuthenticated) return;
    // Refresh ahead of expiry before the first call after a long background, then bring the ride screen back.
    unawaited(ref
        .read(tokenRefreshServiceProvider)
        .getValidAccessToken()
        .whenComplete(() => _restoreActiveRide()));
  }

  String? _currentLocation() {
    try {
      return ref.read(appRouterProvider).routerDelegate.currentConfiguration.uri.path;
    } catch (_) {
      return null;
    }
  }

  /// Restores the active ride (B4) and opens its screen when the user is not
  /// busy elsewhere; [fromTap] (a ride push was tapped) opens it from any
  /// screen other than a ride screen.
  Future<void> _restoreActiveRide({bool fromTap = false}) async {
    final result = await ref.read(activeRideRestorerProvider).restore();
    if (!mounted || result == null) return;
    final current = _currentLocation();
    final canGo = fromTap
        ? current != null &&
            current != '/splash' &&
            !ActiveRideRoutes.rideScreens.contains(current) &&
            ref.read(authStateProvider).isAuthenticated
        : shouldNavigateToActiveRide(current, result.route);
    if (canGo) {
      _pendingRideRoute = null;
      ref.read(appRouterProvider).go(result.route);
    } else if (current == null || !ActiveRideRoutes.rideScreens.contains(current)) {
      _pendingRideRoute = result.route;
    }
  }

  void _onRouteChanged() {
    final pending = _pendingRideRoute;
    if (pending == null) return;
    final current = _currentLocation();
    if (current != null && ActiveRideRoutes.rideScreens.contains(current)) {
      _pendingRideRoute = null;
      return;
    }
    if (shouldNavigateToActiveRide(current, pending)) {
      _pendingRideRoute = null;
      // Navigate after the current navigation settles.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) ref.read(appRouterProvider).go(pending);
      });
    }
  }

  @override
  void didChangePlatformBrightness() {
    setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    // Keeps this device's push registration current (login, restored session, token refresh).
    ref.watch(fcmTokenLifecycleProvider);
    // Reports opened screens to the audit trail (background, batched, never blocks the UI).
    ref.watch(screenViewReporterProvider);
    final router = ref.watch(appRouterProvider);
    if (!identical(_listenedRouter, router)) {
      _listenedRouter?.routerDelegate.removeListener(_onRouteChanged);
      router.routerDelegate.addListener(_onRouteChanged);
      _listenedRouter = router;
    }
    ref.listen(authStateProvider.select((s) => s.isAuthenticated), (previous, next) {
      if (next && previous != true) {
        // Signed in, or a stored session was found at start: bring back a ride in flight.
        unawaited(_restoreActiveRide());
      } else if (!next && previous == true) {
        // Signed out, or the session expired (refresh token refused): back to sign-in.
        _pendingRideRoute = null;
        // Nothing of this account's ride (status, driver, fare) may show as current after sign-out (9.14).
        ref.invalidate(bookingFlowProvider);
        ref.invalidate(liveFinishedRideIdProvider);
        router.go('/login');
      }
    });
    final themeSettings = ref.watch(themeSettingsProvider);
    final lightPalette = AppTheme.paletteFor(
      themeSettings.style,
      Brightness.light,
      customPrimary: themeSettings.lightSeeds.primary,
      customSecondary: themeSettings.lightSeeds.secondary,
      customAccent: themeSettings.lightSeeds.accent,
    );
    final darkPalette = AppTheme.paletteFor(
      themeSettings.style,
      Brightness.dark,
      customPrimary: themeSettings.darkSeeds.primary,
      customSecondary: themeSettings.darkSeeds.secondary,
      customAccent: themeSettings.darkSeeds.accent,
    );
    final platformBrightness =
        WidgetsBinding.instance.platformDispatcher.platformBrightness;
    final activePalette = switch (themeSettings.mode) {
      ThemeMode.light => lightPalette,
      ThemeMode.dark => darkPalette,
      ThemeMode.system =>
        platformBrightness == Brightness.dark ? darkPalette : lightPalette,
    };
    AppColors.activate(
      primaryColor: activePalette.primary,
      primaryDarkColor: activePalette.primaryDark,
      primarySoftColor: activePalette.primarySoft,
      secondaryColor: activePalette.secondary,
      secondarySoftColor: activePalette.secondarySoft,
      accentColor: activePalette.accent,
      accentSoftColor: activePalette.accentSoft,
      backgroundColor: activePalette.background,
      backgroundSoftColor: activePalette.backgroundSoft,
      cardColor: activePalette.card,
      borderColor: activePalette.border,
      textPrimaryColor: activePalette.textPrimary,
      textSecondaryColor: activePalette.textSecondary,
      textMutedColor: activePalette.textMuted,
      textOnPrimaryColor: activePalette.textOnPrimary,
      successColor: activePalette.success,
      warningColor: activePalette.warning,
      errorColor: activePalette.error,
      mapLandColor: activePalette.mapLand,
      mapRoadColor: activePalette.mapRoad,
      accentBlueColor: activePalette.accentBlue,
    );
    return MaterialApp.router(
      title: 'BEST RIDE Customer',
      theme: AppTheme.light(
        themeSettings.style,
        customPrimary: themeSettings.lightSeeds.primary,
        customSecondary: themeSettings.lightSeeds.secondary,
        customAccent: themeSettings.lightSeeds.accent,
      ),
      darkTheme: AppTheme.dark(
        themeSettings.style,
        customPrimary: themeSettings.darkSeeds.primary,
        customSecondary: themeSettings.darkSeeds.secondary,
        customAccent: themeSettings.darkSeeds.accent,
      ),
      themeMode: themeSettings.mode,
      routerConfig: router,
      scrollBehavior: const _SmoothScrollBehavior(),
      debugShowCheckedModeBanner: false,
      builder: (context, child) {
        final invite = ref.watch(callInviteProvider);
        return Stack(
          children: [
            child!,
            if (invite != null) IncomingCallOverlay(invite: invite),
          ],
        );
      },
    );
  }
}

class _SmoothScrollBehavior extends ScrollBehavior {
  const _SmoothScrollBehavior();

  @override
  Set<PointerDeviceKind> get dragDevices => {
        PointerDeviceKind.touch,
        PointerDeviceKind.mouse,
        PointerDeviceKind.stylus,
        PointerDeviceKind.trackpad,
      };

  @override
  ScrollPhysics getScrollPhysics(BuildContext context) =>
      const BouncingScrollPhysics(parent: AlwaysScrollableScrollPhysics());
}
