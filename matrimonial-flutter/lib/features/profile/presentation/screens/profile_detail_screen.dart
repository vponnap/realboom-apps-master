import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_dropdown.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/info_section_card.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../engagement/presentation/agent_request_withdraw.dart';
import '../../../engagement/presentation/widgets/agent_request_status_card.dart';
import '../../../engagement/providers/engagement_providers.dart';
import '../../../favorites/providers/favorites_providers.dart';
import '../../../interest/domain/interest.dart';
import '../../../interest/providers/interest_providers.dart';
import '../../../safety/domain/report.dart';
import '../../../wallet_credits/presentation/widgets/insufficient_credits_snack_bar.dart';
import '../../../safety/providers/report_controller.dart';
import '../../data/profile_repository.dart';
import '../../domain/profile.dart';
import '../../domain/profile_enums.dart';
import '../../providers/my_profile_provider.dart';
import '../../providers/other_profile_provider.dart';
import '../../../../core/util/error_message.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../widgets/profile_photo.dart';
import '../widgets/verification_badge.dart';

class ProfileDetailScreen extends ConsumerWidget {
  const ProfileDetailScreen({super.key, required this.profileId});

  final String profileId;

  Future<void> _confirmBlock(BuildContext context, WidgetRef ref) async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: PhosphorIconsBold.prohibit,
      title: l10n.profileDetailBlockTitle,
      message: l10n.profileDetailBlockMessage,
      confirmLabel: l10n.profileDetailBlock,
      destructive: true,
    );
    if (confirmed != true) return;
    await ref.read(profileRepositoryProvider).blockProfile(profileId);
    ref.invalidate(otherProfileProvider(profileId));
    if (context.mounted) context.pop();
  }

  Future<void> _openReportSheet(BuildContext context, WidgetRef ref) async {
    final l10n = AppLocalizations.of(context);
    ReportReason reason = ReportReason.other;
    final notesController = TextEditingController();
    final submitted = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      builder: (context) => StatefulBuilder(
        builder: (context, setState) => Padding(
          padding: EdgeInsets.only(
            left: 20,
            right: 20,
            top: 20,
            bottom: MediaQuery.of(context).viewInsets.bottom + 20,
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                l10n.profileDetailReportTitle,
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 16),
              AppDropdown<ReportReason>(
                value: reason,
                items: ReportReason.values,
                itemLabel: (r) => r.label(l10n),
                labelText: l10n.profileDetailReportReason,
                onChanged: (v) => setState(() => reason = v ?? reason),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: notesController,
                maxLines: 3,
                decoration: InputDecoration(
                  labelText: l10n.profileDetailReportDetailsOptional,
                ),
              ),
              const SizedBox(height: 16),
              PrimaryButton(
                label: l10n.profileDetailSubmitReport,
                onPressed: () => Navigator.pop(context, true),
              ),
            ],
          ),
        ),
      ),
    );
    if (submitted != true) return;
    final ok = await ref
        .read(reportControllerProvider.notifier)
        .submit(
          reportedProfileId: profileId,
          reason: reason,
          notes: notesController.text,
        );
    if (context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            ok
                ? l10n.profileDetailReportSubmitted
                : l10n.profileDetailReportFailed,
          ),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profileAsync = ref.watch(otherProfileProvider(profileId));
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.profileDetailTitle,
        showBackButton: true,
        actions: [
          _FavoriteToggleButton(profileId: profileId),
          PopupMenuButton<String>(
            icon: const Icon(
              PhosphorIconsBold.dotsThreeVertical,
              color: Colors.white,
            ),
            onSelected: (value) {
              if (value == 'block') _confirmBlock(context, ref);
              if (value == 'report') _openReportSheet(context, ref);
            },
            itemBuilder: (context) => [
              PopupMenuItem(value: 'block', child: Text(l10n.profileDetailBlock)),
              PopupMenuItem(
                value: 'report',
                child: Text(l10n.profileDetailReport),
              ),
            ],
          ),
        ],
      ),
      body: profileAsync.when(
        data: (profile) {
          if (profile == null) {
            return AppEmptyState(
              icon: PhosphorIconsBold.userMinus,
              title: l10n.profileDetailNotAvailableTitle,
              subtitle: l10n.profileDetailNotAvailableSubtitle,
            );
          }
          return _ProfileDetailBody(profile: profile);
        },
        loading: () => const AppLoading(),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(otherProfileProvider(profileId)),
        ),
      ),
    );
  }
}

class _ProfileDetailBody extends ConsumerWidget {
  const _ProfileDetailBody({required this.profile});

