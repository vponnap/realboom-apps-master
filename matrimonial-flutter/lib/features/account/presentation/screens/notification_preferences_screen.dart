import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/notification_preference.dart';
import '../../providers/account_controller.dart';

class NotificationPreferencesScreen extends ConsumerWidget {
  const NotificationPreferencesScreen({super.key});

  Future<void> _pickChannel(
    BuildContext context,
    WidgetRef ref,
    NotificationPreference current,
    NotificationChannel currentValue,
    NotificationPreference Function(NotificationChannel) apply,
  ) async {
    final l10n = AppLocalizations.of(context);
    final selected = await showModalBottomSheet<NotificationChannel>(
      context: context,
      builder: (context) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (final channel in NotificationChannel.values)
              ListTile(
                title: Text(channel.label(l10n)),
                trailing: channel == currentValue
                    ? const Icon(PhosphorIconsBold.check)
                    : null,
                onTap: () => Navigator.pop(context, channel),
              ),
          ],
        ),
      ),
    );
    if (selected == null) return;
    await ref
        .read(notificationPreferenceControllerProvider.notifier)
        .updatePreference(apply(selected));
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final asyncPref = ref.watch(notificationPreferenceControllerProvider);

    Widget row({
      required String title,
      required NotificationPreference preference,
      required NotificationChannel value,
      required NotificationPreference Function(NotificationChannel) apply,
    }) {
      return Padding(
        padding: const EdgeInsets.only(bottom: 10),
        child: Material(
          color: palette.card,
          borderRadius: BorderRadius.circular(16),
          child: InkWell(
            borderRadius: BorderRadius.circular(16),
            onTap: () => _pickChannel(context, ref, preference, value, apply),
            child: Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: palette.border),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      title,
                      style: const TextStyle(fontWeight: FontWeight.w600),
                    ),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: palette.pasupuSoft,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      value.label(l10n),
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: palette.kumkum,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    }

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.settingsNotificationPreferences,
        showBackButton: true,
      ),
      body: asyncPref.when(
        loading: () => const AppLoading(),
        error: (e, _) => AppErrorState(
          message: friendlyErrorMessage(e),
          onRetry: () =>
              ref.invalidate(notificationPreferenceControllerProvider),
        ),
        data: (preference) => ListView(
          padding: const EdgeInsets.all(20),
          children: [
            row(
              title: l10n.notificationPrefsNewInterest,
              preference: preference,
              value: preference.newInterestChannel,
              apply: (c) => preference.copyWith(newInterestChannel: c),
            ),
            row(
              title: l10n.notificationPrefsInterestAccepted,
              preference: preference,
              value: preference.interestAcceptedChannel,
              apply: (c) => preference.copyWith(interestAcceptedChannel: c),
            ),
            row(
              title: l10n.notificationPrefsNewMatch,
              preference: preference,
              value: preference.newMatchChannel,
              apply: (c) => preference.copyWith(newMatchChannel: c),
            ),
            row(
              title: l10n.notificationPrefsNewMessage,
              preference: preference,
              value: preference.newMessageChannel,
              apply: (c) => preference.copyWith(newMessageChannel: c),
            ),
          ],
        ),
      ),
    );
  }
}
