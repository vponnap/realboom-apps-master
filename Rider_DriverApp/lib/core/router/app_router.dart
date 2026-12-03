import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/auth/presentation/screens/login_screen.dart';
import '../../features/auth/presentation/screens/otp_screen.dart';
import '../../features/auth/presentation/screens/pending_approval_screen.dart';
import '../../features/auth/presentation/screens/registration_screen.dart';
import '../../features/auth/providers/auth_provider.dart';
import '../../features/dashboard/presentation/screens/background_tracking_setup_screen.dart';
import '../../features/dashboard/presentation/screens/dashboard_screen.dart';
import '../../features/dashboard/presentation/screens/ride_request_dialog.dart';
import '../../features/dashboard/presentation/screens/ride_requests_screen.dart';
import '../../features/more/presentation/screens/earnings_screen.dart';
import '../../features/more/presentation/screens/driver_performance_screen.dart';
import '../../features/more/presentation/screens/kyc_screen.dart';
import '../../features/more/presentation/screens/more_screen.dart';
import '../../features/more/presentation/screens/notifications_screen.dart';
import '../../features/more/presentation/screens/shifts_screen.dart';
import '../../features/more/presentation/screens/simple_detail_screen.dart';
import '../../features/more/presentation/screens/support_screen.dart';
import '../../features/incentive/presentation/screens/incentives_screen.dart';
import '../../features/more/presentation/screens/wallet_screen.dart';
import '../../features/profile/presentation/screens/edit_profile_screen.dart';
import '../../features/profile/presentation/screens/email_verification_screen.dart';
import '../../features/profile/presentation/screens/profile_screen.dart';
import '../../features/splash/presentation/screens/onboarding_screen.dart';
import '../../features/subscription/presentation/screens/my_subscription_screen.dart';
import '../../features/subscription/subscription_constants.dart';
import '../../features/support/domain/support_models.dart';
import '../../features/support/presentation/screens/my_tickets_screen.dart';
import '../../features/support/presentation/screens/raise_ticket_screen.dart';
import '../../features/support/presentation/screens/ticket_thread_screen.dart';
import '../../features/support/presentation/support_strings.dart';
import '../../features/splash/presentation/screens/splash_screen.dart';
import '../../features/trips/domain/ride_request.dart';
import '../../features/trips/presentation/ride_cancellation_guard.dart';
import '../../features/trips/domain/booking_details.dart';
import '../../features/trips/presentation/screens/chat_screen.dart';
import '../../features/trips/presentation/screens/live_trip_screen.dart';
import '../../features/trips/presentation/screens/my_rides_screen.dart';
import '../../features/trips/presentation/screens/start_trip_screen.dart';
import '../../features/trips/presentation/screens/trip_details_screen.dart';
import '../../features/trips/presentation/screens/trip_summary_screen.dart';
import '../notifications/ride_sound_player.dart';
import '../notifications/in_app_notification_store.dart';
import '../socket/driver_socket_service.dart';
import '../theme/app_theme.dart';

final appNavigatorKeyProvider = Provider<GlobalKey<NavigatorState>>(
  (ref) => GlobalKey<NavigatorState>(),
);

