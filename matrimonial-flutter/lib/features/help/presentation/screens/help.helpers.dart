import '../../../../l10n/generated/app_localizations.dart';

/// One question and its answer on the Help screen.
typedef FaqItem = ({String question, String answer});

/// The common questions, in the order shown (same set and order as the customer web app).
List<FaqItem> faqItems(AppLocalizations l10n) => [
  (question: l10n.helpFaqInterestQuestion, answer: l10n.helpFaqInterestAnswer),
  (question: l10n.helpFaqReviewQuestion, answer: l10n.helpFaqReviewAnswer),
  (question: l10n.helpFaqMessageQuestion, answer: l10n.helpFaqMessageAnswer),
  (question: l10n.helpFaqPrivacyQuestion, answer: l10n.helpFaqPrivacyAnswer),
  (question: l10n.helpFaqVerifyQuestion, answer: l10n.helpFaqVerifyAnswer),
  (question: l10n.helpFaqPlanQuestion, answer: l10n.helpFaqPlanAnswer),
  (question: l10n.helpFaqDeleteQuestion, answer: l10n.helpFaqDeleteAnswer),
];

/// Where the Terms of Use / Privacy Policy are published, or null when the build does not know the web app's address.
Uri? legalUri(String webBaseUrl, {required bool privacy}) {
  if (webBaseUrl.isEmpty) return null;
  return Uri.tryParse('$webBaseUrl/legal/${privacy ? 'privacy' : 'terms'}');
}
