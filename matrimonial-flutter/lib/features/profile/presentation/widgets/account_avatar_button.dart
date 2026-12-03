import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_tap_scale.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../providers/my_profile_provider.dart';
import 'profile_photo.dart';

/// The account entry point in a header — the customer's own photo, top-left,
/// opening Settings. Same affordance PhonePe and GPay use, and the reason it
/// works is that it's the one control whose meaning is obvious without a label.
///
/// Shared by Home and My Profile deliberately: two headers that both show
/// "you" should not show it two different ways.
class AccountAvatarButton extends ConsumerWidget {
  const AccountAvatarButton({super.key, this.size = 42, this.onDark = true});

  final double size;

  /// Header avatars sit on the brand gradient or over a photo, where a light
  /// ring reads correctly. Set false on a light surface.
  final bool onDark;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final profile = ref.watch(myProfileControllerProvider).value;
    final ringColor = onDark
        ? Colors.white.withValues(alpha: 0.55)
        : palette.border;

    return AppTapScale(
      onTap: () => context.push('/settings'),
      child: Semantics(
        button: true,
        label: AppLocalizations.of(context).accountAvatarSemanticLabel,
        child: Container(
          width: size,
          height: size,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            border: Border.all(color: ringColor, width: 1.5),
            color: onDark
                ? Colors.white.withValues(alpha: 0.16)
                : palette.pasupuSoft,
          ),
          padding: const EdgeInsets.all(2),
          child: profile == null
              // Before the profile loads — or when there's no profile yet —
              // this stays a working way into Settings rather than a gap.
              ? Icon(
                  PhosphorIconsBold.user,
                  size: size * 0.45,
                  color: onDark ? Colors.white : palette.kumkum,
                )
              : ProfilePhoto(
                  profileId: profile.id,
                  photoId: profile.photoIds.isNotEmpty
                      ? profile.photoIds.first
                      : null,
                  size: size - 7,
                  borderRadius: BorderRadius.circular(size),
                ),
        ),
      ),
    );
  }
}