  final OtherProfile profile;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return ListView(
      padding: EdgeInsets.zero,
      children: [
        _ProfileHero(profile: profile),
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 20),
          child: _InterestActionButton(
            profileId: profile.id,
            fullName: profile.fullName,
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
          child: Column(
            children: [
              if (profile.managingAgent != null)
                InfoSectionCard(
                  title: l10n.profileDetailAgentTitle,
                  icon: PhosphorIconsBold.addressBook,
                  children: [
                    InfoTile(
                      icon: PhosphorIconsBold.user,
                      label: l10n.profileDetailAgentHint,
                      value:
                          profile.managingAgent!.name ??
                          l10n.profileDetailAgentFallbackName,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.phone,
                      label: l10n.profileDetailPhone,
                      value: profile.managingAgent!.phoneNumber,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.envelopeSimple,
                      label: l10n.commonEmail,
                      value: profile.managingAgent!.email,
                    ),
                  ],
                ),
                  ],
                ),
              InfoSectionCard(
                title: l10n.profileSectionBasics,
                icon: PhosphorIconsBold.identificationBadge,
                children: [
                  InfoTile(
                    icon: PhosphorIconsBold.heart,
                    label: l10n.profileFieldMaritalStatus,
                    value: profile.maritalStatus.label(l10n),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.usersFour,
                    label: l10n.profileFieldCommunity,
                    value: profile.community,
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.church,
                    label: l10n.profileFieldReligion,
                    value: profile.religion,
                  ),
                ],
              ),
              if (!profile.fullProfileVisible)
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: palette.pasupuSoft,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Row(
                    children: [
                      Icon(
                        PhosphorIconsBold.lock,
                        color: palette.kumkum,
                        size: 20,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          l10n.profileDetailLockedNotice,
                          style: TextStyle(color: palette.textSecondary),
                        ),
                      ),
                    ],
                  ),
                )
              else ...[
                InfoSectionCard(
                  title: l10n.profileDetailMoreAboutThem,
                  icon: PhosphorIconsBold.userFocus,
                  children: [
                    InfoTile(
                      icon: PhosphorIconsBold.ruler,
                      label: l10n.profileFieldHeight,
                      value: profile.heightCm == null
                          ? null
                          : l10n.profileFieldHeightCm(profile.heightCm!),
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.translate,
                      label: l10n.profileFieldMotherTongue,
                      value: profile.motherTongue,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.graduationCap,
                      label: l10n.profileFieldEducation,
                      value: profile.education,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.briefcase,
                      label: l10n.profileFieldProfession,
                      value: profile.profession,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.wallet,
                      label: l10n.profileFieldAnnualIncome,
                      value: profile.annualIncome?.format(decimalDigits: 0),
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.forkKnife,
                      label: l10n.profileFieldDiet,
                      value: profile.diet?.label(l10n),
                    ),
                  ],
                ),
                InfoSectionCard(
                  title: l10n.profileDetailFamilyBackground,
                  icon: PhosphorIconsBold.flowerLotus,
                  children: [
                    InfoTile(
                      icon: PhosphorIconsBold.sparkle,
                      label: l10n.profileFieldGothram,
                      value: profile.gothram,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.moon,
                      label: l10n.profileFieldNakshatra,
                      value: profile.nakshatra,
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.personArmsSpread,
                      label: l10n.profileFieldBodyType,
                      value: profile.bodyType?.label(l10n),
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.house,
                      label: l10n.profileFieldFamilyType,
                      value: profile.familyType?.label(l10n),
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.usersThree,
                      label: l10n.profileFieldFamilyValues,
                      value: profile.familyValues?.label(l10n),
                    ),
                    InfoTile(
                      icon: PhosphorIconsBold.notePencil,
                      label: l10n.profileDetailProfileManagedBy,
                      value: profile.createdBy?.label(l10n),
                    ),
                  ],
                ),
                if (profile.aboutMe != null && profile.aboutMe!.isNotEmpty)
                  InfoSectionCard(
                    title: l10n.profileSectionAbout,
                    icon: PhosphorIconsBold.info,
                    children: [
                      Text(
                        profile.aboutMe!,
                        style: AppTypography.relaxed(null),
                      ),
                    ],
                  ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}

class _ProfileHero extends StatelessWidget {
  const _ProfileHero({required this.profile});

  final OtherProfile profile;

  @override
  Widget build(BuildContext context) {
    final locationParts = [
      profile.city,
      profile.state,
    ].whereType<String>().where((s) => s.isNotEmpty).join(', ');

    // Name/location/badge overlaid on the bottom of a full-bleed cover — the
    // same block is used whether or not there are photos, so a photoless
    // profile keeps the image-forward social-app shape instead of dropping to
    // a visibly different small-avatar-on-a-banner layout.
    Widget overlayDetails() => Positioned(
      left: 20,
      right: 20,
      bottom: 20,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            '${profile.fullName}, ${profile.age}',
            style: const TextStyle(
              color: Colors.white,
              fontWeight: FontWeight.w800,
              fontSize: 22,
            ),
          ),
          if (locationParts.isNotEmpty) ...[
            const SizedBox(height: 4),
            Row(
              children: [
                const Icon(
                  PhosphorIconsBold.mapPin,
                  size: 14,
                  color: Colors.white,
                ),
                const SizedBox(width: 4),
                Text(
                  locationParts,
                  style: TextStyle(
                    color: Colors.white.withValues(alpha: 0.9),
                    fontSize: 13,
                  ),
                ),
              ],
            ),
          ],
          const SizedBox(height: 8),
          VerificationBadge(level: profile.verificationLevel),
        ],
      ),
    );

