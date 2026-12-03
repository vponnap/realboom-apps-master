import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/locale/app_locale_option.dart';
import '../../../../core/router/route_names.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/premium_dialog.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../auth/providers/auth_session_provider.dart';
import '../../../monetization/providers/feature_flags_provider.dart';
import '../../providers/account_controller.dart';
import '../../services/data_export_pdf_service.dart';

class SettingsScreen extends ConsumerWidget {
  const SettingsScreen({super.key});

  Future<void> _pickLanguage(BuildContext context, WidgetRef ref) async {
    final palette = context.palette;
    // Reuses AppLocaleOption (the UI-language list) rather than a second
    // hardcoded list, so this picker never drifts out of sync with which
    // languages matrimonial-api's DomainEnums.Language actually supports.
    final current = await ref.read(secureStorageProvider).getLocale() ?? 'EN';
    if (!context.mounted) return;
    Widget languageTile(BuildContext sheetContext, AppLocaleOption option) {
      final code = option.locale.languageCode.toUpperCase();
      final isSelected = code == current;
      return ListTile(
        title: Text(
          option.englishName == option.nativeName
              ? option.englishName
              : '${option.nativeName} (${option.englishName})',
          style: isSelected
              ? TextStyle(fontWeight: FontWeight.w700, color: palette.kumkum)
              : null,
        ),
        trailing: isSelected ? Icon(Icons.check, color: palette.kumkum) : null,
        onTap: () => Navigator.pop(sheetContext, code),
      );
    }

    final selected = await showModalBottomSheet<String>(
      context: context,
      builder: (sheetContext) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (final option in AppLocaleOption.all)
              languageTile(sheetContext, option),
          ],
        ),
      ),
    );
    if (selected == null) return;
    await ref.read(accountControllerProvider.notifier).updateLanguage(selected);
  }

  Future<void> _confirmAndRun(
    BuildContext context,
    WidgetRef ref, {
    required IconData icon,
    required String title,
    required String message,
    required String confirmLabel,
    required Future<bool> Function() action,
    bool destructive = false,
  }) async {
    final confirmed = await showPremiumConfirmDialog(
      context,
      icon: icon,
      title: title,
      message: message,
      confirmLabel: confirmLabel,
      destructive: destructive,
    );
    if (confirmed != true) return;
    final ok = await action();
    if (context.mounted && !ok) {
      final error = ref.read(accountControllerProvider).error;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error?.toString() ??
                AppLocalizations.of(context).commonSomethingWentWrong,
          ),
        ),
      );
    }
  }

  Future<void> _downloadData(BuildContext context, WidgetRef ref) async {
    final data = await ref.read(dataExportControllerProvider.notifier).export();
    if (!context.mounted) return;
    if (data == null) {
      final error = ref.read(dataExportControllerProvider).error;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error != null
                ? friendlyErrorMessage(error)
                : AppLocalizations.of(context).settingsDownloadMyDataError,
          ),
        ),
      );
      return;
    }
    // Rendered as a document rather than shared as a JSON blob — an export a
    // customer can actually read is the point of the feature.
    await const DataExportPdfService().shareExport(data);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final busy = ref.watch(accountControllerProvider).isLoading;

    /// [danger] tints the heading and rules a line above it, so the
    /// irreversible actions are visibly fenced off rather than merely labelled.
    Widget sectionLabel(String text, {bool danger = false}) => Padding(
      padding: EdgeInsets.fromLTRB(4, danger ? 28 : 20, 4, 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (danger) ...[
            Divider(color: palette.error.withValues(alpha: 0.3), height: 1),
            const SizedBox(height: 18),
          ],
          Text(
            text.toUpperCase(),
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w700,
              letterSpacing: AppTypography.eyebrowLetterSpacing,
              color: danger ? palette.error : palette.textMuted,
            ),
          ),
        ],
      ),
    );

    Widget tile({
      required IconData icon,
      required String title,
      String? subtitle,
      required VoidCallback? onTap,
      bool destructive = false,
      Color? accentColor,
    }) {
      final color = destructive ? palette.error : palette.textPrimary;
      final badgeColor = destructive
          ? palette.error
          : accentColor ?? palette.kumkum;
      final badgeBg = badgeColor.withValues(alpha: 0.12);
      return Padding(
        padding: const EdgeInsets.only(bottom: 10),
        child: Material(
          color: palette.card,
          borderRadius: BorderRadius.circular(18),
          child: InkWell(
            borderRadius: BorderRadius.circular(18),
            onTap: busy ? null : onTap,
            child: Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(18),
                border: Border.all(color: palette.border),
              ),
              child: Row(
                children: [
                  Container(
                    width: 42,
                    height: 42,
                    decoration: BoxDecoration(
                      color: badgeBg,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    alignment: Alignment.center,
                    child: Icon(icon, color: badgeColor, size: 22),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          title,
                          style: TextStyle(
                            fontWeight: FontWeight.w600,
                            color: color,
                          ),
                        ),
                        if (subtitle != null) ...[
                          const SizedBox(height: 2),
                          Text(
                            subtitle,
                            style: TextStyle(
                              fontSize: 12,
                              color: palette.textMuted,
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                  Icon(PhosphorIconsBold.caretRight, color: palette.textMuted),
                ],
              ),
            ),
          ),
        ),
      );
    }

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.settingsTitle, showBackButton: true),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 32),
        children: [
          // Grouped by what each setting affects, so a customer can predict
          // where something lives without reading every row. Two rules drive
          // the shape: an action goes with the thing it changes (logging out
          // everywhere is account *security*, not account admin), and anything
          // irreversible is quarantined at the bottom rather than sitting a
          // thumb-width from Log Out.
          sectionLabel(l10n.settingsSectionMatching),
          tile(
            icon: PhosphorIconsBold.slidersHorizontal,
            title: l10n.settingsPartnerPreferences,
            subtitle: l10n.settingsPartnerPreferencesSubtitle,
            onTap: () => context.push('/preferences'),
            accentColor: const Color(0xFF3F6FA8),
          ),
          tile(
            icon: PhosphorIconsBold.prohibit,
            title: l10n.settingsBlockedProfiles,
            onTap: () => context.push('/settings/blocked'),
            accentColor: palette.success,
          ),
          sectionLabel(l10n.settingsSectionSecurity),
          tile(
            icon: PhosphorIconsBold.shieldCheck,
            title: l10n.settingsVerifyPhone,
            subtitle: l10n.settingsVerifyPhoneSubtitle,
            onTap: () => context.push('/settings/verify-phone'),
            accentColor: palette.success,
          ),
          tile(
            icon: PhosphorIconsBold.devices,
            title: l10n.settingsLogOutAllDevices,
            onTap: () => _confirmAndRun(
              context,
              ref,
              icon: PhosphorIconsBold.devices,
              title: l10n.settingsLogOutAllDevicesConfirmTitle,
              message: l10n.settingsLogOutAllDevicesConfirmMessage,
              confirmLabel: l10n.settingsLogOutAllConfirmLabel,
              action: () => ref
                  .read(accountControllerProvider.notifier)
                  .logoutAllDevices(),
            ),
          ),
          sectionLabel(l10n.settingsSectionNotificationsLanguage),
          tile(
            icon: PhosphorIconsBold.bell,
            title: l10n.settingsNotificationPreferences,
            subtitle: l10n.settingsNotificationPreferencesSubtitle,
            onTap: () => context.push('/settings/notification-preferences'),
            accentColor: const Color(0xFF3F6FA8),
          ),
          tile(
            icon: PhosphorIconsBold.translate,
            title: l10n.appLanguageTitle,
            subtitle: l10n.appLanguageSubtitle,
            onTap: () => context.push('/settings/language'),
            accentColor: const Color(0xFF3F6FA8),
          ),
          tile(
            icon: PhosphorIconsBold.globe,
            title: l10n.settingsNotificationLanguage,
            subtitle: l10n.settingsNotificationLanguageSubtitle,
            onTap: () => _pickLanguage(context, ref),
            accentColor: const Color(0xFF3F6FA8),
          ),
          sectionLabel(l10n.settingsSectionMembership),
          // Credits always come from the shared RealBoom wallet (loaded by an
          // agent), so this is shown whether or not the online store is on.
          tile(
            icon: PhosphorIconsBold.coins,
            title: l10n.walletCreditsScreenTitle,
            subtitle: l10n.settingsWalletCreditsSubtitle,
            onTap: () => context.push(RouteNames.walletCredits),
            accentColor: palette.haldi,
          ),
          // Plans are always listed (view-only while online payments are off); invoices belong to the online store.
          tile(
            icon: PhosphorIconsBold.crown,
            title: l10n.settingsSubscriptionPlans,
            onTap: () => context.push('/subscription'),
            accentColor: palette.haldi,
          ),
          if (ref.watch(onlinePaymentsEnabledProvider).value ?? false) ...[
            tile(
              icon: PhosphorIconsBold.receipt,
              title: l10n.settingsPaymentsInvoices,
              subtitle: l10n.settingsPaymentsInvoicesSubtitle,
              onTap: () => context.push('/payments'),
              accentColor: palette.haldi,
            ),
          ],
          sectionLabel(l10n.settingsSectionAccount),
          tile(
            icon: PhosphorIconsBold.lifebuoy,
            title: l10n.helpTitle,
            subtitle: l10n.helpSubtitle,
            onTap: () => context.push(RouteNames.help),
          ),
          tile(
            icon: PhosphorIconsBold.userCircleCheck,
            title: l10n.myAgentTitle,
            subtitle: l10n.myAgentSubtitle,
            onTap: () => context.push(RouteNames.myAgent),
          ),
          tile(
            icon: PhosphorIconsBold.downloadSimple,
            title: l10n.settingsDownloadMyData,
            subtitle: l10n.settingsDownloadMyDataSubtitle,
            onTap: () => _downloadData(context, ref),
          ),
          tile(
            icon: PhosphorIconsBold.signOut,
            title: l10n.settingsLogOut,
            onTap: () => ref.read(authSessionProvider.notifier).logoutLocally(),
          ),
          sectionLabel(l10n.settingsSectionDangerZone, danger: true),
          tile(
            icon: PhosphorIconsBold.pauseCircle,
            destructive: true,
            title: l10n.settingsDeactivateAccount,
            subtitle: l10n.settingsDeactivateAccountSubtitle,
            onTap: () => _confirmAndRun(
              context,
              ref,
              icon: PhosphorIconsBold.pauseCircle,
              title: l10n.settingsDeactivateAccountConfirmTitle,
              message: l10n.settingsDeactivateAccountConfirmMessage,
              confirmLabel: l10n.settingsDeactivateConfirmLabel,
              action: () =>
                  ref.read(accountControllerProvider.notifier).deactivate(),
            ),
          ),
          tile(
            icon: PhosphorIconsBold.trash,
            destructive: true,
            title: l10n.settingsDeleteAccount,
            subtitle: l10n.settingsDeleteAccountSubtitle,
            onTap: () => _confirmAndRun(
              context,
              ref,
              icon: PhosphorIconsBold.trash,
              title: l10n.settingsDeleteAccountConfirmTitle,
              message: l10n.settingsDeleteAccountConfirmMessage,
              confirmLabel: l10n.settingsDeleteForeverConfirmLabel,
              destructive: true,
              action: () =>
                  ref.read(accountControllerProvider.notifier).deleteAccount(),
            ),
          ),
        ],
      ),
    );
  }
}
