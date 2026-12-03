import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../features/auth/presentation/screens/login_screen.dart';
import '../../../features/auth/presentation/screens/email_login_screen.dart';
import '../../../features/auth/presentation/screens/otp_screen.dart';
import '../../../features/auth/presentation/screens/register_screen.dart';
import '../../../features/cab_booking/presentation/screens/booking_confirmation_screen.dart';
import '../../../features/cab_booking/place_search_constants.dart';
import '../../../features/cab_booking/presentation/screens/chat_screen.dart';
import '../../../features/cab_booking/presentation/screens/choose_on_map_screen.dart';
import '../../../features/cab_booking/presentation/screens/place_search_screen.dart';
import '../../../features/cab_booking/presentation/screens/confirm_details_screen.dart';
import '../../../features/cab_booking/presentation/screens/driver_feedback_screen.dart';
import '../../../features/cab_booking/presentation/screens/live_navigation_screen.dart';
import '../../../features/cab_booking/presentation/screens/locate_driver_screen.dart';
import '../../../features/cab_booking/presentation/screens/my_trips_screen.dart';
import '../../../features/cab_booking/presentation/screens/pickup_map_screen.dart';
import '../../../features/cab_booking/presentation/screens/ride_screen.dart';
import '../../../features/cab_booking/presentation/screens/vehicle_screen.dart';
import '../../../features/corporate/presentation/screens/corporate_account_screen.dart';
import '../../../features/payment/presentation/screens/split_fare_screen.dart';
import '../../../features/home/presentation/screens/home_screen.dart';
import '../../../features/notifications/notification_inbox_screen.dart';
import '../../../features/onboarding/presentation/screens/onboarding_form_screen.dart';
import '../../../features/offers/presentation/screens/live_offers_screen.dart';
import '../../../features/payment/presentation/screens/add_money_screen.dart';
import '../../../features/profile/presentation/screens/appearance_screen.dart';
import '../../../features/profile/presentation/screens/bookings_dashboard_screen.dart';
import '../../../features/profile/presentation/screens/contact_support_screen.dart';
import '../../../features/profile/presentation/screens/delete_account_confirmation_screen.dart';
import '../../../features/profile/presentation/screens/edit_profile_screen.dart';
import '../../../features/profile/presentation/screens/faq_screen.dart';
import '../../../features/profile/presentation/screens/profile_screen.dart';
import '../../../features/profile/presentation/screens/profile_overview_screen.dart';
import '../../../features/profile/presentation/screens/support_center_screen.dart';
import '../../../features/profile/presentation/screens/privacy_security_screen.dart';
import '../../../features/profile/presentation/screens/safety_center_screen.dart';
import '../../../features/profile/presentation/screens/saved_places_screen.dart';
import '../../../features/profile/presentation/screens/terms_conditions_screen.dart';
import '../../../features/profile/presentation/screens/trusted_contacts_screen.dart';
import '../../../features/profile/presentation/screens/wallet_screen.dart';
import '../../../features/splash/presentation/screens/onboarding_screen.dart';
import '../../../features/support/presentation/screens/my_tickets_screen.dart';
import '../../../features/support/presentation/screens/ticket_thread_screen.dart';
import '../../../features/support/support_constants.dart';
import '../../../features/wallet_credits/presentation/screens/credits_screen.dart';
import '../../../features/wallet_credits/wallet_credits_constants.dart';
import '../../../features/splash/presentation/screens/splash_screen.dart';
import '../../auth/providers/auth_provider.dart';
import '../notifications/in_app_notification_store.dart';
import '../theme/app_theme.dart';
import '../widgets/app_ui.dart';

final appNavigatorKeyProvider = Provider<GlobalKey<NavigatorState>>(
  (ref) => GlobalKey<NavigatorState>(),
);

