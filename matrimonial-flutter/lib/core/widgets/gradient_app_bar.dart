import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../theme/app_theme.dart';

/// A kumkum→pasupu gradient app bar used across the main tabs (Search,
/// Interests, Messages, Profile, Notifications) so the premium brand
/// treatment introduced on Home/Splash carries through the whole shell,
/// not just the first screen a user sees.
class GradientAppBar extends StatelessWidget implements PreferredSizeWidget {
  const GradientAppBar({
    super.key,
    required this.title,
    this.subtitle,
    this.actions,
    this.bottom,
    this.showBackButton = false,
    this.leading,
  });

  final String title;
  final String? subtitle;
  final List<Widget>? actions;
  final PreferredSizeWidget? bottom;
  final bool showBackButton;

  /// Sits after the back button, before the title — for a screen whose subject
  /// is a person, so the header can show who.
  final Widget? leading;

  @override
  Size get preferredSize => Size.fromHeight(
    (subtitle != null ? 76 : 64) + (bottom?.preferredSize.height ?? 0),
  );

  /// Pops when there is something to pop, and otherwise goes home rather than
  /// doing nothing at all. A screen can be entered with an empty stack — a
  /// `go` from elsewhere in the app, or (on web) a pasted/reloaded deep link
  /// like `/#/payments` — and `maybePop` alone leaves the arrow inert there.
  void _back(BuildContext context) {
    if (context.canPop()) {
      context.pop();
      return;
    }
    context.go('/home');
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          colors: [
            AppColors.kumkumDark,
            AppColors.kumkum,
            AppColors.pasupuDark,
          ],
          stops: [0, 0.6, 1],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: Column(
          children: [
            SizedBox(
              height: subtitle != null ? 76 : 64,
              child: Row(
                children: [
                  if (showBackButton)
                    IconButton(
                      onPressed: () => _back(context),
                      icon: const Icon(
                        PhosphorIconsBold.arrowLeft,
                        color: Colors.white,
                      ),
                    )
                  else
                    const SizedBox(width: 20),
                  if (leading != null) ...[leading!, const SizedBox(width: 10)],
                  Expanded(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          title,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 18,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        if (subtitle != null)
                          Text(
                            subtitle!,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: Colors.white.withValues(alpha: 0.85),
                              fontSize: 12,
                            ),
                          ),
                      ],
                    ),
                  ),
                  if (actions != null)
                    ...actions!.map(
                      (action) => IconTheme(
                        data: const IconThemeData(color: Colors.white),
                        child: DefaultTextStyle(
                          style: const TextStyle(color: Colors.white),
                          child: action,
                        ),
                      ),
                    )
                  else
                    const SizedBox(width: 20),
                ],
              ),
            ),
            if (bottom != null) bottom!,
          ],
        ),
      ),
    );
  }
}
