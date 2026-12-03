import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../domain/quick_action_layout.dart';
import '../../../../core/router/route_names.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../demand/presentation/widgets/ask_for_service_card.dart';
import '../../../interest/domain/interest.dart';
import '../../../matches/providers/matches_providers.dart';
import '../../../engagement/providers/engagement_providers.dart';
import '../../../messaging/providers/conversation_providers.dart';
import '../../domain/journey_step.dart';
import '../widgets/activation_pending_banner.dart';
import '../widgets/journey_card.dart';
import '../widgets/journey_tracker.dart';
import '../../../interest/providers/interest_providers.dart';
import '../../../profile/presentation/widgets/account_avatar_button.dart';
import '../../../monetization/providers/feature_flags_provider.dart';
import '../../../profile/providers/my_profile_provider.dart';
import '../../../search/presentation/widgets/profile_result_card.dart';
import '../../../search/providers/search_controller.dart';

class HomeScreen extends ConsumerWidget {
  const HomeScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final paymentsEnabled =
        ref.watch(onlinePaymentsEnabledProvider).value ?? false;
    final myProfileAsync = ref.watch(myProfileControllerProvider);
    final hasProfile = myProfileAsync.value != null;
    final firstName = myProfileAsync.value?.fullName.split(' ').first;
    final matchCount = ref.watch(suggestedMatchesProvider).value?.length;
    final pendingInterestCount = ref
        .watch(receivedInterestsProvider(InterestStatus.pending))
        .value
        ?.length;

    // Everything the next-step card needs. Each falls back to a value that
    // can't fabricate progress while it loads - an unknown count reads as
    // zero, so the card never claims someone is waiting when it doesn't know.
    final sentInterestCount =
        ref.watch(sentInterestsProvider(null)).value?.length ?? 0;
    final mutualMatchCount =
        ref.watch(mutualMatchesProvider).value?.length ?? 0;
    final conversationCount =
        ref.watch(conversationsProvider).value?.length ?? 0;

    final chatAllowed = ref.watch(currentEngagementPolicyProvider).chatAllowed;

    final journeyMilestones = resolveJourneyMilestones(
      profile: myProfileAsync.value,
      sentInterests: sentInterestCount,
      mutualMatches: mutualMatchCount,
      conversations: conversationCount,
      l10n: l10n,
      chatAllowed: chatAllowed,
    );

    final journeyStep = resolveJourneyStep(
      profile: myProfileAsync.value,
      pendingReceivedInterests: pendingInterestCount ?? 0,
      mutualMatches: mutualMatchCount,
      sentInterests: sentInterestCount,
      conversations: conversationCount,
      l10n: l10n,
      chatAllowed: chatAllowed,
    );

