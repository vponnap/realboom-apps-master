import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../favorites/providers/favorites_providers.dart';
import '../../../profile/presentation/widgets/profile_photo.dart';

/// An image-forward "explore grid" card (Instagram/Facebook Discover style)
/// shared by Search results, Home's "Suggested for you" and the Shortlist.
/// The listing responses now carry `primaryPhotoId`, so a profile with a
/// photo shows it here; the bytes endpoint still applies its own per-viewer
/// gating (blurred until a mutual match). Every profile a search/match
/// result can ever surface is
/// APPROVED (the backend only returns approved profiles here), so the
/// verified badge is always shown rather than conditionally checked.
class ProfileResultCard extends ConsumerWidget {
  const ProfileResultCard({
    super.key,
    required this.profileId,
    required this.fullName,
    this.age,
    this.city,
    this.state,
    this.community,
    this.photoId,
  });

  final String profileId;
  final String fullName;

  /// Null where the listing endpoint doesn't return it (the favorites/
  /// shortlist response carries only id + name), so the title falls back to
  /// just the name rather than rendering "Name, null".
  final int? age;
  final String? city;
  final String? state;
  final String? community;

  /// Primary photo id from the listing response, when the profile has one.
  /// Null renders ProfilePhoto's placeholder, as before.
  final String? photoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final locationParts = [
      if (city != null && city!.isNotEmpty) city,
      if (state != null && state!.isNotEmpty) state,
    ].whereType<String>().join(', ');
    final isFavoritedAsync = ref.watch(isFavoritedProvider(profileId));
    final isFavorited = isFavoritedAsync.value ?? false;
    final favoriteBusy = ref.watch(favoriteActionControllerProvider).isLoading;

    return AppTapScale(
      onTap: () => context.push('/profile/$profileId'),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(22),
        child: Container(
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(22),
            boxShadow: AppElevation.card(palette.textPrimary),
          ),
          child: AspectRatio(
            aspectRatio: 0.8,
            child: Stack(
              fit: StackFit.expand,
              children: [
                ProfilePhoto(
                  profileId: profileId,
                  photoId: photoId,
                  size: double.infinity,
                  borderRadius: BorderRadius.zero,
                ),
                DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [
                        Colors.transparent,
                        Colors.black.withValues(alpha: 0.15),
                        Colors.black.withValues(alpha: 0.72),
                      ],
                      stops: const [0.45, 0.7, 1],
                    ),
                  ),
                ),
                Positioned(
                  left: 10,
                  top: 10,
                  child: Container(
                    padding: const EdgeInsets.all(5),
                    decoration: BoxDecoration(
                      color: Colors.black.withValues(alpha: 0.35),
                      shape: BoxShape.circle,
                    ),
                    child: const Icon(
                      PhosphorIconsBold.sealCheck,
                      size: 15,
                      color: Colors.white,
                    ),
                  ),
                ),
                Positioned(
                  right: 8,
                  top: 8,
                  child: AppTapScale(
                    onTap: favoriteBusy
                        ? null
                        : () => ref
                              .read(favoriteActionControllerProvider.notifier)
                              .toggle(
                                profileId,
                                currentlyFavorited: isFavorited,
                              ),
                    child: Container(
                      width: 32,
                      height: 32,
                      decoration: BoxDecoration(
                        color: Colors.black.withValues(alpha: 0.35),
                        shape: BoxShape.circle,
                      ),
                      alignment: Alignment.center,
                      child: Icon(
                        isFavorited
                            ? PhosphorIconsFill.bookmarkSimple
                            : PhosphorIconsBold.bookmarkSimple,
                        size: 16,
                        color: isFavorited ? palette.pasupu : Colors.white,
                      ),
                    ),
                  ),
                ),
                Positioned(
                  left: 12,
                  right: 12,
                  bottom: 10,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        age != null ? '$fullName, $age' : fullName,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: Colors.white,
                          fontWeight: FontWeight.w800,
                          fontSize: 15,
                        ),
                      ),
                      if (locationParts.isNotEmpty) ...[
                        const SizedBox(height: 2),
                        Row(
                          children: [
                            const Icon(
                              PhosphorIconsBold.mapPin,
                              size: 11,
                              color: Colors.white,
                            ),
                            const SizedBox(width: 3),
                            Expanded(
                              child: Text(
                                locationParts,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(
                                  color: Colors.white.withValues(alpha: 0.9),
                                  fontSize: 11.5,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ],
                      if (community != null && community!.isNotEmpty) ...[
                        const SizedBox(height: 6),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 8,
                            vertical: 3,
                          ),
                          decoration: BoxDecoration(
                            color: Colors.white.withValues(alpha: 0.22),
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            community!,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(
                              fontSize: 10.5,
                              fontWeight: FontWeight.w700,
                              color: Colors.white,
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