final appRouterProvider = Provider<GoRouter>((ref) {
  return GoRouter(
    navigatorKey: ref.read(appNavigatorKeyProvider),
    initialLocation: '/splash',
    redirect: (context, state) {
      final auth = ref.read(authStateProvider);
      final authed = auth.isAuthenticated;
      final location = state.matchedLocation;
      final authRoute =
          location == '/login' || location == '/otp' || location == '/register';
      if (!authed &&
          (_protectedRoutes.contains(location) ||
              location.startsWith('/detail/') ||
              location.startsWith('/my-rides/') ||
              location.startsWith('/support/'))) {
        return '/login';
      }
      // Gate ride-operational screens (not settings/profile/support/documents)
      // behind KYC approval — a driver mid-review or declined shouldn't be
      // able to go online or accept rides, but should still reach the
      // upload-documents screen and profile/support from there.
      if (authed &&
          (auth.isOnboardingPending || auth.isOnboardingRejected) &&
          (_onboardingGatedRoutes.contains(location) ||
              location.startsWith('/my-rides/'))) {
        return '/pending-approval';
      }
      if (authed && authRoute) return '/dashboard';
      return null;
    },
    routes: [
      GoRoute(path: '/splash', builder: (_, __) => const SplashScreen()),
      GoRoute(path: '/onboarding', builder: (_, __) => const OnboardingScreen()),
      GoRoute(path: '/login', builder: (_, __) => const LoginScreen()),
      GoRoute(
        path: '/otp',
        builder: (_, state) {
          final extra = state.extra;
          if (extra is Map) {
            return OtpScreen(
              phone: extra['phone']?.toString(),
              email: extra['email']?.toString(),
            );
          }
          return OtpScreen(phone: extra?.toString());
        },
      ),
      GoRoute(path: '/register', builder: (_, __) => const RegistrationScreen()),
      GoRoute(
        path: '/pending-approval',
        builder: (_, __) => const PendingApprovalScreen(),
      ),
      ShellRoute(
        builder: (context, state, child) => DriverShell(child: child),
        routes: [
          GoRoute(path: '/dashboard', builder: (_, __) => const DashboardScreen()),
          GoRoute(
            path: '/ride-requests',
            builder: (_, __) => const RideRequestsScreen(),
          ),
          GoRoute(path: '/my-rides', builder: (_, __) => const MyRidesScreen()),
          GoRoute(path: '/profile', builder: (_, __) => const ProfileScreen()),
          GoRoute(path: '/more', builder: (_, __) => const MoreScreen()),
          GoRoute(path: '/detail/earnings', builder: (_, __) => const EarningsScreen()),
          GoRoute(path: '/detail/performance', builder: (_, __) => const DriverPerformanceScreen()),
          GoRoute(path: '/detail/wallet', builder: (_, __) => const WalletScreen()),
          GoRoute(path: '/detail/notifications', builder: (_, __) => const NotificationsScreen()),
          GoRoute(path: '/detail/shifts', builder: (_, __) => const ShiftsScreen()),
          GoRoute(path: '/detail/incentives', builder: (_, __) => const IncentivesScreen()),
          GoRoute(path: '/detail/kyc', builder: (_, __) => const KycScreen()),
          GoRoute(
            path: SubscriptionRoutes.mySubscription,
            builder: (_, __) => const MySubscriptionScreen(),
          ),
          GoRoute(path: '/detail/help', builder: (_, __) => const SupportScreen()),
          GoRoute(path: '/detail/support', builder: (_, __) => const SupportScreen()),
          GoRoute(
            path: '/detail/:kind',
            builder: (_, state) => SimpleDetailScreen(kind: state.pathParameters['kind'] ?? ''),
          ),
        ],
      ),
      GoRoute(
        path: '/my-rides/:id',
        builder: (_, state) => RideHistoryDetailScreen(
          booking: state.extra is BookingDetails ? state.extra! as BookingDetails : null,
        ),
      ),
      GoRoute(
        path: '/trip-details',
        builder: (_, state) => _guarded(state, (ride) => TripDetailsScreen(ride: ride)),
      ),
      GoRoute(
        path: '/start-trip',
        builder: (_, state) => _guarded(state, (ride) => StartTripScreen(ride: ride)),
      ),
      GoRoute(
        path: '/live-trip',
        builder: (_, state) => _guarded(state, (ride) => LiveTripScreen(ride: ride)),
      ),
      GoRoute(
        path: '/trip-summary',
        builder: (_, state) =>
            TripSummaryScreen(ride: state.extra is RideRequest ? state.extra! as RideRequest : null),
      ),
      GoRoute(path: '/edit-profile', builder: (_, __) => const EditProfileScreen()),
      GoRoute(path: '/verify-email', builder: (_, __) => const EmailVerificationScreen()),
      GoRoute(
        path: '/chat-ride',
        builder: (_, state) {
          final params = state.uri.queryParameters;
          return ChatScreen(
            rideId: params['rideId'] ?? '',
            customerName: params['customerName'] ?? 'Customer',
          );
        },
      ),
      GoRoute(
        path: '/enable-background-tracking',
        builder: (_, __) => const BackgroundTrackingSetupScreen(),
      ),
      // Top-level (outside DriverShell's ShellRoute) so it's reliably
      // reachable when pushed from a screen that also lives outside the
      // shell (e.g. the "Need help?" card on the ride-history detail
      // screen) — SupportScreen has no dependency on DriverShell, it
      // builds its own full Scaffold via DriverDetailScaffold.
      GoRoute(path: '/support', builder: (_, __) => const SupportScreen()),
      // Help desk tickets, top level for the same reason. "new" is declared
      // before ":ticketId" so it is not read as a ticket id.
      GoRoute(path: SupportRoutes.tickets, builder: (_, __) => const MyTicketsScreen()),
      GoRoute(
        path: SupportRoutes.newTicket,
        builder: (_, state) =>
            RaiseTicketScreen(initialRideId: state.uri.queryParameters[SupportRoutes.rideIdQuery]),
      ),
      GoRoute(
        path: SupportRoutes.ticketTemplate,
        builder: (_, state) => TicketThreadScreen(
          ticketId: state.pathParameters[SupportRoutes.ticketIdParam] ?? '',
          initialTicket: state.extra is SupportTicket ? state.extra! as SupportTicket : null,
        ),
      ),
    ],
  );
});

const _protectedRoutes = {
  '/edit-profile',
  '/verify-email',
  '/dashboard',
  '/my-rides',
  '/profile',
  '/more',
  '/ride-requests',
  '/trip-details',
  '/start-trip',
  '/live-trip',
  '/trip-summary',
  '/pending-approval',
  '/support',
};

/// Routes an unapproved driver is bounced away from — everything that lets
/// them go online, see ride requests, or run a trip. Profile/more/detail/*
/// (including upload-documents) stay reachable so they can act on the gate.
const _onboardingGatedRoutes = {
  '/dashboard',
  '/ride-requests',
  '/my-rides',
  '/trip-details',
  '/start-trip',
  '/live-trip',
  '/trip-summary',
};

