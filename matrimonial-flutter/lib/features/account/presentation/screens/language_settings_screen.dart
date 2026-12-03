import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/locale/app_locale_option.dart';
import '../../../../core/locale/app_locale_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';

/// The UI display-language picker. Picking a language here re-renders the
/// whole app tree immediately (see [appLocaleProvider]), no restart
/// required, and also best-effort syncs the choice to the account's backend
/// notification language so the two stay in sync — see
/// [AppLocaleNotifier.setLocale].
class LanguageSettingsScreen extends ConsumerWidget {
  const LanguageSettingsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final currentLocale = ref.watch(appLocaleProvider);

    Widget optionTile({
      required String nativeName,
      required String englishName,
      required bool selected,
      required VoidCallback onTap,
    }) {
      return Padding(
        padding: const EdgeInsets.only(bottom: 10),
        child: Material(
          color: palette.card,
          borderRadius: BorderRadius.circular(18),
          child: InkWell(
            borderRadius: BorderRadius.circular(18),
            onTap: onTap,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(18),
                border: Border.all(
                  color: selected ? palette.kumkum : palette.border,
                  width: selected ? 1.5 : 1,
                ),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          nativeName,
                          style: TextStyle(
                            fontWeight: FontWeight.w600,
                            fontSize: 16,
                            color: palette.textPrimary,
                          ),
                        ),
                        if (englishName != nativeName) ...[
                          const SizedBox(height: 2),
                          Text(
                            englishName,
                            style: TextStyle(
                              fontSize: 12,
                              color: palette.textMuted,
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                  Icon(
                    selected
                        ? PhosphorIconsFill.checkCircle
                        : PhosphorIconsRegular.circle,
                    color: selected ? palette.kumkum : palette.textMuted,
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
        title: l10n.appLanguageScreenTitle,
        showBackButton: true,
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 32),
        children: [
          optionTile(
            nativeName: l10n.appLanguageSystemDefault,
            englishName: l10n.appLanguageSystemDefaultSubtitle,
            selected: currentLocale == null,
            onTap: () => ref.read(appLocaleProvider.notifier).setLocale(null),
          ),
          for (final option in AppLocaleOption.all)
            optionTile(
              nativeName: option.nativeName,
              englishName: option.englishName,
              selected: currentLocale?.languageCode == option.locale.languageCode,
              onTap: () =>
                  ref.read(appLocaleProvider.notifier).setLocale(option.locale),
            ),
          const SizedBox(height: 8),
          Text(
            l10n.appLanguageAppliedImmediately,
            textAlign: TextAlign.center,
            style: TextStyle(fontSize: 12, color: palette.textMuted),
          ),
        ],
      ),
    );
  }
}