final appRouterProvider = Provider<GoRouter>((ref) {
  return GoRouter(
    navigatorKey: ref.read(appNavigatorKeyProvider),
    initialLocation: '/splash',
    redirect: (context, state) {
      final authed = ref.read(authStateProvider).isAuthenticated;
      final location = state.matchedLocation;
      final authRoute =
          location == '/login' ||
          location == '/email-login' ||
          location == '/otp' ||
          location == '/register';
      final isProtected = _protectedRoutes.contains(location) ||
          _protectedPrefixes.any((p) => location.startsWith(p));
      if (!authed && isProtected) return '/login';
      if (authed && authRoute) return '/home';
      return null;
    },
    routes: [
      GoRoute(path: '/splash', builder: (_, __) => const SplashScreen()),
      GoRoute(
          path: '/onboarding', builder: (_, __) => const OnboardingScreen()),
      GoRoute(path: '/login', builder: (_, __) => const LoginScreen()),
      GoRoute(
          path: '/email-login',
          builder: (_, __) => const EmailLoginScreen()),
      GoRoute(path: '/register', builder: (_, __) => const RegisterScreen()),
      GoRoute(path: '/otp', builder: (_, __) => const OtpScreen()),
      // Reached right after registration (see RegisterScreen) with a submission already
      // created — deliberately not named "/onboarding", which is already the first-launch
      // intro-carousel route above. Not in _protectedRoutes: registration doesn't establish a
      // session (no token yet, same as OTP screens), so the auth guard would otherwise bounce
      // straight to /login before this ever renders.
      GoRoute(
        path: '/kyc-onboarding',
        builder: (context, state) {
          final extra = state.extra as Map<String, dynamic>? ?? {};
          return OnboardingFormScreen(
            onboardingType: extra['type'] as String? ?? 'CUSTOMER',
            submissionId: extra['submissionId'] as String? ?? '',
            // Approved only means a real account exists now (AccountProvisioningService on the
            // backend) -- anything else (still under review, or needs another pass) goes back to
            // RegisterScreen, which resumes from the same persisted submissionId.
            onFinished: (result) => context.go(result.status == 'APPROVED' ? '/login' : '/register'),
          );
        },
      ),
      ShellRoute(
        builder: (context, state, child) => _AppShell(child: child),
        routes: [
          GoRoute(path: '/home', builder: (_, __) => const HomeScreen()),
          GoRoute(
              path: '/bookings',
              builder: (_, __) => const BookingsDashboardScreen()),
          GoRoute(
              path: '/support',
              builder: (_, __) => const SupportCenterScreen()),
          GoRoute(path: '/profile', builder: (_, __) => const ProfileScreen()),
        ],
      ),
      GoRoute(path: '/my-trips', builder: (_, __) => const MyTripsScreen()),
      GoRoute(path: '/offers', builder: (_, __) => const LiveOffersScreen()),
      // The old combined "Plan your ride" form is gone; its deep links open the destination search (contract 9.3).
      GoRoute(path: '/book-ride', builder: (_, __) => const PlaceSearchScreen(mode: PlaceMode.drop, newTrip: true)),
      GoRoute(
          path: PlaceRoutes.placeSearch,
          builder: (_, state) =>
              PlaceSearchScreen(
                  mode: PlaceMode.fromQuery(state.uri.queryParameters['mode']),
                  newTrip: state.uri.queryParameters.containsKey(PlaceRoutes.newTripParam))),
      GoRoute(
          path: PlaceRoutes.chooseOnMap,
          builder: (_, state) =>
              ChooseOnMapScreen(mode: PlaceMode.fromQuery(state.uri.queryParameters['mode']))),
      GoRoute(path: '/pickup-map', builder: (_, __) => const PickupMapScreen()),
      GoRoute(path: '/drop-location', builder: (_, __) => const PlaceSearchScreen(mode: PlaceMode.drop, newTrip: true)),
      GoRoute(
          path: '/vehicle-select', builder: (_, __) => const VehicleScreen()),
      GoRoute(
          path: '/confirm-details',
          builder: (_, __) => const ConfirmDetailsScreen()),
      GoRoute(
          path: '/locate-driver',
          builder: (_, __) => const LocateDriverScreen()),
      GoRoute(path: '/ride-active', builder: (_, __) => const RideScreen()),
      GoRoute(
          path: '/live-navigation',
          builder: (_, __) => const LiveNavigationScreen()),
      GoRoute(
          path: '/booking-confirmation',
          builder: (_, __) => const BookingConfirmationScreen()),
      GoRoute(
          path: '/driver-feedback',
          builder: (_, __) => const DriverFeedbackScreen()),
      GoRoute(
        path: '/chat/:rideId',
        builder: (context, state) => ChatScreen(
          rideId: state.pathParameters['rideId'] ?? '',
          currentUserId: state.uri.queryParameters['userId'] ?? '',
          otherPartyName: state.uri.queryParameters['driverName'] ?? 'Driver',
        ),
      ),
      GoRoute(
        path: '/notifications',
        builder: (_, __) => const NotificationInboxScreen(),
      ),
      GoRoute(
        path: '/split-fare',
        builder: (context, state) {
          final extra = state.extra as Map<String, dynamic>? ?? {};
          return SplitFareScreen(extra: extra);
        },
      ),
      GoRoute(
          path: '/corporate-account',
          builder: (_, __) => const CorporateAccountScreen()),
      GoRoute(
          path: '/trusted-contacts',
          builder: (_, __) => const TrustedContactsScreen()),
      GoRoute(
          path: '/edit-profile', builder: (_, __) => const EditProfileScreen()),
      GoRoute(path: '/add-money', builder: (_, __) => const AddMoneyScreen()),
      GoRoute(path: '/wallet', builder: (_, __) => const WalletScreen()),
      GoRoute(
          path: WalletCreditsRoutes.credits,
          builder: (_, __) => const CreditsScreen()),
      GoRoute(
          path: '/appearance', builder: (_, __) => const AppearanceScreen()),
      GoRoute(
          path: '/safety',
          builder: (_, __) => const SafetyCenterScreen()),
      GoRoute(path: '/faq', builder: (_, __) => const FaqScreen()),
      GoRoute(
          path: '/delete-account',
          builder: (_, __) => const DeleteAccountConfirmationScreen()),
      GoRoute(
          path: '/contact-us',
          builder: (_, __) => const ContactSupportScreen()),
      GoRoute(
          path: SupportRoutes.myTickets,
          builder: (_, __) => const MyTicketsScreen()),
      GoRoute(
        path: SupportRoutes.ticketThreadTemplate,
        builder: (context, state) => TicketThreadScreen(
          ticketId: state.pathParameters[SupportRoutes.ticketIdParam] ?? '',
        ),
      ),
      GoRoute(
          path: '/terms',
          builder: (_, __) => const TermsConditionsScreen()),
      GoRoute(
          path: '/profile-detail',
          builder: (_, __) => const ProfileOverviewScreen()),
      GoRoute(
          path: '/saved-places',
          builder: (_, __) => const SavedPlacesScreen()),
      GoRoute(
          path: '/privacy',
          builder: (_, __) => const PrivacySecurityScreen()),
      GoRoute(
          path: '/:section',
          redirect: (_, __) => '/home'),
    ],
  );
});

