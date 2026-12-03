import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/info_section_card.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../core/widgets/primary_button.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../account/providers/account_controller.dart';
import '../../../favorites/providers/favorites_providers.dart';
import '../../domain/profile.dart';
import '../../domain/profile_enums.dart';
import '../../providers/blocked_profiles_provider.dart';
import '../../providers/my_profile_provider.dart';
import '../../providers/photo_controller.dart';
import '../widgets/profile_completion_card.dart';
import '../widgets/profile_photo.dart';
import '../widgets/verification_badge.dart';
import 'crop_photo_screen.dart';
import 'photo_viewer_screen.dart';

class MyProfileScreen extends ConsumerWidget {
  const MyProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profileAsync = ref.watch(myProfileControllerProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      body: profileAsync.when(
        data: (profile) {
          if (profile == null) {
            return SafeArea(
              child: Column(
                children: [
                  Align(
                    alignment: Alignment.topRight,
                    child: IconButton(
                      icon: const Icon(PhosphorIconsBold.gearSix),
                      onPressed: () => context.push('/settings'),
                    ),
                  ),
                  Expanded(
                    child: AppEmptyState(
                      icon: PhosphorIconsBold.userPlus,
                      title: l10n.myProfileSettingUpTitle,
                      subtitle: l10n.myProfileSettingUpSubtitle,
                      action: PrimaryButton(
                        label: l10n.myProfileRefresh,
                        onPressed: () => ref
                            .read(myProfileControllerProvider.notifier)
                            .refresh(),
                      ),
                    ),
                  ),
                ],
              ),
            );
          }
          return _MyProfileBody(profile: profile);
        },
        loading: () => const AppLoading(),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () =>
              ref.read(myProfileControllerProvider.notifier).refresh(),
        ),
      ),
    );
  }
}

class _MyProfileBody extends ConsumerWidget {
  const _MyProfileBody({required this.profile});

  final MyProfile profile;

  static const _maxPhotos = 6;

  int get _age {
    final now = DateTime.now();
    final birthday = profile.dateOfBirth;
    var age = now.year - birthday.year;
    final hadBirthdayThisYear =
        now.month > birthday.month ||
        (now.month == birthday.month && now.day >= birthday.day);
    if (!hadBirthdayThisYear) age--;
    return age;
  }

