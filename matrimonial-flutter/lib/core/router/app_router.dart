import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/account/presentation/screens/language_settings_screen.dart';
import '../../features/account/presentation/screens/notification_preferences_screen.dart';
import '../../features/account/presentation/screens/phone_verification_screen.dart';
import '../../features/account/presentation/screens/settings_screen.dart';
import '../../features/auth/domain/auth_models.dart';
import '../../features/auth/presentation/screens/email_login_screen.dart';
import '../../features/auth/presentation/screens/login_screen.dart';
import '../../features/auth/presentation/screens/otp_screen.dart';
import '../../features/auth/presentation/screens/register_screen.dart';
import '../../features/auth/providers/auth_session_provider.dart';
import '../../features/agent_feedback/presentation/screens/my_agent_screen.dart';
import '../../features/engagement/presentation/screens/agent_requests_screen.dart';
import '../../features/engagement/providers/engagement_providers.dart';
import '../../features/favorites/presentation/screens/favorites_screen.dart';
import '../../features/home/presentation/screens/home_screen.dart';
import '../../features/matches/presentation/screens/matches_screen.dart';
import '../../features/interest/presentation/screens/interests_screen.dart';
import '../../features/messaging/presentation/screens/chat_screen.dart';
import '../../features/messaging/presentation/screens/conversations_screen.dart';
import '../../features/payments/presentation/screens/payment_history_screen.dart';
import '../../features/payments/presentation/screens/payment_result_screen.dart';
import '../../features/monetization/presentation/screens/subscription_plans_screen.dart';
import '../../features/notifications/presentation/screens/notification_inbox_screen.dart';
import '../../features/profile/domain/profile.dart';
import '../../features/profile/presentation/screens/blocked_profiles_screen.dart';
import '../../features/profile/presentation/screens/edit_profile_screen.dart';
import '../../features/profile/presentation/screens/my_profile_screen.dart';
import '../../features/profile/presentation/screens/preferences_screen.dart';
import '../../features/profile/presentation/screens/profile_detail_screen.dart';
import '../../features/profile/presentation/screens/referrals_screen.dart';
import '../../features/profile/presentation/screens/viewers_screen.dart';
import '../../features/help/presentation/screens/help_screen.dart';
import '../../features/profile/providers/my_profile_provider.dart';
import '../../features/search/presentation/screens/search_screen.dart';
import '../../features/splash/presentation/screens/onboarding_screen.dart';
import '../../features/splash/presentation/screens/splash_screen.dart';
import '../../features/splash/providers/onboarding_provider.dart';
import '../../features/success_stories/presentation/screens/submit_success_story_screen.dart';
import '../../features/success_stories/presentation/screens/success_stories_screen.dart';
import '../../features/wallet_credits/presentation/screens/credits_screen.dart';
import '../theme/app_theme.dart';
import 'app_transitions.dart';
import 'route_names.dart';

class _AuthRefreshNotifier extends ChangeNotifier {
  bool _profileListenerAttached = false;

  _AuthRefreshNotifier(Ref ref) {
    ref.listen(authSessionProvider, (previous, next) => notifyListeners());
    ref.listen(onboardingSeenProvider, (previous, next) => notifyListeners());
    ref.listen(
      splashMinDurationProvider,
      (previous, next) => notifyListeners(),
    );

    // myProfileControllerProvider must not be watched before login — it
    // hits an auth-required endpoint, and an unauthenticated 401 from it
    // would trip the global unauthorized handler at app boot. Attach the
    // listener only once a session actually exists (on cold boot with a
    // stored token, and again on every fresh login).
    void attachProfileListenerIfAuthed() {
      if (_profileListenerAttached) return;
      final authed = ref.read(authSessionProvider).value ?? false;
      if (!authed) return;
      _profileListenerAttached = true;
      ref.listen(
        myProfileControllerProvider,
        (previous, next) => notifyListeners(),
      );
    }

    attachProfileListenerIfAuthed();
    ref.listen(
      currentEngagementPolicyProvider,
      (previous, next) => notifyListeners(),
    );
    ref.listen(
      authSessionProvider,
      (previous, next) => attachProfileListenerIfAuthed(),
    );
  }
}

// Sign-in (mobile, then OTP) and registration are all reached while signed out.
const _authRoutes = {'/login', '/email-login', '/otp', '/register'};