    return Scaffold(
      backgroundColor: palette.background,
      body: CustomScrollView(
        slivers: [
          SliverToBoxAdapter(
            child: _HeroHeader(
              greetingName: firstName,
              matchCount: matchCount,
              pendingInterestCount: pendingInterestCount,
              onNotifications: () => context.push('/notifications'),
              onInterestsTap: () => context.push('/interests'),
            ),
          ),
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(20, 20, 20, 100),
            sliver: SliverList(
              delegate: SliverChildListDelegate([
                // Held back until the profile call resolves: showing "create
                // your profile" to someone who already has one, for one frame,
                // is worse than showing nothing.
                const ActivationPendingBanner(),
                if (!myProfileAsync.isLoading) ...[
                  JourneyTracker(milestones: journeyMilestones),
                  const SizedBox(height: 12),
                  JourneyCard(step: journeyStep),
                  const SizedBox(height: 20),
                  // Only while the member's city has no local franchise; renders
                  // nothing otherwise and never blocks the rest of Home.
                  const AskForServiceCard(),
                ],
                const _QuickActionsGrid(),
                const SizedBox(height: 22),
                // The promos only lead to the online store, which is off while customers pay the team directly.
                if (paymentsEnabled) ...[
                  const _PromoCarousel(),
                  const SizedBox(height: 22),
                ],
                Row(
                  children: [
                    Icon(
                      PhosphorIconsBold.sparkle,
                      color: palette.kumkum,
                      size: 20,
                    ),
                    const SizedBox(width: 8),
                    Text(
                      l10n.homeSuggestedForYou,
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                  ],
                ),
                const SizedBox(height: 14),
                Consumer(
                  builder: (context, ref, _) {
                    final matchesAsync = ref.watch(suggestedMatchesProvider);
                    return matchesAsync.when(
                      loading: () => const AppSkeletonList(
                        itemCount: 3,
                        padding: EdgeInsets.zero,
                      ),
                      error: (_, _) => const SizedBox.shrink(),
                      data: (matches) {
                        if (matches.isEmpty) {
                          return Container(
                            padding: const EdgeInsets.all(18),
                            decoration: BoxDecoration(
                              color: palette.card,
                              borderRadius: BorderRadius.circular(18),
                              border: Border.all(color: palette.border),
                            ),
                            child: Text(
                              hasProfile
                                  ? l10n.homeNoSuggestionsYet
                                  : l10n.homeCompleteProfilePrompt,
                              style: TextStyle(color: palette.textMuted),
                            ),
                          );
                        }
                        return SizedBox(
                          height: 230,
                          child: ListView.separated(
                            scrollDirection: Axis.horizontal,
                            itemCount: matches.take(8).length,
                            separatorBuilder: (_, _) =>
                                const SizedBox(width: 12),
                            itemBuilder: (context, index) {
                              final match = matches[index];
                              return SizedBox(
                                width: 168,
                                child: ProfileResultCard(
                                  profileId: match.profileId,
                                  fullName: match.fullName,
                                  age: match.age,
                                  city: match.city,
                                  state: match.state,
                                  community: match.community,
                                  photoId: match.primaryPhotoId,
                                ),
                              );
                            },
                          ),
                        );
                      },
                    );
                  },
                ),
              ]),
            ),
          ),
        ],
      ),
    );
  }
}

class _HeroHeader extends StatelessWidget {
  const _HeroHeader({
    required this.greetingName,
    required this.matchCount,
    required this.pendingInterestCount,
    required this.onNotifications,
    required this.onInterestsTap,
  });

