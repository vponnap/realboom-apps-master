import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

class AppSectionLabel extends StatelessWidget {
  const AppSectionLabel(this.text, {super.key, this.padding});

  final String text;
  final EdgeInsetsGeometry? padding;

  @override
  Widget build(BuildContext context) {
    final label = Text(
      text.toUpperCase(),
      style: Theme.of(context).textTheme.labelSmall?.copyWith(
            color: context.palette.textMuted,
          ),
    );
    if (padding == null) return label;
    return Padding(padding: padding!, child: label);
  }
}

class AppSectionHeader extends StatelessWidget {
  const AppSectionHeader({
    super.key,
    required this.title,
    this.action,
    this.onAction,
  });

  final String title;
  final String? action;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: [
        Expanded(
          child: Text(
            title,
            style: Theme.of(context).textTheme.titleSmall?.copyWith(
                  color: palette.textPrimary,
                ),
          ),
        ),
        if (action != null && onAction == null)
          Text(
            action!,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: palette.textSecondary,
                ),
          )
        else if (action != null)
          TextButton(
            onPressed: onAction,
            style: TextButton.styleFrom(
              foregroundColor: palette.primary,
              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
              minimumSize: Size.zero,
              tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              textStyle: Theme.of(context).textTheme.labelMedium,
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(action!),
                const SizedBox(width: 2),
                const Icon(Icons.chevron_right_rounded, size: 14),
              ],
            ),
          ),
      ],
    );
  }
}

class AppMenuGroup extends StatelessWidget {
  const AppMenuGroup({
    super.key,
    required this.children,
    this.borderRadius = 18,
  });

  final List<Widget> children;
  final double borderRadius;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(borderRadius),
        border: Border.all(color: palette.border),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.03),
            blurRadius: 8,
            offset: const Offset(0, 2),
          ),
        ],
      ),
      child: Column(
        children: [
          for (var i = 0; i < children.length; i++) ...[
            children[i],
            if (i < children.length - 1)
              Divider(height: 1, indent: 60, color: palette.border),
          ],
        ],
      ),
    );
  }
}

