import 'dart:async';
import 'dart:ui' show PlatformDispatcher;

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/material.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';

import 'package:flutter_foreground_task/flutter_foreground_task.dart';

import 'firebase_options.dart';

import 'core/analytics/screen_view_provider.dart';
import 'core/location/background_session_bridge.dart';
import 'core/network/token_refresh_service.dart';
import 'core/network/trip_action_outbox.dart';
import 'core/notifications/fcm_message_router.dart';
import 'core/notifications/fcm_token_service.dart';
import 'core/notifications/notification_service.dart';
// ignore: unused_import
import 'core/overlay/ride_status_overlay_entry.dart'; // keeps overlayMain() reachable for flutter_overlay_window
import 'core/overlay/ride_status_overlay_service.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
import 'core/theme/theme_controller.dart';
import 'features/auth/providers/auth_provider.dart';
import 'features/dashboard/providers/dashboard_provider.dart';
import 'features/subscription/subscription_constants.dart';
import 'features/auth/domain/auth_state.dart';
import 'core/map/map_startup.dart';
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
  // A release web build reports every failure as a bare, minified "Uncaught Error". Log the Dart error type and
  // message (and stack) so the real cause is readable in the browser console. Default handling is kept.
  final defaultFlutterErrorHandler = FlutterError.onError;
  FlutterError.onError = (details) {
    // ignore: avoid_print
    print('[AppError] ${details.exception.runtimeType}: ${details.exception}\n${details.stack}');
    defaultFlutterErrorHandler?.call(details);
  };
  PlatformDispatcher.instance.onError = (error, stack) {
    // ignore: avoid_print
    print('[AppError] ${error.runtimeType}: $error\n$stack');
    return false;
  };
  // NOTE: previously `false`, which requires Roboto's .ttf files to be
  // bundled as local assets (declared under pubspec.yaml's `fonts:`) — none
  // are, and no such section exists, so app_typography.dart's
  // GoogleFonts.robotoTextTheme() call could never actually load the font in
  // an environment without an existing cached copy. Re-enabled runtime
  // fetching to unblock; bundling Roboto locally is the more production-safe
  // fix if offline/network-independent startup is required.
  GoogleFonts.config.allowRuntimeFetching = true;
  await NotificationService.initialize();
  FcmMessageRouter.container = _container;
  NotificationService.onCallInviteTapped = (rideId, callerRole) {
    _container.read(callInviteProvider.notifier).state = CallInvite(
      rideId: rideId,
      callerRole: callerRole,
    );
  };
  // Route the driver to the screen a tapped notification is actually about,
  // instead of just opening the app to wherever it happened to be.
  NotificationService.onNotificationTapped = (data) {
    final context = _container.read(appNavigatorKeyProvider).currentContext;
    if (context == null) return;
    final rideId = data['rideId'] as String? ?? '';
    switch (data['type']) {
      case 'NEW_RIDE_REQUEST':
        context.push('/ride-requests');
      case SubscriptionCodes.reminderEvent:
        context.push(SubscriptionRoutes.mySubscription);
      case 'RIDE_EVENT':
        context.push('/my-rides');
      case 'CHAT_MESSAGE':
        if (rideId.isNotEmpty) {
          final senderName = data['senderName'] as String? ?? 'Customer';
          context.push('/chat-ride?rideId=$rideId&customerName=$senderName');
        } else {
          context.push('/detail/notifications');
        }
    }
  };
  try {
    await Firebase.initializeApp(options: DefaultFirebaseOptions.currentPlatform);
    FirebaseMessaging.onBackgroundMessage(_firebaseMessagingBackgroundHandler);
    await FcmMessageRouter.setup();
  } catch (e) {
    // Firebase not configured — add google-services.json to android/app/ and run flutterfire configure
  }
  NotificationService.drainPendingCallInvite();
  // The background location task asks the app to refresh the session on a 401 (B2).
  BackgroundSessionBridge.attach(_container.read(tokenRefreshServiceProvider));
  // Bubble tap → bring the app back to the foreground.
  _container.read(rideStatusOverlayServiceProvider).onBubbleTapped.listen((_) {
    FlutterForegroundTask.launchApp();
  });
  // Google Maps: on the web, load the Maps JavaScript API with the build's key (falls back to OpenStreetMap).
  await prepareMaps();
  runApp(UncontrolledProviderScope(container: _container, child: const riderDriverApp()));
}

