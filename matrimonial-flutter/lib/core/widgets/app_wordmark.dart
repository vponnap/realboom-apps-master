import 'package:flutter/material.dart';

import '../../l10n/generated/app_localizations.dart';
import '../theme/app_theme.dart';
import 'app_logo.dart';

/// Logo + name lockup used on the splash screen, login header, and
/// anywhere else the full brand identity (not just the mark) is shown.
/// The name is set in an elegant serif ([AppTypography.displaySerif]) —
/// reserved for exactly this kind of brand moment — with a letter-spaced
/// caption and an optional tagline beneath, in the manner of established
/// matrimony brands' wordmarks rather than a plain sans-serif app title.
class AppWordmark extends StatelessWidget {
  const AppWordmark({
    super.key,
    this.logoSize = 72,
    this.axis = Axis.vertical,
    this.onSurfaceColor,
    this.showTagline = false,
  });

  final double logoSize;
  final Axis axis;

  /// Override text color — pass Colors.white when placed on a solid
  /// kumkum/pasupu background rather than the page background.
  final Color? onSurfaceColor;

  /// Shows a small italic tagline beneath the wordmark — used on the
  /// splash/onboarding screens, omitted elsewhere to keep things compact.
  final bool showTagline;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final titleColor = onSurfaceColor ?? palette.textPrimary;
    final subtitleColor =
        onSurfaceColor?.withValues(alpha: 0.82) ?? palette.kumkum;
    final taglineColor =
        onSurfaceColor?.withValues(alpha: 0.75) ?? palette.textSecondary;

    final title = Text(
      'Pasupu Kumkuma',
      style: AppTypography.displaySerif(
        size: axis == Axis.horizontal ? 22 : 30,
        weight: FontWeight.w700,
        color: titleColor,
      ),
    );
    final subtitle = Text(
      'M A T R I M O N Y',
      style: TextStyle(
        fontSize: 11,
        color: subtitleColor,
        letterSpacing: 4,
        fontWeight: FontWeight.w600,
      ),
    );
    final tagline = Padding(
      padding: const EdgeInsets.only(top: 10),
      child: Text(
        AppLocalizations.of(context).brandTagline,
        style: AppTypography.displaySerif(
          size: 13,
          weight: FontWeight.w500,
          style: FontStyle.italic,
          color: taglineColor,
        ),
      ),
    );

    final logo = AppLogo(size: logoSize);

    if (axis == Axis.horizontal) {
      return Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          logo,
          const SizedBox(width: 12),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [title, const SizedBox(height: 2), subtitle],
          ),
        ],
      );
    }

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        logo,
        const SizedBox(height: 18),
        title,
        const SizedBox(height: 6),
        subtitle,
        if (showTagline) tagline,
      ],
    );
  }
}