final appRouterProvider = Provider<GoRouter>((ref) {
  final refreshNotifier = _AuthRefreshNotifier(ref);
  ref.onDispose(refreshNotifier.dispose);

  return GoRouter(
    initialLocation: '/splash',
    refreshListenable: refreshNotifier,
    redirect: (context, state) {
      final splashDelayAsync = ref.read(splashMinDurationProvider);
      final onboardingAsync = ref.read(onboardingSeenProvider);
      final authAsync = ref.read(authSessionProvider);
      final location = state.matchedLocation;

      if (splashDelayAsync.isLoading ||
          onboardingAsync.isLoading ||
          authAsync.isLoading) {
        return location == '/splash' ? null : '/splash';
      }

      final onboardingSeen = onboardingAsync.value ?? false;
      if (!onboardingSeen) {
        return location == '/onboarding' ? null : '/onboarding';
      }

      final authed = authAsync.value ?? false;
      final onAuthRoute = _authRoutes.contains(location);

      if (location == '/onboarding') return authed ? '/home' : '/login';
      if (authed && (onAuthRoute || location == '/splash')) return '/home';
      if (!authed && !onAuthRoute) return '/login';

      // Agent-led mode has no direct messaging: a stale tab, deep link or push
      // tap lands on the interests area instead.
      final policy = ref.read(currentEngagementPolicyProvider);
      if (!policy.chatAllowed &&
          (location == RouteNames.messages || location.startsWith('/chat/'))) {
        return RouteNames.interests;
      }

      return null;
    },
    routes: [
      GoRoute(
        path: RouteNames.splash,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const SplashScreen()),
      ),
      GoRoute(
        path: RouteNames.intro,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const OnboardingScreen()),
      ),
      GoRoute(
        path: RouteNames.login,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const LoginScreen()),
      ),
      GoRoute(
        path: RouteNames.register,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const RegisterScreen()),
      ),
      GoRoute(
        path: RouteNames.otp,
        pageBuilder: (_, state) {
          // `extra` is lost on a web reload: with no number there is nothing
          // to verify, so fall back to entering it again.
          final target = state.extra;
          return fadeSlidePage(
            state: state,
            child: target is OtpTarget
                ? OtpScreen(target: target)
                : const LoginScreen(),
          );
        },
      ),
      GoRoute(
        path: RouteNames.emailLogin,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const EmailLoginScreen()),
      ),
      ShellRoute(
        builder: (context, state, child) => _AppShell(child: child),
        routes: [
          GoRoute(
            path: RouteNames.home,
            pageBuilder: (_, state) =>
                fadeTabPage(state: state, child: const HomeScreen()),
          ),
          GoRoute(
            path: RouteNames.search,
            pageBuilder: (_, state) =>
                fadeTabPage(state: state, child: const SearchScreen()),
          ),
          GoRoute(
            path: RouteNames.interests,
            pageBuilder: (_, state) =>
                fadeTabPage(state: state, child: const InterestsScreen()),
          ),
          GoRoute(
            path: RouteNames.messages,
            pageBuilder: (_, state) =>
                fadeTabPage(state: state, child: const ConversationsScreen()),
          ),
          GoRoute(
            path: RouteNames.profile,
            pageBuilder: (_, state) =>
                fadeTabPage(state: state, child: const MyProfileScreen()),
          ),
        ],
      ),
      GoRoute(
        path: RouteNames.profileEdit,
        pageBuilder: (context, state) => fadeSlidePage(
          state: state,
          // `extra` is not part of the URL, so it is null after a web reload or
          // any push that forgets to pass it. Falling back to the loaded
          // profile matters twice over: without it the form renders blank, and
          // the save handler takes its create() branch — turning "save my
          // edits" into an attempt to create a second profile.
          // `extra` is either a bare MyProfile (older call sites) or a
          // {profile, step} map from a section pencil. Either way it is not
          // part of the URL, so it is null after a web reload — falling back to
          // the loaded profile keeps the form populated and, critically, keeps
          // the save handler on its update branch instead of trying to create a
          // second profile.
          child: EditProfileScreen(
            existing:
                (state.extra is Map
                    ? (state.extra as Map)['profile'] as MyProfile?
                    : state.extra as MyProfile?) ??
                ref.read(myProfileControllerProvider).value,
            initialStep: state.extra is Map
                ? ((state.extra as Map)['step'] as int? ?? 0)
                : 0,
          ),
        ),
      ),
      GoRoute(
        path: RouteNames.profileDetail,
        pageBuilder: (context, state) => fadeSlidePage(
          state: state,
          child: ProfileDetailScreen(
            profileId: state.pathParameters['profileId']!,
          ),
        ),
      ),
      GoRoute(
        path: RouteNames.chat,
        pageBuilder: (context, state) {
          final extra = state.extra as Map<String, dynamic>? ?? {};
          return fadeSlidePage(
            state: state,
            child: ChatScreen(
              otherProfileId: state.pathParameters['profileId']!,
              otherProfileName: extra['otherProfileName'] as String? ?? 'Chat',
            ),
          );
        },
      ),
      GoRoute(
        path: RouteNames.notifications,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const NotificationInboxScreen()),
      ),
      GoRoute(
        path: RouteNames.settings,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const SettingsScreen()),
      ),
      GoRoute(
        path: RouteNames.settingsBlocked,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const BlockedProfilesScreen()),
      ),
      GoRoute(
        path: RouteNames.settingsVerifyPhone,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const PhoneVerificationScreen()),
      ),
      GoRoute(
        path: RouteNames.settingsNotificationPreferences,
        pageBuilder: (_, state) => fadeSlidePage(
          state: state,
          child: const NotificationPreferencesScreen(),
        ),
      ),
      GoRoute(
        path: RouteNames.settingsLanguage,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const LanguageSettingsScreen()),
      ),
      GoRoute(
        path: RouteNames.help,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const HelpScreen()),
      ),
      GoRoute(
        path: RouteNames.preferences,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const PreferencesScreen()),
      ),
      GoRoute(
        path: RouteNames.referrals,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const ReferralsScreen()),
      ),
      GoRoute(
        path: RouteNames.favorites,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const FavoritesScreen()),
      ),
      GoRoute(
        path: RouteNames.agentRequests,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const AgentRequestsScreen()),
      ),
      GoRoute(
        path: RouteNames.viewers,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const ViewersScreen()),
      ),
      GoRoute(
        // Credit packs are discontinued; old links land on the wallet.
        path: RouteNames.legacyCredits,
        redirect: (_, _) => RouteNames.walletCredits,
      ),
      GoRoute(
        path: RouteNames.walletCredits,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const CreditsScreen()),
      ),
      GoRoute(
        path: RouteNames.subscription,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const SubscriptionPlansScreen()),
      ),
      GoRoute(
        path: RouteNames.matches,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const MatchesScreen()),
      ),
      GoRoute(
        path: RouteNames.payments,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const PaymentHistoryScreen()),
      ),
      // Keyed by transaction id alone so a purchase can be reopened — and, if
      // its confirm never landed, repaired — from a cold start.
      GoRoute(
        path: RouteNames.paymentResult,
        pageBuilder: (_, state) => fadeSlidePage(
          state: state,
          child: PaymentResultScreen(
            transactionId: state.pathParameters['transactionId']!,
          ),
        ),
      ),
      GoRoute(
        path: RouteNames.myAgent,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const MyAgentScreen()),
      ),
      GoRoute(
        path: RouteNames.successStories,
        pageBuilder: (_, state) =>
            fadeSlidePage(state: state, child: const SuccessStoriesScreen()),
      ),
      GoRoute(
        path: RouteNames.successStoriesSubmit,
        pageBuilder: (_, state) => fadeSlidePage(
          state: state,
          child: const SubmitSuccessStoryScreen(),
        ),
      ),
    ],
  );
});