  final String? greetingName;
  final int? matchCount;
  final int? pendingInterestCount;
  final VoidCallback onNotifications;
  final VoidCallback onInterestsTap;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Container(
      padding: const EdgeInsets.fromLTRB(20, 16, 20, 22),
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          colors: [
            AppColors.kumkumDark,
            AppColors.kumkum,
            AppColors.pasupuDark,
          ],
          stops: [0, 0.6, 1],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.vertical(bottom: Radius.circular(32)),
      ),
      child: SafeArea(
        bottom: false,
        child: Column(
          children: [
            Row(
              children: [
                // Account entry point, PhonePe/GPay style — the customer's own
                // photo is a clearer "this is you / your settings" control than
                // the app logo, which pointed nowhere.
                const AccountAvatarButton(size: 42),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        greetingName != null
                            ? l10n.homeGreetingWithName(greetingName!)
                            : l10n.homeGreeting,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 18,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        l10n.homeTagline,
                        style: TextStyle(
                          color: Colors.white.withValues(alpha: 0.85),
                          fontSize: 12,
                        ),
                      ),
                    ],
                  ),
                ),
                AppTapScale(
                  onTap: onNotifications,
                  child: Container(
                    width: 42,
                    height: 42,
                    decoration: BoxDecoration(
                      color: Colors.white.withValues(alpha: 0.16),
                      shape: BoxShape.circle,
                    ),
                    child: const Icon(
                      PhosphorIconsBold.bell,
                      color: Colors.white,
                      size: 22,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 20),
            Row(
              children: [
                Expanded(
                  child: _HeroStat(
                    icon: PhosphorIconsBold.sparkle,
                    label: l10n.homeNewMatches,
                    value: matchCount?.toString() ?? '—',
                  ),
                ),
                Container(
                  width: 1,
                  height: 34,
                  color: Colors.white.withValues(alpha: 0.22),
                ),
                Expanded(
                  child: AppTapScale(
                    onTap: onInterestsTap,
                    child: _HeroStat(
                      icon: PhosphorIconsBold.heart,
                      label: l10n.homeInterests,
                      value: pendingInterestCount?.toString() ?? '—',
                    ),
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

class _HeroStat extends StatelessWidget {
  const _HeroStat({
    required this.icon,
    required this.label,
    required this.value,
  });

  final IconData icon;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 6),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(icon, color: Colors.white, size: 18),
          const SizedBox(width: 8),
          Text(
            value,
            style: const TextStyle(
              color: Colors.white,
              fontSize: 18,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(width: 6),
          Text(
            label,
            style: TextStyle(
              color: Colors.white.withValues(alpha: 0.85),
              fontSize: 11.5,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}

class _QuickAction {
  const _QuickAction({
    required this.icon,
    required this.label,
    required this.route,
    required this.colors,
  });

  final IconData icon;
  final String label;
  final String route;
  final List<Color> colors;
}

/// Home's shortcuts: one grid, [kQuickActionsPerRow] tiles on every row, all
/// the same size and aligned in the same four columns, with no badges or counts
/// on them (those live on the screens themselves).
class _QuickActionsGrid extends ConsumerWidget {
  const _QuickActionsGrid();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final paymentsEnabled =
        ref.watch(onlinePaymentsEnabledProvider).value ?? false;

    // Excludes Search, Interests and Messages: those are permanent bottom-nav
    // tabs, so spending tiles on them buys nothing. Ordered the way the journey
    // runs: get set up, go and find people, then everything else.
    final items = <_QuickAction>[
      _QuickAction(
        icon: PhosphorIconsBold.slidersHorizontal,
        label: l10n.settingsPartnerPreferences,
        route: '/preferences',
        colors: const [AppColors.pasupu, AppColors.kumkum],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.shieldCheck,
        label: l10n.homeActionVerify,
        route: '/settings/verify-phone',
        colors: const [Color(0xFF3A8A4E), Color(0xFF215C31)],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.bellRinging,
        label: l10n.homeActionAlerts,
        route: '/settings/notification-preferences',
        colors: const [Color(0xFF8F6FD6), Color(0xFF5C3FA0)],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.sparkle,
        label: l10n.homeActionMatches,
        route: '/matches',
        colors: const [AppColors.kumkumDark, AppColors.kumkum],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.bookmarkSimple,
        label: l10n.homeActionShortlist,
        route: '/favorites',
        colors: const [Color(0xFF3A8A4E), Color(0xFF215C31)],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.eye,
        label: l10n.homeActionViewers,
        route: '/viewers',
        colors: const [Color(0xFF8F6FD6), Color(0xFF5C3FA0)],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.trophy,
        label: l10n.homeActionStories,
        route: '/success-stories',
        colors: const [AppColors.haldi, AppColors.pasupuDark],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.gift,
        label: l10n.homeActionRefer,
        route: '/referrals',
        colors: const [Color(0xFFE879A6), Color(0xFFA31621)],
      ),
      _QuickAction(
        icon: PhosphorIconsBold.coins,
        label: l10n.homeActionCredits,
        route: RouteNames.walletCredits,
        colors: const [Color(0xFFE8A33D), Color(0xFFC27F1E)],
      ),
      // Plans are always listed (view-only while online payments are off).
      _QuickAction(
        icon: PhosphorIconsBold.crown,
        label: l10n.homeActionPremium,
        route: '/subscription',
        colors: const [Color(0xFF2B1810), Color(0xFF6B5A45)],
      ),
      if (paymentsEnabled)
        _QuickAction(
          icon: PhosphorIconsBold.receipt,
          label: l10n.homeActionPayments,
          route: '/payments',
          colors: const [Color(0xFF3F6FA8), Color(0xFF244B78)],
        ),
    ];

    final rows = chunkIntoRows(items, kQuickActionsPerRow);
    return Column(
      children: [
        for (var r = 0; r < rows.length; r++)
          Padding(
            padding: EdgeInsets.only(bottom: r == rows.length - 1 ? 0 : 16),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // Every row has four equal columns; a short last row is padded
                // so its tiles stay exactly under the ones above.
                for (var c = 0; c < kQuickActionsPerRow; c++)
                  Expanded(
                    child: c < rows[r].length
                        ? _QuickActionTile(item: rows[r][c])
                        : const SizedBox.shrink(),
                  ),
              ],
            ),
          ),
      ],
    );
  }
}

class _QuickActionTile extends StatelessWidget {
  const _QuickActionTile({required this.item});

  final _QuickAction item;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppTapScale(
      onTap: () => context.push(item.route),
      child: Column(
        children: [
          Container(
            width: 54,
            height: 54,
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: item.colors,
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
              borderRadius: BorderRadius.circular(18),
              boxShadow: [
                BoxShadow(
                  color: item.colors.last.withValues(alpha: 0.28),
                  blurRadius: 14,
                  offset: const Offset(0, 6),
                ),
              ],
            ),
            child: Icon(item.icon, color: Colors.white, size: 24),
          ),
          const SizedBox(height: 8),
          Text(
            item.label,
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            textAlign: TextAlign.center,
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w600,
              color: palette.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}

class _PromoCarousel extends StatefulWidget {
  const _PromoCarousel();

  @override
  State<_PromoCarousel> createState() => _PromoCarouselState();
}

class _PromoCarouselState extends State<_PromoCarousel> {
  final _controller = PageController(viewportFraction: 0.92);
  int _page = 0;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final promos =
        <
          ({
            String title,
            String subtitle,
            IconData icon,
            List<Color> colors,
            String route,
          })
        >[
          (
            title: l10n.homePromoBoostTitle,
            subtitle: l10n.homePromoBoostSubtitle,
            icon: PhosphorIconsBold.rocketLaunch,
            colors: const [AppColors.pasupu, AppColors.kumkumDark],
            route: RouteNames.walletCredits,
          ),
          (
            title: l10n.homePromoPremiumTitle,
            subtitle: l10n.homePromoPremiumSubtitle,
            icon: PhosphorIconsBold.crownSimple,
            colors: const [Color(0xFF6B5A45), Color(0xFF2B1810)],
            route: '/subscription',
          ),
        ];

    return Column(
      children: [
        SizedBox(
          height: 118,
          child: PageView.builder(
            controller: _controller,
            itemCount: promos.length,
            onPageChanged: (index) => setState(() => _page = index),
            itemBuilder: (context, index) {
              final promo = promos[index];
              return Padding(
                padding: const EdgeInsets.symmetric(horizontal: 4),
                child: AppTapScale(
                  onTap: () => context.push(promo.route),
                  child: Container(
                    padding: const EdgeInsets.all(18),
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        colors: promo.colors,
                        begin: Alignment.topLeft,
                        end: Alignment.bottomRight,
                      ),
                      borderRadius: BorderRadius.circular(22),
                      boxShadow: [
                        BoxShadow(
                          color: promo.colors.last.withValues(alpha: 0.28),
                          blurRadius: 16,
                          offset: const Offset(0, 8),
                        ),
                      ],
                    ),
                    child: Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                promo.title,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  color: Colors.white,
                                  fontSize: 16,
                                  fontWeight: FontWeight.w800,
                                  height: 1.2,
                                ),
                              ),
                              const SizedBox(height: 6),
                              Text(
                                promo.subtitle,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: Colors.white.withValues(alpha: 0.88),
                                  fontSize: 12,
                                  height: 1.25,
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 10),
                        Container(
                          width: 44,
                          height: 44,
                          decoration: BoxDecoration(
                            color: Colors.white.withValues(alpha: 0.18),
                            shape: BoxShape.circle,
                          ),
                          child: Icon(promo.icon, color: Colors.white),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ),
        const SizedBox(height: 10),
        Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            for (var i = 0; i < promos.length; i++)
              AnimatedContainer(
                duration: const Duration(milliseconds: 200),
                margin: const EdgeInsets.symmetric(horizontal: 3),
                width: i == _page ? 18 : 6,
                height: 6,
                decoration: BoxDecoration(
                  color: i == _page
                      ? context.palette.kumkum
                      : context.palette.border,
                  borderRadius: BorderRadius.circular(999),
                ),
              ),
          ],
        ),
      ],
    );
  }
}
