import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/profile_enums.dart';

/// Small chip summarizing `ProfileVerificationLevel` — shown on the owner's
/// own profile and on other profiles alike, since both `AccountSelfResponse`
/// and `OtherProfileResponse` carry the same field.
class VerificationBadge extends StatelessWidget {
  const VerificationBadge({super.key, required this.level});

  final ProfileVerificationLevel level;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final (icon, color) = switch (level) {
      ProfileVerificationLevel.fullyVerified => (
        PhosphorIconsBold.sealCheck,
        palette.success,
      ),
      ProfileVerificationLevel.partiallyVerified => (
        PhosphorIconsBold.sealCheck,
        palette.kumkum,
      ),
      ProfileVerificationLevel.unverified => (
        PhosphorIconsBold.shieldWarning,
        palette.textMuted,
      ),
    };
    final label = level.label(l10n);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: color),
          const SizedBox(width: 4),
          Text(
            label,
            style: TextStyle(
              fontSize: 11,
              fontWeight: FontWeight.w700,
              color: color,
            ),
          ),
        ],
      ),
    );
  }
}