class _AppShell extends ConsumerWidget {
  const _AppShell({required this.child});

  final Widget child;

  static const _tabs = <({String path, String label, IconData icon})>[
    (path: RouteNames.home, label: 'Home', icon: PhosphorIconsBold.house),
    (
      path: RouteNames.search,
      label: 'Search',
      icon: PhosphorIconsBold.magnifyingGlass,
    ),
    (
      path: RouteNames.interests,
      label: 'Interests',
      icon: PhosphorIconsBold.heart,
    ),
    (
      path: RouteNames.messages,
      label: 'Messages',
      icon: PhosphorIconsBold.chatCircle,
    ),
    (path: RouteNames.profile, label: 'Profile', icon: PhosphorIconsBold.user),
  ];

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final location = GoRouterState.of(context).matchedLocation;
    // Watching here also loads the engagement policy as soon as the signed-in
    // shell appears. Agent-led mode drops the Messages tab.
    final chatAllowed = ref.watch(currentEngagementPolicyProvider).chatAllowed;
    final tabs = [
      for (final tab in _tabs)
        if (chatAllowed || tab.path != RouteNames.messages) tab,
    ];
    final index = tabs.indexWhere((tab) => tab.path == location);
    final palette = context.palette;

    return Scaffold(
      body: child,
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(20, 0, 20, 12),
        child: Container(
          height: 66,
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(28),
            boxShadow: [
              BoxShadow(
                color: AppColors.kumkumDark.withValues(alpha: 0.16),
                blurRadius: 24,
                offset: const Offset(0, 10),
              ),
            ],
          ),
          clipBehavior: Clip.antiAlias,
          child: Row(
            children: [
              for (var i = 0; i < tabs.length; i++)
                Expanded(
                  child: _NavTabButton(
                    icon: tabs[i].icon,
                    label: tabs[i].label,
                    selected: i == index,
                    onTap: () => context.go(tabs[i].path),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _NavTabButton extends StatelessWidget {
  const _NavTabButton({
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
    final color = selected ? palette.kumkum : palette.textMuted;
    return InkWell(
      onTap: onTap,
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          AnimatedContainer(
            duration: const Duration(milliseconds: 200),
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 5),
            decoration: BoxDecoration(
              color: selected ? palette.pasupuSoft : Colors.transparent,
              borderRadius: BorderRadius.circular(16),
            ),
            child: Icon(icon, color: color, size: 22),
          ),
          const SizedBox(height: 3),
          Text(
            label,
            style: TextStyle(
              fontSize: 11,
              color: color,
              fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ],
      ),
    );
  }
}
