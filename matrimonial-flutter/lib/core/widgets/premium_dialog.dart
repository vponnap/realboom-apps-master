import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../theme/app_theme.dart';

/// A branded confirmation dialog (icon medallion + rounded card + colored
/// primary action) used everywhere a plain `showDialog(AlertDialog(...))`
/// would otherwise look like generic Material rather than the rest of the
/// app's premium treatment. Returns true if confirmed, false/null otherwise.
Future<bool?> showPremiumConfirmDialog(
  BuildContext context, {
  required IconData icon,
  required String title,
  required String message,
  required String confirmLabel,
  String cancelLabel = 'Cancel',
  bool destructive = false,
}) {
  return showDialog<bool>(
    context: context,
    builder: (context) {
      final palette = context.palette;
      final accent = destructive ? palette.error : palette.kumkum;
      final badgeBg = destructive
          ? palette.error.withValues(alpha: 0.12)
          : palette.pasupuSoft;

      return Dialog(
        backgroundColor: palette.card,
        insetPadding: const EdgeInsets.symmetric(horizontal: 32),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(28, 32, 28, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 72,
                height: 72,
                decoration: BoxDecoration(
                  color: badgeBg,
                  shape: BoxShape.circle,
                ),
                child: Icon(icon, color: accent, size: 34),
              ),
              const SizedBox(height: 20),
              Text(
                title,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 10),
              Text(
                message,
                textAlign: TextAlign.center,
                style: AppTypography.relaxed(
                  TextStyle(color: palette.textSecondary),
                ),
              ),
              const SizedBox(height: 26),
              // No CrossAxisAlignment.stretch here: this Row sits in a
              // MainAxisSize.min Column, so its vertical space is unbounded and
              // stretch forces h=Infinity on the children. That threw during
              // layout and took the whole dialog subtree with it — leaving only
              // the Dialog's own material on screen, which read as "the dialog
              // is just an elevation". Both buttons size themselves anyway.
              Row(
                children: [
                  // 2:3 against the confirm button. It was an unflexed
                  // Expanded against flex 6, which left Cancel about a seventh
                  // of the row - too narrow to render its own label.
                  Expanded(
                    flex: 2,
                    child: SizedBox(
                      height: 52,
                      child: OutlinedButton(
                        style: OutlinedButton.styleFrom(
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(16),
                          ),
                          side: BorderSide(color: palette.border),
                          foregroundColor: palette.textSecondary,
                        ),
                        onPressed: () => Navigator.pop(context, false),
                        child: Text(
                          cancelLabel,
                          style: const TextStyle(fontWeight: FontWeight.w600),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    flex: 3,
                    child: SizedBox(
                      height: 52,
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          gradient: LinearGradient(
                            begin: Alignment.topLeft,
                            end: Alignment.bottomRight,
                            colors: [
                              accent,
                              Color.lerp(accent, Colors.black, 0.3)!,
                            ],
                          ),
                          borderRadius: BorderRadius.circular(16),
                          boxShadow: [
                            BoxShadow(
                              color: accent.withValues(alpha: 0.35),
                              blurRadius: 16,
                              offset: const Offset(0, 8),
                            ),
                          ],
                        ),
                        child: Material(
                          color: Colors.transparent,
                          child: InkWell(
                            borderRadius: BorderRadius.circular(16),
                            onTap: () => Navigator.pop(context, true),
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 8,
                              ),
                              child: Center(
                                child: FittedBox(
                                  fit: BoxFit.scaleDown,
                                  child: Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Icon(
                                        destructive
                                            ? PhosphorIconsBold.trash
                                            : PhosphorIconsBold.checkCircle,
                                        color: Colors.white,
                                        size: 18,
                                      ),
                                      const SizedBox(width: 8),
                                      Text(
                                        confirmLabel,
                                        style: const TextStyle(
                                          color: Colors.white,
                                          fontWeight: FontWeight.w700,
                                          fontSize: 15,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      );
    },
  );
}