class riderDriverApp extends ConsumerStatefulWidget {
  const riderDriverApp({super.key});

  @override
  ConsumerState<riderDriverApp> createState() => _riderDriverAppState();
}

class _riderDriverAppState extends ConsumerState<riderDriverApp>
    with WidgetsBindingObserver {
  StreamSubscription<List<ConnectivityResult>>? _connectivitySubscription;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    // Deferred to after the first frame (unlike drainPendingCallInvite,
    // called pre-runApp) because this drain pushes a route, which needs a
    // mounted navigator/router to exist first. Also waits for the initial
    // auth check to resolve — otherwise the router's redirect (which reads
    // isAuthenticated synchronously) races the async secure-storage read
    // and bounces a logged-in driver to /login before it flips true.
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      await ref.read(authStateProvider.notifier).ready;
      NotificationService.drainPendingNotificationTap();
      // Clears any trip actions queued from a previous session in case the
      // device was already back online before this listener started.
      ref.read(tripActionOutboxProvider).flush();
    });
    // Auto-retries queued offline trip actions (accept/cancel/otp/end/cash)
    // the moment connectivity returns, so a driver doesn't have to notice
    // and manually retry a failed tap.
    _connectivitySubscription =
        Connectivity().onConnectivityChanged.listen((results) {
      if (results.any((r) => r != ConnectivityResult.none)) {
        ref.read(tripActionOutboxProvider).flush();
      }
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _connectivitySubscription?.cancel();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Back from the background: refresh a token that expired (or is about to) before screens start calling.
    if (state == AppLifecycleState.resumed && ref.read(authStateProvider).isAuthenticated) {
      unawaited(_refreshSessionAfterResume());
    }
  }

  /// Refreshes the token first, then reloads a dashboard whose last load failed while the app was away (often a 401
  /// or a network error from the moment the phone woke up), so a stale error banner does not linger.
  Future<void> _refreshSessionAfterResume() async {
    try {
      await ref.read(tokenRefreshServiceProvider).getValidAccessToken();
    } catch (_) {
      // UAM unreachable: requests retry the refresh themselves.
    }
    if (!mounted || !ref.read(authStateProvider).isAuthenticated) return;
    if (ref.read(dashboardProvider).error != null) {
      unawaited(ref.read(dashboardProvider.notifier).load());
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
    // A session that ended (refresh token expired or revoked) lands on the login screen.
    ref.listen<AuthState>(authStateProvider, (previous, next) {
      if ((previous?.isAuthenticated ?? false) && !next.isAuthenticated) router.go('/login');
    });
    final themeSettings = ref.watch(themeSettingsProvider);
    final lightPalette = AppTheme.paletteFor(
      themeSettings.style,
      Brightness.light,
    );
    final darkPalette = AppTheme.paletteFor(
      themeSettings.style,
      Brightness.dark,
    );
    final platformBrightness =
        WidgetsBinding.instance.platformDispatcher.platformBrightness;
    final activePalette = switch (themeSettings.mode) {
      ThemeMode.light => lightPalette,
      ThemeMode.dark => darkPalette,
      ThemeMode.system =>
        platformBrightness == Brightness.dark ? darkPalette : lightPalette,
    };
    AppColors.activate(activePalette);

    return MaterialApp.router(
      title: 'BEST RIDE Driver',
      theme: AppTheme.light(themeSettings.style),
      darkTheme: AppTheme.dark(themeSettings.style),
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
