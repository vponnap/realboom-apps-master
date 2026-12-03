import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/journey_step.dart';

/// The whole journey on one line: Profile → Approved → Searching → Matched →
/// Talking, with everything behind the customer ticked and the stage they're on
/// picked out.
///
/// Sits above the next-step card because the two answer different questions —
/// this one is "where am I", the card is "what do I do". It's also the thing
/// that makes the product's shape readable in a demo without anyone narrating
/// it.
class JourneyTracker extends StatelessWidget {
  const JourneyTracker({super.key, required this.milestones});

  final List<JourneyMilestone> milestones;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    return Container(
      padding: const EdgeInsets.fromLTRB(14, 14, 14, 12),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Without a label the strip is five dots nobody has to interpret;
          // with one it reads as progress towards something.
          Padding(
            padding: const EdgeInsets.only(left: 2, bottom: 10),
            child: Text(
              AppLocalizations.of(context).journeyYourJourneyLabel,
              style: TextStyle(
                fontSize: 9,
                fontWeight: FontWeight.w800,
                letterSpacing: AppTypography.eyebrowLetterSpacing,
                color: palette.textMuted,
              ),
            ),
          ),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              for (var i = 0; i < milestones.length; i++)
                Expanded(
                  child: _Milestone(
                    milestone: milestones[i],
                    isFirst: i == 0,
                    isLast: i == milestones.length - 1,
                    // The connector to the left is filled only when the step
                    // before it is also behind you, so the filled run always
                    // reads as one continuous line of progress.
                    previousDone: i > 0 && milestones[i - 1].done,
                  ),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

class _Milestone extends StatelessWidget {
  const _Milestone({
    required this.milestone,
    required this.isFirst,
    required this.isLast,
    required this.previousDone,
  });

  final JourneyMilestone milestone;
  final bool isFirst;
  final bool isLast;
  final bool previousDone;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final reached = milestone.done || milestone.current;
    final accent = milestone.done
        ? palette.success
        : milestone.current
        ? palette.kumkum
        : palette.textMuted;

    return Column(
      children: [
        SizedBox(
          height: 26,
          child: Row(
            children: [
              Expanded(
                child: isFirst
                    ? const SizedBox.shrink()
                    : _Connector(filled: previousDone),
              ),
              Container(
                width: 24,
                height: 24,
                decoration: BoxDecoration(
                  color: milestone.done
                      ? palette.success
                      : milestone.current
                      ? palette.kumkum.withValues(alpha: 0.14)
                      : Colors.transparent,
                  shape: BoxShape.circle,
                  border: Border.all(
                    color: reached ? accent : palette.border,
                    width: 2,
                  ),
                ),
                alignment: Alignment.center,
                child: milestone.done
                    ? const Icon(
                        PhosphorIconsBold.check,
                        size: 12,
                        color: Colors.white,
                      )
                    : milestone.current
                    ? Container(
                        width: 8,
                        height: 8,
                        decoration: BoxDecoration(
                          color: palette.kumkum,
                          shape: BoxShape.circle,
                        ),
                      )
                    : null,
              ),
              Expanded(
                child: isLast
                    ? const SizedBox.shrink()
                    : _Connector(filled: milestone.done),
              ),
            ],
          ),
        ),
        const SizedBox(height: 6),
        Text(
          milestone.label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          textAlign: TextAlign.center,
          style: TextStyle(
            fontSize: 10,
            fontWeight: milestone.current ? FontWeight.w800 : FontWeight.w600,
            color: reached ? palette.textPrimary : palette.textMuted,
          ),
        ),
      ],
    );
  }
}

class _Connector extends StatelessWidget {
  const _Connector({required this.filled});

  final bool filled;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      height: 2,
      color: filled ? palette.success : palette.border,
    );
  }
}
