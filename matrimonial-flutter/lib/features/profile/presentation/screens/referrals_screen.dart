import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../../core/timezone/app_date_time.dart';
import 'package:share_plus/share_plus.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../providers/blocked_profiles_provider.dart';
import '../../providers/my_profile_provider.dart';

class ReferralsScreen extends ConsumerWidget {
  const ReferralsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final code = ref.watch(myProfileControllerProvider).value?.referralCode;
    final referralsAsync = ref.watch(myReferralsProvider);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.referralsTitle, showBackButton: true),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Container(
            padding: const EdgeInsets.all(20),
            decoration: BoxDecoration(
              gradient: const LinearGradient(
                colors: [
                  AppColors.kumkumDark,
                  AppColors.kumkum,
                  AppColors.pasupuDark,
                ],
                stops: [0, 0.6, 1],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
              borderRadius: BorderRadius.circular(24),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  l10n.referralsInviteTitle,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 16,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  l10n.referralsInviteSubtitle,
                  style: TextStyle(color: Colors.white.withValues(alpha: 0.85)),
                ),
                const SizedBox(height: 18),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 18,
                    vertical: 14,
                  ),
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.16),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Row(
                    children: [
                      Expanded(
                        child: Text(
                          code ?? '—',
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 20,
                            fontWeight: FontWeight.w700,
                            letterSpacing: 2,
                          ),
                        ),
                      ),
                      IconButton(
                        icon: const Icon(
                          PhosphorIconsBold.copy,
                          color: Colors.white,
                        ),
                        onPressed: code == null
                            ? null
                            : () {
                                Clipboard.setData(ClipboardData(text: code));
                                ScaffoldMessenger.of(context).showSnackBar(
                                  SnackBar(
                                    content: Text(l10n.referralsCodeCopied),
                                  ),
                                );
                              },
                      ),
                      IconButton(
                        icon: const Icon(
                          PhosphorIconsBold.shareNetwork,
                          color: Colors.white,
                        ),
                        onPressed: code == null
                            ? null
                            : () => SharePlus.instance.share(
                                ShareParams(
                                  text: l10n.referralsShareMessage(code),
                                ),
                              ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 28),
          Text(l10n.referralsYourReferrals, style: Theme.of(context).textTheme.titleSmall),
          const SizedBox(height: 14),
          referralsAsync.when(
            loading: () => const Padding(
              padding: EdgeInsets.symmetric(vertical: 24),
              child: Center(child: CircularProgressIndicator()),
            ),
            error: (e, _) => AppErrorState(
              message: friendlyErrorMessage(e),
              onRetry: () => ref.invalidate(myReferralsProvider),
            ),
            data: (referrals) {
              if (referrals.isEmpty) {
                return AppEmptyState(
                  icon: PhosphorIconsBold.gift,
                  title: l10n.referralsEmptyTitle,
                  subtitle: l10n.referralsEmptySubtitle,
                );
              }
              return Column(
                children: [
                  for (final referral in referrals)
                    Container(
                      margin: const EdgeInsets.only(bottom: 10),
                      padding: const EdgeInsets.all(14),
                      decoration: BoxDecoration(
                        color: palette.card,
                        borderRadius: BorderRadius.circular(16),
                        border: Border.all(color: palette.border),
                        boxShadow: [
                          BoxShadow(
                            color: Colors.black.withValues(alpha: 0.03),
                            blurRadius: 10,
                            offset: const Offset(0, 4),
                          ),
                        ],
                      ),
                      child: Row(
                        children: [
                          Container(
                            width: 40,
                            height: 40,
                            decoration: BoxDecoration(
                              gradient: referral.referredProfileFullName == null
                                  ? null
                                  : LinearGradient(
                                      colors: [palette.kumkum, palette.pasupu],
                                    ),
                              color: referral.referredProfileFullName == null
                                  ? palette.pasupuSoft
                                  : null,
                              shape: BoxShape.circle,
                            ),
                            alignment: Alignment.center,
                            child: Icon(
                              referral.referredProfileFullName == null
                                  ? PhosphorIconsBold.hourglassHigh
                                  : PhosphorIconsBold.user,
                              color: referral.referredProfileFullName == null
                                  ? palette.kumkum
                                  : Colors.white,
                              size: 20,
                            ),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  referral.referredProfileFullName ??
                                      l10n.referralsRegisteredNoProfile,
                                  style: TextStyle(fontWeight: FontWeight.w600),
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  l10n.referralsJoinedOn(
                                    formatInZone(referral.createdAt, 'yMMMd'),
                                  ),
                                  style: TextStyle(
                                    fontSize: 12,
                                    color: palette.textMuted,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}