const _protectedPrefixes = {'/chat/', '${SupportRoutes.myTickets}/'};

const _protectedRoutes = {
  '/home',
  '/bookings',
  '/my-trips',
  '/profile',
  '/book-ride',
  '/pickup-map',
  '/drop-location',
  PlaceRoutes.placeSearch,
  PlaceRoutes.chooseOnMap,
  '/vehicle-select',
  '/confirm-details',
  '/locate-driver',
  '/ride-active',
  '/live-navigation',
  '/booking-confirmation',
  '/driver-feedback',
  '/notifications',
  '/trusted-contacts',
  '/split-fare',
  '/corporate-account',
  '/offers',
  '/edit-profile',
  '/add-money',
  '/wallet',
  WalletCreditsRoutes.credits,
  '/safety',
  '/support',
  '/faq',
  '/delete-account',
  '/contact-us',
  SupportRoutes.myTickets,
  '/terms',
  '/profile-detail',
  '/saved-places',
  '/privacy',
};

class _AppShell extends ConsumerStatefulWidget {
  const _AppShell({required this.child});

  final Widget child;

  static const _tabs = <({String path, String label, IconData icon})>[
    (path: '/home', label: 'Home', icon: Icons.home_outlined),
    (path: '/bookings', label: 'Bookings', icon: Icons.local_taxi_outlined),
    (path: '/support', label: 'Support', icon: Icons.help_outline_rounded),
    (path: '/profile', label: 'Profile', icon: Icons.person_outline),
  ];