class DriverShell extends ConsumerStatefulWidget {
  const DriverShell({super.key, required this.child});

  final Widget child;

  static const tabs = [
    (path: '/dashboard', label: 'Home', icon: Icons.home_outlined),
    (path: '/my-rides', label: 'Bookings', icon: Icons.receipt_long_outlined),
    (path: '/detail/help', label: 'Support', icon: Icons.help_outline_rounded),
    (path: '/profile', label: 'Profile', icon: Icons.person_outline),
  ];

  @override
  ConsumerState<DriverShell> createState() => _DriverShellState();
}

class _DriverShellState extends ConsumerState<DriverShell> {
  @override
  Widget build(BuildContext context) {
    ref.listen(
      driverSocketProvider.select((s) => s.requests),
      (prev, next) {
        if (!mounted) return;
        // One sheet per new offer; each closes itself (timeout, decline, taken, cancelled) and only itself.
        final newRides = presentNewRideOffers(context, prev, next);

        // Start alarm when the first new ride arrives; stop when queue empties.
        if (newRides.isNotEmpty) {
          RideSoundPlayer.instance.playRideRequestAlert();
        }
        if (next.isEmpty && (prev?.isNotEmpty ?? false)) {
          RideSoundPlayer.instance.stop();
        }
      },
    );
    ref.listen(inAppNotificationsProvider, (previous, next) {
      if (!mounted || next.isEmpty) return;
      final previousId =
          previous == null || previous.isEmpty ? null : previous.first.id;
      final latest = next.first;
      if (latest.id == previousId || latest.event == 'new_ride') return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('${latest.title}: ${latest.body}'),
          action: SnackBarAction(
            label: 'View',
            onPressed: () => context.push('/detail/notifications'),
          ),
        ),
      );
    });

    final location = GoRouterState.of(context).matchedLocation;
    final int index;
    if (location == '/ride-requests') {
      index = 0; // Home
    } else if (location == '/detail/help' || location == '/detail/support') {
      index = 2; // Support
    } else if (location.startsWith('/detail/') || location == '/more') {
      index = 3; // Profile
    } else {
      final i = DriverShell.tabs.indexWhere((tab) => tab.path == location);
      index = i < 0 ? 0 : i;
    }
    final palette = context.palette;
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Scaffold(
      resizeToAvoidBottomInset: false,
      body: FocusTraversalGroup(
        child: widget.child,
      ),
      bottomNavigationBar: ColoredBox(
        color: isDark ? Colors.black : Colors.white,
        child: SafeArea(
          minimum: const EdgeInsets.fromLTRB(20, 0, 20, 0),
          child: Container(
            decoration: BoxDecoration(
              color: palette.card,
              borderRadius: BorderRadius.circular(30),
              border: Border.all(color: palette.border),
              boxShadow: [
                BoxShadow(
                  color: Colors.black.withValues(alpha: 0.09),
                  blurRadius: 24,
                  offset: const Offset(0, 8),
                ),
              ],
            ),
            clipBehavior: Clip.antiAlias,
            child: SizedBox(
              height: 64,
              child: Row(
                children: [
                  for (var i = 0; i < DriverShell.tabs.length; i++)
                    Expanded(
                      child: _NavBarItem(
                        icon: DriverShell.tabs[i].icon,
                        label: DriverShell.tabs[i].label,
                        selected: index == i,
                        onTap: () => context.go(DriverShell.tabs[i].path),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// A tap target with an animated pill highlight behind the icon — replaces
/// the stock [BottomNavigationBar]'s flat color-swap with a small piece of
/// motion (the pill grows in, the icon scales on selection) so the nav bar
/// has its own bit of tactile feedback instead of an instant state change.
class _NavBarItem extends StatelessWidget {
  const _NavBarItem({
    required this.icon,
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final IconData icon;
  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: Colors.transparent,
      child: InkWell(
        onTap: () {
          if (!selected) HapticFeedback.selectionClick();
          onTap();
        },
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 6),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              AnimatedContainer(
                duration: const Duration(milliseconds: 220),
                curve: Curves.easeOutCubic,
                padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
                decoration: BoxDecoration(
                  color: selected ? palette.primarySoft : Colors.transparent,
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Icon(
                  icon,
                  size: 22,
                  color: selected ? palette.primary : palette.textMuted,
                ),
              ),
              const SizedBox(height: 3),
              AnimatedDefaultTextStyle(
                duration: const Duration(milliseconds: 220),
                style: TextStyle(
                  fontSize: 12,
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                  color: selected ? palette.primary : palette.textMuted,
                ),
                child: Text(label),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// A trip screen that closes itself when the customer cancels its ride (item: driver screen never left a cancelled ride).
Widget _guarded(GoRouterState state, Widget Function(RideRequest? ride) build) {
  final ride = state.extra is RideRequest ? state.extra! as RideRequest : null;
  return RideCancellationGuard(rideId: ride?.rideId, child: build(ride));
}
