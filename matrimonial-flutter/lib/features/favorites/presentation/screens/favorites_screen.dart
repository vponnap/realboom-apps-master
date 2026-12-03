import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../search/presentation/widgets/profile_result_card.dart';
import '../../providers/favorites_providers.dart';

class FavoritesScreen extends ConsumerWidget {
  const FavoritesScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final favoritesAsync = ref.watch(favoritesProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.favoritesTitle, showBackButton: true),
      body: favoritesAsync.when(
        loading: () => const AppSkeletonList(avatarSize: 52),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () => ref.invalidate(favoritesProvider),
        ),
        data: (favorites) {
          if (favorites.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.bookmarkSimple,
              title: l10n.favoritesEmptyTitle,
              subtitle: l10n.favoritesEmptySubtitle,
            );
          }
          // Saved-collection screens in social apps are photo-tile grids, not
          // thin text rows — so this reuses the very same ProfileResultCard
          // tile and 2-column/0.8-ratio grid as Search and Home's "Suggested
          // for you", which also gets the bookmark toggle (tap to un-shortlist)
          // for free. The favorites response carries only id + name, so the
          // tile renders without the age/location/community lines.
          return RefreshIndicator(
            onRefresh: () async => ref.invalidate(favoritesProvider),
            child: GridView.builder(
              padding: const EdgeInsets.all(16),
              gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                crossAxisCount: 2,
                mainAxisSpacing: 12,
                crossAxisSpacing: 12,
                childAspectRatio: 0.8,
              ),
              itemCount: favorites.length,
              itemBuilder: (context, index) {
                final favorite = favorites[index];
                return ProfileResultCard(
                  profileId: favorite.profileId,
                  fullName: favorite.fullName,
                  photoId: favorite.primaryPhotoId,
                );
              },
            ),
          );
        },
      ),
    );
  }
}
