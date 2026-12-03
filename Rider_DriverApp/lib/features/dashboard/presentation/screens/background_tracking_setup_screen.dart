import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:permission_handler/permission_handler.dart';

import '../../../../core/location/driver_foreground_service.dart';
import '../../../../core/overlay/ride_status_overlay_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../providers/dashboard_provider.dart';

/// Shown when the driver taps "Go Online" — walks through the permissions
/// Rapido-style background tracking needs (background location, battery
/// optimization exemption, the "display over other apps" status bubble)
/// before actually flipping the driver online. Background location is the
/// only hard requirement; the other two are best-effort and can be skipped.
class BackgroundTrackingSetupScreen extends ConsumerStatefulWidget {
  const BackgroundTrackingSetupScreen({super.key});

  @override
  ConsumerState<BackgroundTrackingSetupScreen> createState() =>
      _BackgroundTrackingSetupScreenState();
}

class _BackgroundTrackingSetupScreenState
    extends ConsumerState<BackgroundTrackingSetupScreen>
    with WidgetsBindingObserver {
  bool _locationGranted = false;
  bool _batteryGranted = false;
  bool _overlayGranted = false;
  bool _goingOnline = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refreshStatuses();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Driver may have just come back from the overlay/battery Settings page.
    if (state == AppLifecycleState.resumed) _refreshStatuses();
  }

  /// Background location, battery optimisation and overlay permissions are Android features: the
  /// permission plugin throws on the web build, so there only plain browser location applies and
  /// the other two do not apply (shown as granted).
  Future<bool> _safe(Future<bool> Function() check) async {
    try {
      return await check();
    } catch (_) {
      return false;
    }
  }

  Future<void> _refreshStatuses() async {
    final locationGranted = await _safe(() async {
      if (kIsWeb) return (await Permission.location.status).isGranted;
      final always = await Permission.locationAlways.status;
      final fallback = await Permission.location.status;
      return always.isGranted || fallback.isGranted;
    });
    final batteryGranted = kIsWeb
        ? true
        : await _safe(
            () => ref.read(driverForegroundServiceProvider).isIgnoringBatteryOptimizations());
    final overlayGranted = kIsWeb
        ? true
        : await _safe(() => ref.read(rideStatusOverlayServiceProvider).isPermissionGranted());
    if (!mounted) return;
    setState(() {
      _locationGranted = locationGranted;
      _batteryGranted = batteryGranted;
      _overlayGranted = overlayGranted;
    });
  }

  Future<void> _requestLocation() async {
    try {
      // "While using the app" first: Android does not show the "all the time" question until this one is allowed, so
      // asking for "all the time" straight away answered "denied" without ever prompting. Plain location is enough to go online.
      final basic = await Permission.location.request();
      if (!kIsWeb && basic.isGranted) {
        await Permission.locationAlways.request();
      }
    } catch (_) {
      // Unsupported on this platform; the status refresh below shows the real state.
    }
    await _refreshStatuses();
  }

  Future<void> _requestBattery() async {
    if (!kIsWeb) {
      await ref.read(driverForegroundServiceProvider).requestIgnoreBatteryOptimizations();
    }
    await _refreshStatuses();
  }

  Future<void> _requestOverlay() async {
    if (!kIsWeb) {
      await ref.read(rideStatusOverlayServiceProvider).requestPermission();
    }
    await _refreshStatuses();
  }

  Future<void> _goOnline() async {
    setState(() => _goingOnline = true);
    try {
      await ref.read(dashboardProvider.notifier).toggleOnline();
    } finally {
      if (mounted) {
        setState(() => _goingOnline = false);
        // Back to where the driver came from; if this screen was opened directly there is nothing to pop.
        if (context.canPop()) {
          context.pop();
        } else {
          context.go('/dashboard');
        }
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      appBar: AppBar(
        title: const Text('Enable Location Tracking'),
        backgroundColor: Colors.transparent,
        flexibleSpace: Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              colors: [palette.primaryDark, palette.primary],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
        ),
        foregroundColor: Colors.white,
        elevation: 0,
        scrolledUnderElevation: 0,
      ),
      body: AppScrollView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
        separator: const SizedBox(height: 14),
        children: [
          Text(
            'So riders can always find you, we need a few permissions before you go online.',
            style: TextStyle(color: palette.textSecondary, height: 1.4),
          ),
          _PermissionCard(
            icon: Icons.my_location_rounded,
            title: 'Background Location',
            subtitle: 'Required — keeps sharing your location while the app is minimized.',
            granted: _locationGranted,
            required: true,
            onEnable: _requestLocation,
          ),
          _PermissionCard(
            icon: Icons.battery_saver_rounded,
            title: 'Battery Optimization',
            subtitle: 'Recommended — stops Android from pausing location updates to save battery.',
            granted: _batteryGranted,
            required: false,
            onEnable: _requestBattery,
          ),
          _PermissionCard(
            icon: Icons.layers_rounded,
            title: 'Display Over Other Apps',
            subtitle: 'Recommended — shows a small status bubble when you switch to another app.',
            granted: _overlayGranted,
            required: false,
            onEnable: _requestOverlay,
          ),
          const SizedBox(height: 8),
          CommonPrimaryButton(
            label: 'Go Online',
            isLoading: _goingOnline,
            onPressed: _locationGranted ? _goOnline : null,
          ),
          if (!_locationGranted)
            Padding(
              padding: const EdgeInsets.only(top: 10),
              child: Text(
                'Background location is required to go online.',
                textAlign: TextAlign.center,
                style: TextStyle(color: palette.error, fontSize: 12),
              ),
            ),
        ],
      ),
    );
  }
}

class _PermissionCard extends StatelessWidget {
  const _PermissionCard({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.granted,
    required this.required,
    required this.onEnable,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final bool granted;
  final bool required;
  final VoidCallback onEnable;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppCard(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 40,
            height: 40,
            decoration: BoxDecoration(
              color: (granted ? palette.success : palette.primary).withValues(alpha: 0.10),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(icon, color: granted ? palette.success : palette.primary, size: 20),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(
                    color: palette.textPrimary,
                    fontWeight: FontWeight.w800,
                    fontSize: 14,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  subtitle,
                  style: TextStyle(color: palette.textSecondary, fontSize: 12, height: 1.35),
                ),
              ],
            ),
          ),
          const SizedBox(width: 8),
          granted
              ? Icon(Icons.check_circle_rounded, color: palette.success, size: 22)
              : OutlinedButton(
                  onPressed: onEnable,
                  style: OutlinedButton.styleFrom(
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                    minimumSize: Size.zero,
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  ),
                  child: const Text('Enable', style: TextStyle(fontSize: 12)),
                ),
        ],
      ),
    );
  }
}
