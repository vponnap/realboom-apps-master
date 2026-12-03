import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../features/auth/providers/auth_session_provider.dart';
import '../config/app_config.dart';
import '../network/dio_client.dart';
import '../router/app_router.dart';
import 'screen_view_reporter.dart';
import 'screen_view_sender.dart';

/// Flushes the reporter when the app leaves the foreground.
class _ReporterLifecycleObserver extends WidgetsBindingObserver {
  _ReporterLifecycleObserver(this._reporter);

  final ScreenViewReporter _reporter;

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused ||
        state == AppLifecycleState.detached) {
      _reporter.onAppPaused();
    }
  }
}

/// Reports every screen the signed-in member opens to the audit service.
/// Listens to the GoRouter delegate (covers ShellRoute tab switches, push, go
/// and pop), so individual screens need no code: a new route only needs its
/// `RouteNames` constant and a key in `screenKeyByRoute`. Watch it once from
/// the root app widget to activate it.
final screenViewReporterProvider = Provider<ScreenViewReporter>((ref) {
  final router = ref.read(appRouterProvider);
  final reporter = ScreenViewReporter(
    enabled: AppConfig.screenViewReportingEnabled,
    platform: kIsWeb ? 'web' : defaultTargetPlatform.name,
    isLoggedIn: () => ref.read(authSessionProvider).value ?? false,
    sender: buildScreenViewSender(dio: ref.read(auditDioProvider)),
  );

  void onRouteChanged() {
    try {
      final match = router.routerDelegate.currentConfiguration;
      reporter.record(match.fullPath, match.uri.path);
    } catch (_) {
      // never affect navigation
    }
  }

  final observer = _ReporterLifecycleObserver(reporter);
  router.routerDelegate.addListener(onRouteChanged);
  WidgetsBinding.instance.addObserver(observer);
  reporter.start();
  // The delegate may already hold the first location by the time this provider is built.
  onRouteChanged();

  ref.onDispose(() {
    router.routerDelegate.removeListener(onRouteChanged);
    WidgetsBinding.instance.removeObserver(observer);
    reporter.dispose();
  });
  return reporter;
});