  @override
  ConsumerState<_AppShell> createState() => _AppShellState();
}

class _AppShellState extends ConsumerState<_AppShell> {
  bool _exitSheetOpen = false;

  Future<void> _handleBack(String location) async {
    if (location != '/home') {
      context.go('/home');
      return;
    }
    if (_exitSheetOpen) return;
    _exitSheetOpen = true;
    final shouldExit = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.transparent,
      barrierColor: AppColors.black.withValues(alpha: 0.52),
      builder: (context) => const _ExitAppSheet(),
    );
    _exitSheetOpen = false;
    if (shouldExit == true) {
      await SystemNavigator.pop();
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(inAppNotificationsProvider, (previous, next) {
      if (!mounted || next.isEmpty) return;
      final previousId =
          previous == null || previous.isEmpty ? null : previous.first.id;
      final latest = next.first;
      if (latest.id == previousId) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('${latest.title}: ${latest.body}'),
          action: SnackBarAction(
            label: 'View',
            onPressed: () => context.push('/notifications'),
          ),
        ),
      );
    });

    final location = GoRouterState.of(context).matchedLocation;
    final index = _AppShell._tabs.indexWhere((tab) => tab.path == location);
    final showBottomNavigation = location != '/profile';
    final palette = context.palette;
    final shellSurface = palette.card;
    final shellBorder = palette.border;
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _handleBack(location);
      },
      child: Scaffold(
        resizeToAvoidBottomInset: false,
        body: widget.child,
        // No solid fill behind the floating pill — it now blends into
        // whatever background the current screen is already using instead
        // of forcing a separate white/black rectangle across the bottom.
        bottomNavigationBar: showBottomNavigation
            ? ColoredBox(
          color: AppColors.transparent,
          child: SafeArea(
            minimum: const EdgeInsets.fromLTRB(20, 0, 20, 12),
            child: Container(
              decoration: BoxDecoration(
                color: shellSurface,
                borderRadius: BorderRadius.circular(30),
                border: Border.all(color: shellBorder),
                boxShadow: [
                  BoxShadow(
                    color: AppColors.black.withValues(alpha: 0.09),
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
                    for (var i = 0; i < _AppShell._tabs.length; i++)
                      Expanded(
                        child: _NavBarItem(
                          icon: _AppShell._tabs[i].icon,
                          label: _AppShell._tabs[i].label,
                          selected: (index < 0 ? 0 : index) == i,
                          onTap: () => context.go(_AppShell._tabs[i].path),
                        ),
                      ),
                  ],
                ),
              ),
            ),
          ),
        )
            : null,
      ),
    );
  }
}

/// A tap target with an animated pill highlight behind the icon — replaces
/// the stock [BottomNavigationBar]'s flat color-swap with a small piece of
/// motion (the pill grows in, plus a haptic tick on tab change) so the nav
/// bar has its own bit of tactile feedback instead of an instant state
/// change.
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
      color: AppColors.transparent,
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
                  color: selected ? palette.primarySoft : AppColors.transparent,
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

