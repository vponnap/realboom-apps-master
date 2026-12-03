import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../theme/app_theme.dart';

/// A small "what is this?" affordance for a form field.
///
/// Several fields on this form are unambiguous to some of the audience and
/// opaque to the rest — gothram and nakshatra mean nothing to a younger
/// applicant filling their own profile, while a parent filling it in knows them
/// cold. Rather than lengthen every label into a sentence, the explanation
/// hides behind an icon for whoever needs it.
///
/// Deliberately a sheet, not a tooltip: a tooltip needs a hover the phone
/// doesn't have, and can't hold two sentences comfortably.
class FieldInfoButton extends StatelessWidget {
  const FieldInfoButton({
    super.key,
    required this.title,
    required this.message,
  });

  final String title;
  final String message;

  void _show(BuildContext context) {
    final palette = context.palette;
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      backgroundColor: palette.card,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 4, 24, 28),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(PhosphorIconsBold.info, size: 20, color: palette.kumkum),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      title,
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Text(
                message,
                style: AppTypography.relaxed(
                  TextStyle(color: palette.textSecondary, fontSize: 14),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return IconButton(
      icon: Icon(
        PhosphorIconsBold.info,
        size: 18,
        color: context.palette.textMuted,
      ),
      // Named so a screen reader announces the field it belongs to rather than
      // a bare "info".
      tooltip: 'About $title',
      onPressed: () => _show(context),
    );
  }
}
