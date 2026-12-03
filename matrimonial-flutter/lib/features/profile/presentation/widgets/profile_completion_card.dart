import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/profile.dart';

/// One unfilled thing, named the way the customer would name it.
typedef MissingField = ({String label, IconData icon});

/// Nudges the customer towards a fuller profile, which is the single biggest
/// lever they have on match quality.
///
/// The percentage is the server's (`ProfileCompletionCalculator`) — never
/// recomputed here, so the number can't drift from the one the rest of the
/// platform uses. The *list* of what's missing is derived locally from the
/// same field set that calculator walks, because the API sends only the total;
/// if a field is ever added there, add it here too or the list will quietly
/// under-report.
class ProfileCompletionCard extends StatelessWidget {
  const ProfileCompletionCard({
    super.key,
    required this.profile,
    required this.onComplete,
  });

  final MyProfile profile;
  final VoidCallback onComplete;

  static List<MissingField> missingFields(
    MyProfile profile,
    AppLocalizations l10n,
  ) {
    return [
      if (profile.photoIds.isEmpty)
        (label: l10n.profileCompletionAPhoto, icon: PhosphorIconsBold.camera),
      if (profile.heightCm == null)
        (label: l10n.profileFieldHeight, icon: PhosphorIconsBold.ruler),
      if (_blank(profile.community))
        (label: l10n.profileFieldCommunity, icon: PhosphorIconsBold.usersFour),
      if (_blank(profile.religion))
        (label: l10n.profileFieldReligion, icon: PhosphorIconsBold.church),
      if (_blank(profile.motherTongue))
        (label: l10n.profileFieldMotherTongue, icon: PhosphorIconsBold.translate),
      if (_blank(profile.education))
        (label: l10n.profileFieldEducation, icon: PhosphorIconsBold.graduationCap),
      if (_blank(profile.profession))
        (label: l10n.profileFieldProfession, icon: PhosphorIconsBold.briefcase),
      if (profile.annualIncome == null)
        (label: l10n.profileFieldAnnualIncome, icon: PhosphorIconsBold.coins),
      if (_blank(profile.country))
        (label: l10n.profileFieldCountry, icon: PhosphorIconsBold.globe),
      if (_blank(profile.state))
        (label: l10n.profileFieldState, icon: PhosphorIconsBold.mapTrifold),
      if (_blank(profile.city))
        (label: l10n.profileFieldCity, icon: PhosphorIconsBold.buildings),
      if (_blank(profile.aboutMe))
        (label: l10n.profileCompletionAboutYou, icon: PhosphorIconsBold.chatCircleText),
      if (profile.diet == null)
        (label: l10n.profileFieldDiet, icon: PhosphorIconsBold.forkKnife),
      if (_blank(profile.gothram))
        (label: l10n.profileFieldGothram, icon: PhosphorIconsBold.star),
      if (_blank(profile.nakshatra))
        (label: l10n.profileFieldNakshatra, icon: PhosphorIconsBold.moonStars),
      if (profile.bodyType == null)
        (label: l10n.profileFieldBodyType, icon: PhosphorIconsBold.person),
      if (profile.familyType == null)
        (label: l10n.profileFieldFamilyType, icon: PhosphorIconsBold.house),
      if (profile.familyValues == null)
        (label: l10n.profileFieldFamilyValues, icon: PhosphorIconsBold.heart),
      if (profile.createdBy == null)
        (
          label: l10n.profileCompletionWhoCreated,
          icon: PhosphorIconsBold.userCircle,
        ),
    ];
  }

  static bool _blank(String? value) => value == null || value.trim().isEmpty;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final percentage = profile.completionPercentage.clamp(0, 100);
    final missing = missingFields(profile, l10n);
    final complete = missing.isEmpty;

    return Container(
      margin: const EdgeInsets.only(bottom: 16),
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
        boxShadow: AppElevation.card(palette.textPrimary),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              _CompletionRing(percentage: percentage),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      complete
                          ? l10n.profileCompletionCompleteTitle
                          : l10n.profileCompletionPercentTitle(percentage),
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      complete
                          ? l10n.profileCompletionCompleteSubtitle
                          : l10n.profileCompletionIncompleteSubtitle,
                      style: TextStyle(
                        color: palette.textSecondary,
                        fontSize: 13,
                        height: 1.35,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          if (!complete) ...[
            const SizedBox(height: 16),
            // Only the first few, so this reads as an invitation rather than a
            // list of chores. The count carries the rest.
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final field in missing.take(4)) _MissingChip(field: field),
                if (missing.length > 4)
                  _MissingChip(
                    field: (
                      label: l10n.profileCompletionMoreCount(missing.length - 4),
                      icon: PhosphorIconsBold.dotsThree,
                    ),
                  ),
              ],
            ),
            const SizedBox(height: 14),
            AppTapScale(
              onTap: onComplete,
              child: Row(
                children: [
                  Text(
                    l10n.profileCompletionCompleteButton,
                    style: TextStyle(
                      color: palette.kumkum,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(width: 4),
                  Icon(
                    PhosphorIconsBold.arrowRight,
                    size: 16,
                    color: palette.kumkum,
                  ),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _CompletionRing extends StatelessWidget {
  const _CompletionRing({required this.percentage});

  final int percentage;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return SizedBox(
      width: 58,
      height: 58,
      child: Stack(
        alignment: Alignment.center,
        children: [
          SizedBox(
            width: 58,
            height: 58,
            child: TweenAnimationBuilder<double>(
              duration: const Duration(milliseconds: 650),
              curve: Curves.easeOutCubic,
              tween: Tween(begin: 0, end: percentage / 100),
              builder: (context, value, _) => CircularProgressIndicator(
                value: value,
                strokeWidth: 6,
                strokeCap: StrokeCap.round,
                backgroundColor: palette.border,
                valueColor: AlwaysStoppedAnimation(
                  percentage >= 100 ? palette.success : palette.kumkum,
                ),
              ),
            ),
          ),
          Text(
            '$percentage%',
            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13),
          ),
        ],
      ),
    );
  }
}

class _MissingChip extends StatelessWidget {
  const _MissingChip({required this.field});

  final MissingField field;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: palette.pasupuSoft,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(field.icon, size: 13, color: palette.kumkum),
          const SizedBox(width: 5),
          Text(
            field.label,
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
