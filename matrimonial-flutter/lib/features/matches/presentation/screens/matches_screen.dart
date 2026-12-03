import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../search/domain/search_models.dart';
import '../../../search/presentation/widgets/profile_result_card.dart';
import '../../../search/providers/search_controller.dart';

/// The full list of suggested matches.
///
/// These were only ever visible as a horizontal strip of eight on Home, which
/// makes the app's own ranking the least browsable thing in it. Same provider
/// and same card as that strip — this is a fuller view of existing data, not a
/// second source of truth for what a match is.
class MatchesScreen extends ConsumerWidget {
  const MatchesScreen({super.key});

  /// No confirmation dialog: this is reversible for as long as the snackbar is
  /// up, and it is private — nobody is told, and the profile stays findable in
  /// search. A modal per card would make clearing a stale list a chore, which
  /// is the whole reason this exists.
  Future<void> _dismiss(
    BuildContext context,
    WidgetRef ref,
    MatchResult match,
  ) async {
    final messenger = ScaffoldMessenger.of(context);
    // Captured up front, and the Undo callback below must keep using this
    // rather than `ref`: the snackbar belongs to the app-level ScaffoldMessenger
    // and stays up after this screen is popped, at which point touching `ref`
    // throws "Using ref when a widget is about to or has been unmounted is
    // unsafe" and Undo silently does nothing. The notifier is keepAlive so this
    // handle stays usable for as long as the snackbar it is attached to.
    final l10n = AppLocalizations.of(context);
    final dismissal = ref.read(suggestionDismissalProvider.notifier);
    final removed = await dismissal.dismiss(match.profileId);
    if (removed == null) {
      messenger.showSnackBar(
        SnackBar(content: Text(l10n.matchesDismissFailed)),
      );
      return;
    }
    messenger
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Text(l10n.matchesRemoved(match.fullName)),
          // Neither of these is cosmetic. SnackBar computes
          // `persist = persist ?? action != null`, so merely having an Undo
          // action made this one stay up indefinitely - and with no close icon
          // the only way to get rid of it was to tap Undo, which reverses the
          // dismissal the customer just asked for. `persist: false` restores
          // the timeout; `showCloseIcon` gives them a way out that isn't
          // "undo your own action".
          persist: false,
          showCloseIcon: true,
          // Long enough to read a name and change your mind, short enough not
          // to sit over the bottom navigation bar.
          duration: const Duration(seconds: 5),
          action: SnackBarAction(
            label: l10n.matchesUndo,
            onPressed: () => dismissal.undo(match.profileId),
          ),
        ),
      );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final matchesAsync = ref.watch(suggestedMatchesProvider);
    // Only the busy flag - what keeps the notifier alive across its own await
    // is `keepAlive: true` on SuggestionDismissal itself, not this watch. An
    // autoDispose one was being disposed mid-flight, so the post-await
    // `removeLocally` threw and the dismissed card stayed in the grid.
    final dismissing = ref.watch(suggestionDismissalProvider).isLoading;

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.matchesTitle,
        subtitle: l10n.matchesSubtitle,
        showBackButton: true,
      ),
      body: matchesAsync.when(
        loading: () => const AppSkeletonList(),
        error: (error, _) => AppErrorState(
          message: friendlyErrorMessage(error),
          onRetry: () => ref.invalidate(suggestedMatchesProvider),
        ),
        data: (matches) {
          if (matches.isEmpty) {
            return AppEmptyState(
              icon: PhosphorIconsBold.sparkle,
              title: l10n.matchesEmptyTitle,
              // Names the actual lever rather than telling them to wait: an
              // empty result here is almost always missing preferences.
              subtitle: l10n.matchesEmptySubtitle,
            );
          }
          return RefreshIndicator(
            onRefresh: () async => ref.invalidate(suggestedMatchesProvider),
            child: GridView.builder(
              padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
              gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                crossAxisCount: 2,
                crossAxisSpacing: 12,
                mainAxisSpacing: 12,
                // Matches the 168x230 proportions the Home strip already uses,
                // so a card looks the same in both places.
                childAspectRatio: 168 / 230,
              ),
              itemCount: matches.length,
              itemBuilder: (context, index) {
                final MatchResult match = matches[index];
                // The dismiss affordance is added here rather than inside
                // ProfileResultCard because that card is shared with search
                // results and the Home strip, where "not interested" has no
                // meaning — search is a deliberate lookup, not a suggestion.
                return Stack(
                  children: [
                    Positioned.fill(
                      child: ProfileResultCard(
                        profileId: match.profileId,
                        fullName: match.fullName,
                        age: match.age,
                        city: match.city,
                        state: match.state,
                        community: match.community,
                        photoId: match.primaryPhotoId,
                      ),
                    ),
                    Positioned(
                      top: 6,
                      right: 6,
                      child: _DismissButton(
                        onPressed: dismissing
                            ? null
                            : () => _dismiss(context, ref, match),
                      ),
                    ),
                  ],
                );
              },
            ),
          );
        },
      ),
    );
  }
}

/// Small, deliberately low-contrast: a suggestion list is for browsing, and a
/// loud X on every card would read as the primary action.
class _DismissButton extends StatelessWidget {
  const _DismissButton({required this.onPressed});

  /// Null while another dismissal is in flight - a second tap would race the
  /// first through the same single-slot notifier.
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.black.withValues(alpha: 0.45),
      shape: const CircleBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onPressed,
        child: const Padding(
          padding: EdgeInsets.all(6),
          child: Icon(PhosphorIconsBold.x, size: 14, color: Colors.white),
        ),
      ),
    );
  }
}