class _ExitAppSheet extends StatelessWidget {
  const _ExitAppSheet();

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return SafeArea(
      top: false,
      child: Container(
        padding: const EdgeInsets.fromLTRB(24, 12, 24, 24),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 42,
              height: 4,
              decoration: BoxDecoration(
                color: palette.border,
                borderRadius: BorderRadius.circular(4),
              ),
            ),
            const SizedBox(height: 26),
            Container(
              width: 76,
              height: 76,
              decoration: BoxDecoration(
                color: AppColors.accentSoft,
                shape: BoxShape.circle,
              ),
              child: Icon(
                Icons.logout_rounded,
                color: AppColors.accent,
                size: 34,
              ),
            ),
            const SizedBox(height: 18),
            Text(
              'Exit App',
              style: Theme.of(context).textTheme.titleLarge,
            ),
            const SizedBox(height: 8),
            Text(
              'Are you sure you want to close the app?',
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                    color: palette.textSecondary,
                  ),
            ),
            const SizedBox(height: 26),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton(
                    onPressed: () => Navigator.pop(context, false),
                    child: Text('Cancel'),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: FilledButton(
                    onPressed: () => Navigator.pop(context, true),
                    child: Text('Exit'),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _NotificationsScreen extends ConsumerWidget {
  const _NotificationsScreen();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final notifications = ref.watch(inAppNotificationsProvider);

    void onBack() {
      if (context.canPop())
        context.pop();
      else
        context.go('/home');
    }

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) onBack();
      },
      child: Scaffold(
        backgroundColor: context.palette.background,
        body: Column(
          children: [
            _InAppNotifHeader(
              hasNotifications: notifications.isNotEmpty,
              onClear: () =>
                  ref.read(inAppNotificationsProvider.notifier).clear(),
              onBack: onBack,
            ),
            Expanded(
              child: notifications.isEmpty
                  ? const AppEmptyState(
                      icon: Icons.notifications_none_rounded,
                      title: 'No notifications',
                      subtitle: 'Ride updates will appear here',
                    )
                  : ListView.separated(
                      keyboardDismissBehavior:
                          ScrollViewKeyboardDismissBehavior.onDrag,
                      physics: const AlwaysScrollableScrollPhysics(),
                      padding: const EdgeInsets.all(16),
                      itemCount: notifications.length,
                      separatorBuilder: (_, __) => const Divider(height: 1),
                      itemBuilder: (context, index) {
                        final item = notifications[index];
                        return ListTile(
                          leading: CircleAvatar(
                            backgroundColor:
                                AppColors.primary.withValues(alpha: 0.10),
                            child: Icon(Icons.notifications_outlined,
                                color: AppColors.primary, size: 20),
                          ),
                          title: Text(item.title,
                              style:
                                  TextStyle(fontWeight: FontWeight.w700)),
                          subtitle: Text(item.body),
                          trailing: Text(
                            TimeOfDay.fromDateTime(item.createdAt)
                                .format(context),
                            style: TextStyle(
                                fontSize: 12, color: context.palette.textMuted),
                          ),
                        );
                      },
                    ),
            ),
          ],
        ),
      ),
    );
  }
}

class _InAppNotifHeader extends StatelessWidget {
  const _InAppNotifHeader({
    required this.hasNotifications,
    required this.onClear,
    required this.onBack,
  });

  final bool hasNotifications;
  final VoidCallback onClear;
  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [AppColors.primaryDark, AppColors.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
          child: Row(
            children: [
              GestureDetector(
                onTap: onBack,
                child: Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: AppColors.white.withValues(alpha: 0.15),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(Icons.arrow_back_rounded,
                      color: AppColors.white, size: 18),
                ),
              ),
              const SizedBox(width: 12),
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  color: AppColors.white.withValues(alpha: 0.15),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(Icons.notifications_rounded,
                    color: AppColors.white, size: 20),
              ),
              const SizedBox(width: 10),
              const Expanded(
                child: Text(
                  'Notifications',
                  style: TextStyle(
                    color: AppColors.white,
                    fontSize: 16,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              if (hasNotifications)
                GestureDetector(
                  onTap: onClear,
                  child: Container(
                    padding:
                        const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    decoration: BoxDecoration(
                      color: AppColors.white.withValues(alpha: 0.15),
                      borderRadius: BorderRadius.circular(8),
                      border: Border.all(
                          color: AppColors.white.withValues(alpha: 0.20)),
                    ),
                    child: Text(
                      'Clear all',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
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