class AppEmptyState extends StatelessWidget {
  const AppEmptyState({
    super.key,
    required this.icon,
    required this.title,
    required this.subtitle,
    this.actionLabel,
    this.onAction,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        // A short fade+rise on arrival — empty states are otherwise the
        // single most static screen in the app (nothing to load, nothing to
        // animate in), so without this they read as a dead end rather than
        // a designed state.
        child: TweenAnimationBuilder<double>(
          tween: Tween(begin: 0, end: 1),
          duration: const Duration(milliseconds: 420),
          curve: Curves.easeOutCubic,
          builder: (context, value, child) => Opacity(
            opacity: value,
            child: Transform.translate(
              offset: Offset(0, (1 - value) * 14),
              child: child,
            ),
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 76,
                height: 76,
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    colors: [
                      palette.primary.withValues(alpha: 0.14),
                      palette.primary.withValues(alpha: 0.05),
                    ],
                    begin: Alignment.topLeft,
                    end: Alignment.bottomRight,
                  ),
                  shape: BoxShape.circle,
                ),
                child: Icon(icon, size: 34, color: palette.primary),
              ),
              const SizedBox(height: 18),
              Text(
                title,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 6),
              Text(
                subtitle,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: palette.textMuted,
                    ),
              ),
              if (actionLabel != null && onAction != null) ...[
                const SizedBox(height: 20),
                FilledButton(
                  onPressed: onAction,
                  child: Text(actionLabel!),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class AppErrorBanner extends StatefulWidget {
  const AppErrorBanner({super.key, required this.message});

  final String message;

  @override
  State<AppErrorBanner> createState() => _AppErrorBannerState();
}

class _AppErrorBannerState extends State<AppErrorBanner> with SingleTickerProviderStateMixin {
  late final AnimationController _controller =
      AnimationController(vsync: this, duration: const Duration(milliseconds: 260))..forward();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final curved = CurvedAnimation(parent: _controller, curve: Curves.easeOut);
    return FadeTransition(
      opacity: curved,
      child: SlideTransition(
        position: Tween<Offset>(begin: const Offset(0, -0.08), end: Offset.zero).animate(curved),
        child: Container(
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: palette.error.withValues(alpha: 0.08),
            borderRadius: AppRadius.cardLarge,
            border: Border.all(color: palette.error.withValues(alpha: 0.18)),
          ),
          child: Row(
            children: [
              Container(
                width: 28,
                height: 28,
                decoration: BoxDecoration(color: palette.error.withValues(alpha: 0.14), shape: BoxShape.circle),
                child: Icon(Icons.error_outline_rounded, color: palette.error, size: 16),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  widget.message,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: palette.error,
                        fontWeight: FontWeight.w700,
                      ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Full-state (screen cannot function) error with a recovery action.
/// Use [AppErrorBanner] instead for inline/form-level errors.
class AppErrorState extends StatelessWidget {
  const AppErrorState({
    super.key,
    required this.message,
    required this.onRetry,
    this.title = 'Something went wrong',
    this.supportLabel,
    this.onSupport,
  });

  final String title;
  final String message;
  final VoidCallback onRetry;
  final String? supportLabel;
  final VoidCallback? onSupport;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 72,
              height: 72,
              decoration: BoxDecoration(
                color: palette.error.withValues(alpha: 0.1),
                shape: BoxShape.circle,
              ),
              child: Icon(Icons.error_outline_rounded, size: 36, color: palette.error),
            ),
            const SizedBox(height: 16),
            Text(title, textAlign: TextAlign.center, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 6),
            Text(
              message,
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(color: palette.textMuted),
            ),
            const SizedBox(height: 20),
            SizedBox(
              width: double.infinity,
              height: 48,
              child: FilledButton.icon(
                onPressed: onRetry,
                icon: const Icon(Icons.refresh_rounded, size: 18),
                label: const Text('Retry'),
              ),
            ),
            if (supportLabel != null && onSupport != null) ...[
              const SizedBox(height: 8),
              TextButton(onPressed: onSupport, child: Text(supportLabel!)),
            ],
          ],
        ),
      ),
    );
  }
}

/// Status states shared across onboarding, KYC, documents and payouts.
enum AppStatus { verified, pending, rejected, actionRequired, active, inactive }

/// Verified/Pending/Rejected/Action Required/Active/Inactive indicator.
///
/// Pairs an icon with the label so status is never conveyed by color alone.
class StatusPill extends StatelessWidget {
  const StatusPill(this.status, {super.key, this.label});

  final AppStatus status;
  final String? label;

  ({Color fg, Color bg, IconData icon, String text}) _spec(AppPalette palette) {
    switch (status) {
      case AppStatus.verified:
        return (fg: palette.success, bg: palette.success.withValues(alpha: 0.12), icon: Icons.verified_rounded, text: 'Verified');
      case AppStatus.active:
        return (fg: palette.success, bg: palette.success.withValues(alpha: 0.12), icon: Icons.check_circle_rounded, text: 'Active');
      case AppStatus.pending:
        return (fg: palette.warning, bg: palette.warning.withValues(alpha: 0.14), icon: Icons.schedule_rounded, text: 'Pending');
      case AppStatus.actionRequired:
        return (fg: palette.warning, bg: palette.warning.withValues(alpha: 0.14), icon: Icons.warning_amber_rounded, text: 'Action Required');
      case AppStatus.rejected:
        return (fg: palette.error, bg: palette.error.withValues(alpha: 0.12), icon: Icons.cancel_rounded, text: 'Rejected');
      case AppStatus.inactive:
        return (fg: palette.textMuted, bg: palette.border.withValues(alpha: 0.4), icon: Icons.remove_circle_outline_rounded, text: 'Inactive');
    }
  }

  @override
  Widget build(BuildContext context) {
    final spec = _spec(context.palette);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(color: spec.bg, borderRadius: BorderRadius.circular(AppRadius.pill)),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(spec.icon, size: 13, color: spec.fg),
          const SizedBox(width: 5),
          Text(
            label ?? spec.text,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(color: spec.fg, fontWeight: FontWeight.w800),
          ),
        ],
      ),
    );
  }
}

