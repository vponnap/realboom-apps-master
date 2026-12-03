import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';

import 'core/locale/app_locale_option.dart';
import 'core/locale/app_locale_provider.dart';
import 'core/notifications/in_app_notification_store.dart';
import 'core/notifications/notification_service.dart';
import 'core/notifications/notification_target.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
import 'features/auth/providers/auth_session_provider.dart';
import 'features/splash/providers/onboarding_provider.dart';
import 'core/analytics/screen_view_provider.dart';
import 'core/network/provider_retry.dart';
import 'firebase_options.dart';
import 'l10n/generated/app_localizations.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  GoogleFonts.config.allowRuntimeFetching = true;
  // Required before any DateFormat use (blocked-profiles dates, chat
  // timestamps, notification times) — without this, DateFormat throws
  // LocaleDataException, which silently blanks whatever screen renders it.
  await initializeDateFormatting();
  await NotificationService.initialize();
  FirebaseMessaging.onBackgroundMessage(firebaseMessagingBackgroundHandler);
  try {
    await Firebase.initializeApp(
      options: DefaultFirebaseOptions.currentPlatform,
    );
    await NotificationService.setupFirebaseMessaging();
  } catch (_) {
    // Non-fatal on an unconfigured platform (e.g. iOS, web) or a flaky
    // first-launch network hiccup — push just stays a no-op until retried.
  }
  // Loaded before runApp so the first frame already renders in the
  // customer's saved language instead of flashing English/device-locale
  // first — see AppLocaleNotifier.loadPersisted.
  final initialLocale = await AppLocaleNotifier.loadPersisted();
  runApp(
    ProviderScope(
      retry: providerRetry,
      overrides: [
        appLocaleProvider.overrideWith(() => AppLocaleNotifier(initialLocale)),
      ],
      child: const PasupuKunkumaApp(),
    ),
  );
}

class PasupuKunkumaApp extends ConsumerStatefulWidget {
  const PasupuKunkumaApp({super.key});

  @override
  ConsumerState<PasupuKunkumaApp> createState() => _PasupuKunkumaAppState();
}

class _PasupuKunkumaAppState extends ConsumerState<PasupuKunkumaApp> {
  final _subscriptions = <StreamSubscription<dynamic>>[];

  @override
  void initState() {
    super.initState();
    // Populates the in-app notification inbox — separate from
    // NotificationService's own onMessage listener (main()'s
    // setupFirebaseMessaging), which only owns the system-tray notification.
    // Both fire for every foreground message.
    _subscriptions.add(
      FirebaseMessaging.onMessage.listen((message) {
        final notification = message.notification;
        if (notification == null) return;
        ref
            .read(inAppNotificationsProvider.notifier)
            .add(
              title: notification.title ?? 'Notification',
              body: notification.body ?? '',
              data: message.data,
            );
      }),
    );
    _listenForNotificationTaps();
  }

  /// A notification tap reaches the app by three different routes depending on
  /// where it was when the push arrived, and all three have to be handled or
  /// tapping does nothing on that particular path:
  ///  * app in the background, FCM-rendered tray notification → onMessageOpenedApp
  ///  * app killed, tapped from cold → getInitialMessage
  ///  * app in the foreground, notification rendered by us → NotificationService.taps
  void _listenForNotificationTaps() {
    _subscriptions.add(
      FirebaseMessaging.onMessageOpenedApp.listen(
        (message) => _onNotificationTapped(message.data),
      ),
    );
    _subscriptions.add(NotificationService.taps.listen(_onNotificationTapped));

    // Both cold-start sources; either may be null, and on an unconfigured
    // Firebase project the first one throws rather than returning null.
    Future(() async {
      try {
        final initial = await FirebaseMessaging.instance.getInitialMessage();
        if (initial != null) _onNotificationTapped(initial.data);
      } catch (_) {
        // Firebase not configured — nothing to route.
      }
      final localTap = await NotificationService.initialTapData();
      if (localTap != null) _onNotificationTapped(localTap);
    });

    // Parked targets (a tap that arrived before the app was ready to move,
    // or while signed out) are replayed as soon as that changes.
    ref.listenManual(authSessionProvider, (_, _) => _deliverPendingTarget());
    ref.listenManual(
      splashMinDurationProvider,
      (_, _) => _deliverPendingTarget(),
    );
    ref.listenManual(onboardingSeenProvider, (_, _) => _deliverPendingTarget());
  }

  void _onNotificationTapped(Map<String, dynamic> data) {
    ref
        .read(pendingNotificationTargetProvider.notifier)
        .set(notificationTargetFor(data));
    _deliverPendingTarget();
  }

  /// Only navigates once the router would actually keep the destination:
  /// while the splash/onboarding gates are unresolved every location is
  /// redirected to `/splash`, and while signed out to `/login`, so pushing
  /// early would silently throw the tap away.
  void _deliverPendingTarget() {
    if (!mounted) return;
    if (ref.read(pendingNotificationTargetProvider) == null) return;
    if (ref.read(splashMinDurationProvider).isLoading) return;
    if (ref.read(onboardingSeenProvider).isLoading) return;
    if (!(ref.read(onboardingSeenProvider).value ?? false)) return;
    final authSession = ref.read(authSessionProvider);
    if (authSession.isLoading || !(authSession.value ?? false)) return;

    final target = ref.read(pendingNotificationTargetProvider.notifier).take();
    if (target == null) return;
    // Post-frame: a tap handled during a build/redirect pass would otherwise
    // navigate while the router is already mid-navigation.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      ref.read(appRouterProvider).push(target.location, extra: target.extra);
    });
  }

  @override
  void dispose() {
    for (final subscription in _subscriptions) {
      subscription.cancel();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final router = ref.watch(appRouterProvider);
    final locale = ref.watch(appLocaleProvider);
    // Reports opened screens to the audit trail (background, batched, never
    // blocks the UI).
    ref.watch(screenViewReporterProvider);
    return MaterialApp.router(
      title: 'Pasupu Kumkuma Matrimony',
      theme: AppTheme.light(),
      darkTheme: AppTheme.dark(),
      themeMode: ThemeMode.system,
      routerConfig: router,
      debugShowCheckedModeBanner: false,
      // `locale` wins when the customer explicitly picked one from Settings
      // > App Language; leaving it null (device-locale default) falls
      // through to localeResolutionCallback below.
      locale: locale,
      supportedLocales: AppLocaleOption.supportedLocales,
      localizationsDelegates: const [
        AppLocalizations.delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
      ],
      // `DateFormat` (chat timestamps, viewer/referral dates, payment
      // history month headers, invoices) reads `Intl.defaultLocale`, not the
      // widget tree's Locale — Flutter doesn't sync the two on its own. This
      // keeps them in step with whatever MaterialApp actually resolved,
      // including the device-locale-follow case where `locale` above is null.
      builder: (context, child) {
        Intl.defaultLocale = Localizations.localeOf(context).languageCode;
        return child!;
      },
      localeResolutionCallback: (deviceLocale, supported) {
        if (deviceLocale != null) {
          for (final candidate in supported) {
            if (candidate.languageCode == deviceLocale.languageCode) {
              return candidate;
            }
          }
        }
        return const Locale('en');
      },
    );
  }
}
