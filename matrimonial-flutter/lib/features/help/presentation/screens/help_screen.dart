import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../l10n/generated/app_localizations.dart';
import 'help.helpers.dart';

/// Answers to common questions, plus links to the published Terms of Use and Privacy Policy.
class HelpScreen extends StatelessWidget {
  const HelpScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final terms = legalUri(AppConfig.webBaseUrl, privacy: false);
    final privacy = legalUri(AppConfig.webBaseUrl, privacy: true);

    Widget heading(String text) => Padding(
      padding: const EdgeInsets.only(top: 8, bottom: 10),
      child: Text(
        text,
        style: TextStyle(
          fontSize: 16,
          fontWeight: FontWeight.w700,
          color: palette.textPrimary,
        ),
      ),
    );

    Widget link(IconData icon, String label, Uri uri) => ListTile(
      leading: Icon(icon, color: palette.kumkum),
      title: Text(label),
      trailing: const Icon(PhosphorIconsBold.arrowSquareOut, size: 18),
      onTap: () => launchUrl(uri, mode: LaunchMode.externalApplication),
    );

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(title: l10n.helpTitle, showBackButton: true),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Text(l10n.helpSubtitle, style: TextStyle(color: palette.textMuted)),
          const SizedBox(height: 16),
          heading(l10n.helpFaqTitle),
          for (final item in faqItems(l10n))
            Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: Material(
                color: palette.card,
                clipBehavior: Clip.antiAlias,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(16),
                  side: BorderSide(color: palette.border),
                ),
                child: Theme(
                  data: Theme.of(context)
                      .copyWith(dividerColor: Colors.transparent),
                  child: ExpansionTile(
                    title: Text(
                      item.question,
                      style: const TextStyle(fontWeight: FontWeight.w600),
                    ),
                    childrenPadding: const EdgeInsets.fromLTRB(16, 0, 16, 14),
                    expandedCrossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        item.answer,
                        style: TextStyle(color: palette.textMuted),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          heading(l10n.helpPoliciesTitle),
          if (terms == null || privacy == null)
            Text(
              l10n.helpPoliciesUnavailable,
              style: TextStyle(color: palette.textMuted),
            )
          else ...[
            link(PhosphorIconsBold.fileText, l10n.helpTermsLink, terms),
            link(PhosphorIconsBold.shieldCheck, l10n.helpPrivacyLink, privacy),
          ],
        ],
      ),
    );
  }
}