  /// Camera or gallery — the picker was gallery-only before, which is the wrong
  /// default on a phone where the obvious move is to take a photo right now.
  Future<void> _addPhoto(BuildContext context, WidgetRef ref) async {
    final l10n = AppLocalizations.of(context);
    final source = await showModalBottomSheet<ImageSource>(
      context: context,
      showDragHandle: true,
      backgroundColor: context.palette.card,
      builder: (context) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(PhosphorIconsBold.camera),
              title: Text(l10n.myProfileTakePhoto),
              onTap: () => Navigator.pop(context, ImageSource.camera),
            ),
            ListTile(
              leading: const Icon(PhosphorIconsBold.images),
              title: Text(l10n.myProfileChooseFromGallery),
              onTap: () => Navigator.pop(context, ImageSource.gallery),
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
    if (source == null || !context.mounted) return;

    final messenger = ScaffoldMessenger.of(context);
    final XFile? picked;
    try {
      picked = await ImagePicker().pickImage(source: source, imageQuality: 85);
    } catch (_) {
      // No camera, or the OS denied access — say so rather than doing nothing.
      messenger.showSnackBar(
        SnackBar(content: Text(l10n.myProfileCameraError)),
      );
      return;
    }
    if (picked == null) return;

    final originalBytes = await picked.readAsBytes();
    if (!context.mounted) return;

    final Uint8List? bytes = await Navigator.of(context).push<Uint8List>(
      MaterialPageRoute(
        builder: (_) => CropPhotoScreen(imageBytes: originalBytes),
      ),
    );
    if (bytes == null || !context.mounted) return;

    final ok = await ref
        .read(photoUploadControllerProvider.notifier)
        .upload(bytes, picked.name);
    if (!ok) {
      final error = ref.read(photoUploadControllerProvider).error;
      messenger.showSnackBar(
        SnackBar(
          content: Text(
            error != null
                ? friendlyErrorMessage(error)
                : l10n.myProfileUploadFailed,
          ),
        ),
      );
    }
  }

  /// Step indices in EditProfileScreen's PageView. Kept here as named
  /// constants so a section's pencil lands on its own fields rather than
  /// dumping the customer at step one to page through the rest.
  static const _stepBasics = 0;
  static const _stepBackground = 1;
  static const _stepCareer = 2;
  static const _stepLocation = 3;
  static const _stepFamily = 4;
  static const _stepAbout = 5;

  void _edit(BuildContext context, [int step = _stepBasics]) {
    context.push('/profile/edit', extra: {'profile': profile, 'step': step});
  }

  void _openViewer(BuildContext context, int index) {
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => PhotoViewerScreen(
          profileId: profile.id,
          photoIds: profile.photoIds,
          initialIndex: index,
        ),
      ),
    );
  }

  Future<void> _deletePhoto(
    BuildContext context,
    WidgetRef ref,
    String photoId,
  ) async {
    final l10n = AppLocalizations.of(context);
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: PhosphorIconsBold.trash,
      title: l10n.myProfileDeletePhotoTitle,
      message: l10n.myProfileDeletePhotoMessage,
      confirmLabel: l10n.myProfileDeletePhotoConfirm,
      destructive: true,
    );
    if (confirmed != true) return;
    await ref.read(photoUploadControllerProvider.notifier).delete(photoId);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    final photoBusy = ref.watch(photoUploadControllerProvider).isLoading;
    final verificationLevel = ref
        .watch(accountSelfProvider)
        .value
        ?.verificationLevel;
    final viewerCount = ref.watch(myViewersProvider).value?.length;
    final favoriteCount = ref.watch(favoritesProvider).value?.length;

    return CustomScrollView(
      slivers: [
        _ProfilePhotoHeader(
          profile: profile,
          age: _age,
          verificationLevel: verificationLevel,
          onTapPhoto: profile.photoIds.isEmpty
              ? null
              : () => _openViewer(context, 0),
          onAddPhoto: photoBusy ? null : () => _addPhoto(context, ref),
          onEdit: () => _edit(context),
          photoBusy: photoBusy,
        ),
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
          sliver: SliverList(
            delegate: SliverChildListDelegate([
              if (profile.reviewStatus != ReviewStatus.approved)
                _ReviewStatusBanner(status: profile.reviewStatus),

              ProfileCompletionCard(
                profile: profile,
                onComplete: () => context.push('/profile/edit', extra: profile),
              ),

              Row(
                children: [
                  Expanded(
                    child: _ProfileStat(
                      icon: PhosphorIconsBold.imageSquare,
                      label: l10n.myProfilePhotos,
                      value: profile.photoIds.length.toString(),
                      colors: const [AppColors.pasupu, AppColors.kumkumDark],
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: AppTapScale(
                      onTap: () => context.push('/viewers'),
                      child: _ProfileStat(
                        icon: PhosphorIconsBold.eye,
                        label: l10n.homeActionViewers,
                        value: viewerCount?.toString() ?? '—',
                        colors: const [Color(0xFF8F6FD6), Color(0xFF5C3FA0)],
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: AppTapScale(
                      onTap: () => context.push('/favorites'),
                      child: _ProfileStat(
                        icon: PhosphorIconsBold.bookmarkSimple,
                        label: l10n.homeActionShortlist,
                        value: favoriteCount?.toString() ?? '—',
                        colors: const [Color(0xFF3A8A4E), Color(0xFF215C31)],
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 24),

              _PhotoManager(
                profile: profile,
                busy: photoBusy,
                maxPhotos: _maxPhotos,
                onAdd: photoBusy ? null : () => _addPhoto(context, ref),
                onOpen: (index) => _openViewer(context, index),
                onDelete: (photoId) => _deletePhoto(context, ref, photoId),
              ),
              const SizedBox(height: 20),

              InfoSectionCard(
                onEdit: () => _edit(context, _stepBasics),
                title: l10n.profileSectionBasics,
                icon: PhosphorIconsBold.identificationBadge,
                children: [
                  InfoTile(
                    icon: PhosphorIconsBold.cake,
                    label: l10n.profileFieldAge,
                    value: l10n.profileFieldAgeYears(_age),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.heart,
                    label: l10n.profileFieldMaritalStatus,
                    value: profile.maritalStatus.label(l10n),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.ruler,
                    label: l10n.profileFieldHeight,
                    value: profile.heightCm == null
                        ? null
                        : l10n.profileFieldHeightCm(profile.heightCm!),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.person,
                    label: l10n.profileFieldBodyType,
                    value: profile.bodyType?.label(l10n),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.forkKnife,
                    label: l10n.profileFieldDiet,
                    value: profile.diet?.label(l10n),
                  ),
                ],
              ),
              InfoSectionCard(
                onEdit: () => _edit(context, _stepBackground),
                title: l10n.profileSectionBackground,
                icon: PhosphorIconsBold.flowerLotus,
                children: [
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
                  InfoTile(
                    icon: PhosphorIconsBold.translate,
                    label: l10n.profileFieldMotherTongue,
                    value: profile.motherTongue,
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.star,
                    label: l10n.profileFieldGothram,
                    value: profile.gothram,
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.moonStars,
                    label: l10n.profileFieldNakshatra,
                    value: profile.nakshatra,
                  ),
                ],
              ),
              InfoSectionCard(
                onEdit: () => _edit(context, _stepFamily),
                title: l10n.profileSectionFamily,
                icon: PhosphorIconsBold.house,
                children: [
                  InfoTile(
                    icon: PhosphorIconsBold.house,
                    label: l10n.profileFieldFamilyType,
                    value: profile.familyType?.label(l10n),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.handHeart,
                    label: l10n.profileFieldFamilyValues,
                    value: profile.familyValues?.label(l10n),
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.userCircle,
                    label: l10n.profileFieldCreatedBy,
                    value: profile.createdBy?.label(l10n),
                  ),
                ],
              ),
              InfoSectionCard(
                onEdit: () => _edit(context, _stepCareer),
                title: l10n.profileSectionEducationCareer,
                icon: PhosphorIconsBold.graduationCap,
                children: [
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
                    icon: PhosphorIconsBold.coins,
                    label: l10n.profileFieldAnnualIncome,
                    value: profile.annualIncome == null
                        ? null
                        : profile.annualIncome!.format(decimalDigits: 0),
                  ),
                ],
              ),
              InfoSectionCard(
                onEdit: () => _edit(context, _stepLocation),
                title: l10n.profileSectionLocation,
                icon: PhosphorIconsBold.mapPin,
                children: [
                  InfoTile(
                    icon: PhosphorIconsBold.buildings,
                    label: l10n.profileFieldCity,
                    value: profile.city,
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.mapTrifold,
                    label: l10n.profileFieldState,
                    value: profile.state,
                  ),
                  InfoTile(
                    icon: PhosphorIconsBold.globe,
                    label: l10n.profileFieldCountry,
                    value: profile.country,
                  ),
                ],
              ),
              if (profile.aboutMe != null && profile.aboutMe!.isNotEmpty)
                InfoSectionCard(
                  onEdit: () => _edit(context, _stepAbout),
                  title: l10n.profileSectionAbout,
                  icon: PhosphorIconsBold.info,
                  collapsible: false,
                  children: [
                    Text(profile.aboutMe!, style: AppTypography.relaxed(null)),
                  ],
                ),
            ]),
          ),
        ),
      ],
    );
  }
}

/// Full-bleed primary photo that collapses into a titled bar on scroll.
///
/// The photo is the profile's single most important asset on a matrimony app,
/// so it leads. When there is no photo yet the same space becomes the brand
/// gradient with an explicit invitation to add one, rather than a grey box.
class _ProfilePhotoHeader extends StatelessWidget {
  const _ProfilePhotoHeader({
    required this.profile,
    required this.age,
    required this.verificationLevel,
    required this.onTapPhoto,
    required this.onAddPhoto,
    required this.onEdit,
    required this.photoBusy,
  });

  final MyProfile profile;
  final int age;
  final ProfileVerificationLevel? verificationLevel;
  final VoidCallback? onTapPhoto;
  final VoidCallback? onAddPhoto;
  final VoidCallback onEdit;
  final bool photoBusy;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final width = MediaQuery.of(context).size.width;
    final expandedHeight = (width * 0.95).clamp(300.0, 420.0);
    final hasPhoto = profile.photoIds.isNotEmpty;

    return SliverAppBar(
      pinned: true,
      expandedHeight: expandedHeight,
      backgroundColor: AppColors.kumkumDark,
      foregroundColor: Colors.white,
      automaticallyImplyLeading: false,
      // Back, not the account avatar: on your own profile the avatar showed you
      // your own face over your own photo and led to Settings, which is neither
      // obvious nor where you'd expect this corner to go. Profile is a nav tab
      // so there may be nothing to pop — fall back to Home.
      leading: _HeaderAction(
        icon: PhosphorIconsBold.arrowLeft,
        onTap: () => context.canPop() ? context.pop() : context.go('/home'),
      ),
      leadingWidth: 58,
      actions: [
        _HeaderAction(
          icon: PhosphorIconsBold.camera,
          onTap: onAddPhoto,
          busy: photoBusy,
        ),
        _HeaderAction(icon: PhosphorIconsBold.pencilSimple, onTap: onEdit),
        const SizedBox(width: 8),
      ],
      flexibleSpace: FlexibleSpaceBar(
        titlePadding: const EdgeInsetsDirectional.only(
          start: 56,
          bottom: 14,
          end: 96,
        ),
        // Only shown once collapsed; the expanded state carries its own,
        // larger name treatment inside the scrim.
        title: Text(
          profile.fullName,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
        ),
        background: GestureDetector(
          onTap: onTapPhoto,
          child: Stack(
            fit: StackFit.expand,
            children: [
              if (hasPhoto)
                ProfilePhoto(
                  profileId: profile.id,
                  photoId: profile.photoIds.first,
                  width: width,
                  height: expandedHeight,
                  borderRadius: BorderRadius.zero,
                )
              else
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

              // Keeps the name legible over any photo, light or dark.
              const DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [
                      Color(0x66000000),
                      Color(0x00000000),
                      Color(0x00000000),
                      Color(0xCC000000),
                    ],
                    stops: [0, 0.28, 0.5, 1],
                  ),
                ),
              ),

              Positioned(
                left: 20,
                right: 20,
                bottom: 54,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '${profile.fullName}, $age',
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 26,
                        fontWeight: FontWeight.w800,
                        height: 1.15,
                      ),
                    ),
                    if (profile.city != null || profile.profession != null) ...[
                      const SizedBox(height: 6),
                      Text(
                        [
                          profile.profession,
                          profile.city,
                        ].whereType<String>().join('  ·  '),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          color: Colors.white.withValues(alpha: 0.9),
                          fontSize: 14,
                        ),
                      ),
                    ],
                    if (verificationLevel != null) ...[
                      const SizedBox(height: 10),
                      VerificationBadge(level: verificationLevel!),
                    ],
                  ],
                ),
              ),

              if (!hasPhoto)
                Positioned(
                  left: 0,
                  right: 0,
                  top: expandedHeight / 2 - 60,
                  child: Center(
                    child: AppTapScale(
                      onTap: onAddPhoto,
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Container(
                            width: 68,
                            height: 68,
                            decoration: BoxDecoration(
                              color: Colors.white.withValues(alpha: 0.18),
                              shape: BoxShape.circle,
                            ),
                            child: const Icon(
                              PhosphorIconsBold.cameraPlus,
                              color: Colors.white,
                              size: 30,
                            ),
                          ),
                          const SizedBox(height: 10),
                          Text(
                            l10n.myProfileAddFirstPhoto,
                            style: const TextStyle(
                              color: Colors.white,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            l10n.myProfileAddFirstPhotoSubtitle,
                            style: TextStyle(
                              color: Colors.white.withValues(alpha: 0.85),
                              fontSize: 12,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),

              if (hasPhoto && profile.photoIds.length > 1)
                Positioned(
                  right: 16,
                  bottom: 58,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: Colors.black.withValues(alpha: 0.45),
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(
                          PhosphorIconsBold.images,
                          size: 13,
                          color: Colors.white,
                        ),
                        const SizedBox(width: 5),
                        Text(
                          '${profile.photoIds.length}',
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 12,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
      // Rounds the sheet of content into the photo above it.
      bottom: PreferredSize(
        preferredSize: const Size.fromHeight(16),
        child: Container(
          height: 16,
          decoration: BoxDecoration(
            color: palette.background,
            borderRadius: const BorderRadius.vertical(top: Radius.circular(24)),
          ),
        ),
      ),
    );
  }
}

class _HeaderAction extends StatelessWidget {
  const _HeaderAction({
    required this.icon,
    required this.onTap,
    this.busy = false,
  });

  final IconData icon;
  final VoidCallback? onTap;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 4),
      child: AppTapScale(
        onTap: onTap,
        child: Container(
          width: 38,
          height: 38,
          decoration: BoxDecoration(
            color: Colors.black.withValues(alpha: 0.32),
            shape: BoxShape.circle,
          ),
          alignment: Alignment.center,
          child: busy
              ? const SizedBox(
                  width: 15,
                  height: 15,
                  child: CircularProgressIndicator(
                    strokeWidth: 2,
                    color: Colors.white,
                  ),
                )
              : Icon(icon, color: Colors.white, size: 19),
        ),
      ),
    );
  }
}

/// Tells the customer where their profile stands and what happens next — the
/// old banner said only "awaiting review" and said the same thing for a
/// rejected profile, which is the case where saying more matters most.
class _ReviewStatusBanner extends StatelessWidget {
  const _ReviewStatusBanner({required this.status});

  final ReviewStatus status;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final rejected = status == ReviewStatus.rejected;

    final (icon, tint, title, message) = rejected
        ? (
            PhosphorIconsBold.warningCircle,
            palette.error,
            l10n.myProfileNeedsChangesTitle,
            // The reviewer's note isn't sent to the customer by the API, so this
            // deliberately doesn't pretend to know the reason.
            l10n.myProfileNeedsChangesMessage,
          )
        : (
            PhosphorIconsBold.hourglassHigh,
            palette.kumkum,
            l10n.myProfileUnderReviewTitle,
            l10n.myProfileUnderReviewMessage,
          );

    return Container(
      padding: const EdgeInsets.all(16),
      margin: const EdgeInsets.only(bottom: 16),
      decoration: BoxDecoration(
        color: tint.withValues(alpha: 0.09),
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: tint.withValues(alpha: 0.28)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: tint, size: 22),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(fontWeight: FontWeight.w800, color: tint),
                ),
                const SizedBox(height: 4),
                Text(
                  message,
                  style: TextStyle(
                    color: palette.textSecondary,
                    fontSize: 13,
                    height: 1.4,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// The photo strip, with its actions actually visible. Deleting used to be a
/// long-press with nothing on screen to suggest it.
class _PhotoManager extends StatelessWidget {
  const _PhotoManager({
    required this.profile,
    required this.busy,
    required this.maxPhotos,
    required this.onAdd,
    required this.onOpen,
    required this.onDelete,
  });

  final MyProfile profile;
  final bool busy;
  final int maxPhotos;
  final VoidCallback? onAdd;
  final void Function(int index) onOpen;
  final void Function(String photoId) onDelete;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final photoIds = profile.photoIds;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Icon(
              PhosphorIconsBold.imagesSquare,
              size: 16,
              color: palette.kumkum,
            ),
            const SizedBox(width: 6),
            Text(
              l10n.myProfilePhotos,
              style: Theme.of(context).textTheme.titleSmall,
            ),
            const Spacer(),
            Text(
              l10n.myProfilePhotoCount(photoIds.length, maxPhotos),
              style: TextStyle(color: palette.textMuted, fontSize: 12),
            ),
          ],
        ),
        const SizedBox(height: 4),
        Text(
          photoIds.isEmpty
              ? l10n.myProfileAddUpToPhotos(maxPhotos)
              : l10n.myProfileTapToPreview,
          style: TextStyle(color: palette.textSecondary, fontSize: 12),
        ),
        const SizedBox(height: 12),
        SizedBox(
          height: 104,
          child: ListView(
            scrollDirection: Axis.horizontal,
            children: [
              for (var index = 0; index < photoIds.length; index++)
                Padding(
                  padding: const EdgeInsets.only(right: 10),
                  child: _PhotoThumb(
                    profileId: profile.id,
                    photoId: photoIds[index],
                    isPrimary: index == 0,
                    onTap: () => onOpen(index),
                    onDelete: busy ? null : () => onDelete(photoIds[index]),
                  ),
                ),
              if (photoIds.length < maxPhotos)
                AppTapScale(
                  onTap: onAdd,
                  child: Container(
                    width: 84,
                    height: 84,
                    decoration: BoxDecoration(
                      color: palette.card,
                      borderRadius: BorderRadius.circular(16),
                      border: Border.all(
                        color: palette.kumkum.withValues(alpha: 0.4),
                        style: BorderStyle.solid,
                      ),
                    ),
                    child: busy
                        ? const Center(child: CircularProgressIndicator())
                        : Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Icon(
                                PhosphorIconsBold.cameraPlus,
                                color: palette.kumkum,
                              ),
                              const SizedBox(height: 4),
                              Text(
                                AppLocalizations.of(context).commonAdd,
                                style: TextStyle(
                                  fontSize: 11,
                                  fontWeight: FontWeight.w700,
                                  color: palette.kumkum,
                                ),
                              ),
                            ],
                          ),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

class _PhotoThumb extends StatelessWidget {
  const _PhotoThumb({
    required this.profileId,
    required this.photoId,
    required this.isPrimary,
    required this.onTap,
    required this.onDelete,
  });

  final String profileId;
  final String photoId;
  final bool isPrimary;
  final VoidCallback onTap;
  final VoidCallback? onDelete;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return SizedBox(
      width: 92,
      height: 100,
      child: Stack(
        clipBehavior: Clip.none,
        children: [
          Positioned(
            left: 0,
            top: 6,
            child: AppTapScale(
              onTap: onTap,
              child: Container(
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(16),
                  border: isPrimary
                      ? Border.all(color: palette.kumkum, width: 2)
                      : null,
                ),
                padding: const EdgeInsets.all(2),
                child: ProfilePhoto(
                  profileId: profileId,
                  photoId: photoId,
                  size: 80,
                ),
              ),
            ),
          ),
          if (isPrimary)
            Positioned(
              left: 6,
              bottom: 0,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
                decoration: BoxDecoration(
                  color: palette.kumkum,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  AppLocalizations.of(context).myProfileMainPhotoBadge,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 9,
                    fontWeight: FontWeight.w800,
                    letterSpacing: 0.4,
                  ),
                ),
              ),
            ),
          Positioned(
            right: 0,
            top: 0,
            child: AppTapScale(
              onTap: onDelete,
              child: Container(
                width: 24,
                height: 24,
                decoration: BoxDecoration(
                  color: palette.card,
                  shape: BoxShape.circle,
                  border: Border.all(color: palette.border),
                ),
                alignment: Alignment.center,
                child: Icon(
                  PhosphorIconsBold.x,
                  size: 12,
                  color: palette.error,
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _ProfileStat extends StatelessWidget {
  const _ProfileStat({
    required this.icon,
    required this.label,
    required this.value,
    required this.colors,
  });

  final IconData icon;
  final String label;
  final String value;
  final List<Color> colors;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 16, horizontal: 12),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: colors,
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(18),
        boxShadow: AppElevation.soft(colors.last),
      ),
      child: Column(
        children: [
          Icon(icon, color: Colors.white, size: 20),
          const SizedBox(height: 8),
          Text(
            value,
            style: const TextStyle(
              color: Colors.white,
              fontSize: 20,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            label,
            style: TextStyle(
              color: Colors.white.withValues(alpha: 0.85),
              fontSize: 11,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}