    const scrim = DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Color(0x00000000), Color(0x26000000), Color(0xBF000000)],
          stops: [0.5, 0.72, 1],
        ),
      ),
    );

    if (profile.photoIds.isEmpty) {
      return SizedBox(
        height: 340,
        child: Stack(
          fit: StackFit.expand,
          children: [
            const DecoratedBox(
              decoration: BoxDecoration(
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
              ),
            ),
            Align(
              alignment: const Alignment(0, -0.35),
              child: Hero(
                tag: 'profile-avatar-${profile.id}',
                child: Icon(
                  PhosphorIconsBold.user,
                  size: 96,
                  color: Colors.white.withValues(alpha: 0.35),
                ),
              ),
            ),
            scrim,
            overlayDetails(),
          ],
        ),
      );
    }

    // Instagram-cover-style photo carousel with the name/location/verified
    // badge overlaid on a bottom gradient, matching ProfileResultCard's
    // image-forward language instead of sitting as plain text beneath it.
    return SizedBox(
      height: 340,
      child: PageView(
        children: [
          for (final (index, photoId) in profile.photoIds.indexed)
            Stack(
              fit: StackFit.expand,
              children: [
                index == 0
                    ? Hero(
                        tag: 'profile-avatar-${profile.id}',
                        child: ProfilePhoto(
                          profileId: profile.id,
                          photoId: photoId,
                          size: double.infinity,
                          borderRadius: BorderRadius.zero,
                        ),
                      )
                    : ProfilePhoto(
                        profileId: profile.id,
                        photoId: photoId,
                        size: double.infinity,
                        borderRadius: BorderRadius.zero,
                      ),
                scrim,
                overlayDetails(),
                // Instagram-style page dots, so a multi-photo profile shows
                // there is more to swipe through rather than hiding it.
                if (profile.photoIds.length > 1)
                  Positioned(
                    top: 14,
                    left: 20,
                    right: 20,
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        for (var i = 0; i < profile.photoIds.length; i++)
                          Container(
                            width: 6,
                            height: 6,
                            margin: const EdgeInsets.symmetric(horizontal: 3),
                            decoration: BoxDecoration(
                              shape: BoxShape.circle,
                              color: Colors.white.withValues(
                                alpha: i == index ? 0.95 : 0.4,
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
              ],
            ),
        ],
      ),
    );
  }
}

class _InterestActionButton extends ConsumerWidget {
  const _InterestActionButton({
    required this.profileId,
    required this.fullName,
  });

  final String profileId;
  final String fullName;

  void _openChatWith(BuildContext context) {
    // No pre-existing conversation is required — matrimonial-api creates
    // one lazily on the first message either side sends.
    context.push('/chat/$profileId', extra: {'otherProfileName': fullName});
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final policy = ref.watch(currentEngagementPolicyProvider);
    if (policy.isAgentLed) {
      return _AgentRequestAction(profileId: profileId);
    }
    final interestAsync = ref.watch(interestWithProvider(profileId));
    final myProfileId = ref.watch(myProfileControllerProvider).value?.id;
    final loading = ref.watch(interestActionControllerProvider).isLoading;

    return interestAsync.when(
      loading: () => const SizedBox(height: 52),
      error: (_, _) => const SizedBox.shrink(),
      data: (interest) {
        if (interest == null) {
          return PrimaryButton(
            label: l10n.profileDetailSendInterest,
            icon: PhosphorIconsBold.heart,
            loading: loading,
            onPressed: () async {
              final result = await ref
                  .read(interestActionControllerProvider.notifier)
                  .send(profileId);
              if (!context.mounted) return;
              if (result == null) {
                final error = ref.read(interestActionControllerProvider).error;
                if (isInsufficientCredits(error)) {
                  showInsufficientCreditsSnackBar(context);
                  return;
                }
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(
                    content: Text(
                      error != null
                          ? localizedErrorMessage(l10n, error)
                          : l10n.profileDetailSendInterestFailed,
                    ),
                  ),
                );
                return;
              }
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(
                  content: Text(
                    result.status == InterestStatus.accepted
                        ? l10n.profileDetailMutualMatch
                        : l10n.profileDetailInterestSent,
                  ),
                ),
              );
            },
          );
        }

        switch (interest.status) {
          case InterestStatus.accepted:
            if (!policy.chatAllowed) return const SizedBox.shrink();
            return OutlinedButton.icon(
              icon: const Icon(PhosphorIconsBold.chatCircle),
              label: Text(l10n.profileDetailMessage),
              onPressed: () => _openChatWith(context),
            );
          case InterestStatus.declined:
            return Chip(label: Text(l10n.profileDetailInterestDeclined));
          case InterestStatus.pending:
            final isSender = interest.senderProfileId == myProfileId;
            if (isSender) {
              return OutlinedButton(
                onPressed: loading
                    ? null
                    : () => withdrawInterestOrAgentRequest(
                          context,
                          ref,
                          interestId: interest.id,
                          receiverProfileId: interest.receiverProfileId,
                          agentLed: false,
                        ),
                child: Text(l10n.profileDetailWithdrawInterest),
              );
            }
            return Row(
              children: [
                Expanded(
                  child: OutlinedButton(
                    onPressed: loading
                        ? null
                        : () => ref
                              .read(interestActionControllerProvider.notifier)
                              .decline(interest),
                    child: Text(l10n.profileDetailDecline),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: PrimaryButton(
                    label: l10n.profileDetailAccept,
                    loading: loading,
                    onPressed: () => ref
                        .read(interestActionControllerProvider.notifier)
                        .accept(interest),
                  ),
                ),
              ],
            );
        }
      },
    );
  }
}

/// Agent-led mode: the member never contacts the profile directly. They ask
/// their agent, then see the request's status (and the meeting, once set).
class _AgentRequestAction extends ConsumerWidget {
  const _AgentRequestAction({required this.profileId});

  final String profileId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final requestAsync = ref.watch(agentRequestWithProvider(profileId));
    final loading = ref.watch(interestActionControllerProvider).isLoading;

    return requestAsync.when(
      loading: () => const SizedBox(height: 52),
      error: (_, _) => const SizedBox.shrink(),
      data: (request) {
        if (request != null) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              AgentRequestStatusCard(request: request),
              AgentRequestWithdrawAction(request: request),
            ],
          );
        }
        return PrimaryButton(
          label: l10n.agentAskMyAgent,
          icon: PhosphorIconsBold.userCircleCheck,
          loading: loading,
          onPressed: () async {
            // Sends the interest; in agent-led mode the server turns it into
            // an agent request and returns a PENDING interest.
            final result = await ref
                .read(interestActionControllerProvider.notifier)
                .send(profileId);
            if (!context.mounted) return;
            final error = ref.read(interestActionControllerProvider).error;
            final message = result == null
                ? (error != null
                      ? localizedErrorMessage(l10n, error)
                      : l10n.profileDetailSendInterestFailed)
                : l10n.agentRequestSent;
            ScaffoldMessenger.of(
              context,
            ).showSnackBar(SnackBar(content: Text(message)));
          },
        );
      },
    );
  }
}

class _FavoriteToggleButton extends ConsumerWidget {
  const _FavoriteToggleButton({required this.profileId});

  final String profileId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final favoritedAsync = ref.watch(isFavoritedProvider(profileId));
    final busy = ref.watch(favoriteActionControllerProvider).isLoading;
    final favorited = favoritedAsync.value ?? false;

    return IconButton(
      icon: AnimatedSwitcher(
        duration: const Duration(milliseconds: 260),
        transitionBuilder: (child, animation) => ScaleTransition(
          scale: Tween<double>(begin: 0.6, end: 1).animate(
            CurvedAnimation(parent: animation, curve: Curves.easeOutBack),
          ),
          child: child,
        ),
        child: Icon(
          favorited
              ? PhosphorIconsFill.bookmarkSimple
              : PhosphorIconsBold.bookmarkSimple,
          key: ValueKey(favorited),
          color: Colors.white,
        ),
      ),
      onPressed: busy
          ? null
          : () => ref
                .read(favoriteActionControllerProvider.notifier)
                .toggle(profileId, currentlyFavorited: favorited),
    );
  }
}
