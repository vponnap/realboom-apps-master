import '../../../l10n/generated/app_localizations.dart';

enum ReportReason { inappropriatePhotos, fakeProfile, harassment, spam, other }

extension ReportReasonX on ReportReason {
  String get apiValue => switch (this) {
    ReportReason.inappropriatePhotos => 'INAPPROPRIATE_PHOTOS',
    ReportReason.fakeProfile => 'FAKE_PROFILE',
    ReportReason.harassment => 'HARASSMENT',
    ReportReason.spam => 'SPAM',
    ReportReason.other => 'OTHER',
  };

  String label(AppLocalizations l10n) => switch (this) {
    ReportReason.inappropriatePhotos => l10n.reportReasonInappropriatePhotos,
    ReportReason.fakeProfile => l10n.reportReasonFakeProfile,
    ReportReason.harassment => l10n.reportReasonHarassment,
    ReportReason.spam => l10n.reportReasonSpam,
    ReportReason.other => l10n.reportReasonOther,
  };
}
