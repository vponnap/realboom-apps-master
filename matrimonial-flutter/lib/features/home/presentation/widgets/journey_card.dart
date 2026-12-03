import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/journey_step.dart';

/// The "you are here, do this next" card at the top of Home.
///
/// Styled as the one prominent thing on the screen — it competes with the
/// quick-action grid on purpose, because a customer who follows this card is
/// always further along than one who browses the grid.
class JourneyCard extends StatelessWidget {
  const JourneyCard({super.key, required this.step});

  final JourneyStep step;

  /// A blocked profile is the one state the customer needs to feel differently
  /// about; everything else is an invitation, not a warning.
  bool get _isBlocked => step.stage == JourneyStage.profileRejected;

  /// "You are all set" is the one stage with nothing to actually do, so it
  /// collapses to a single line. Giving it the same eyebrow, body copy and
  /// full-width button as "3 people are waiting for your reply" spends the
  /// most space on the least information.
  bool get _isIdle => step.stage == JourneyStage.browsing;

  IconData get _icon => switch (step.stage) {
    JourneyStage.settingUp => PhosphorIconsBold.userPlus,
    JourneyStage.profileRejected => PhosphorIconsBold.warningCircle,
    JourneyStage.awaitingReview => PhosphorIconsBold.hourglassHigh,
    JourneyStage.completeProfile => PhosphorIconsBold.chartDonut,
    JourneyStage.replyToInterests => PhosphorIconsBold.heart,
    JourneyStage.startConversation => PhosphorIconsBold.chatCircleText,
    JourneyStage.sendFirstInterest => PhosphorIconsBold.magnifyingGlass,
    JourneyStage.browsing => PhosphorIconsBold.sparkle,
  };

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final accent = _isBlocked ? palette.error : palette.kumkum;

    if (_isIdle) return _compact(context, palette, accent);

    return Container(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(color: accent.withValues(alpha: 0.28)),
        boxShadow: AppElevation.card(palette.textPrimary),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Container(
                width: 40,
                height: 40,
                decoration: BoxDecoration(
                  color: accent.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(14),
                ),
                alignment: Alignment.center,
                child: Icon(_icon, color: accent, size: 20),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      AppLocalizations.of(context).journeyNextStepLabel,
                      style: TextStyle(
                        fontSize: 9,
                        fontWeight: FontWeight.w800,
                        letterSpacing: AppTypography.eyebrowLetterSpacing,
                        color: palette.textMuted,
                      ),
                    ),
                    const SizedBox(height: 3),
                    Text(
                      step.title,
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      step.message,
                      // Two lines is enough for every message in
                      // resolveJourneyStep; a third would only ever be padding.
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: palette.textSecondary,
                        fontSize: 12.5,
                        height: 1.35,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),
          AppTapScale(
            onTap: () => context.push(step.route),
            child: Container(
              width: double.infinity,
              padding: const EdgeInsets.symmetric(vertical: 12),
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topLeft,
                  end: Alignment.bottomRight,
                  colors: [accent, Color.lerp(accent, Colors.black, 0.28)!],
                ),
                borderRadius: BorderRadius.circular(16),
              ),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(
                    step.actionLabel,
                    style: const TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(width: 6),
                  const Icon(
                    PhosphorIconsBold.arrowRight,
                    color: Colors.white,
                    size: 16,
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  /// One tappable line: icon, what's happening, chevron. Same information,
  /// about a third of the height.
  Widget _compact(BuildContext context, AppPalette palette, Color accent) {
    return AppTapScale(
      onTap: () => context.push(step.route),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
        decoration: BoxDecoration(
          color: palette.card,
          borderRadius: BorderRadius.circular(18),
          border: Border.all(color: palette.border),
        ),
        child: Row(
          children: [
            Container(
              width: 34,
              height: 34,
              decoration: BoxDecoration(
                color: accent.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(11),
              ),
              alignment: Alignment.center,
              child: Icon(_icon, color: accent, size: 18),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    step.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      fontWeight: FontWeight.w800,
                      fontSize: 14,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    step.actionLabel,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: accent,
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
            ),
            Icon(
              PhosphorIconsBold.caretRight,
              size: 16,
              color: palette.textMuted,
            ),
          ],
        ),
      ),
    );
  }
}
