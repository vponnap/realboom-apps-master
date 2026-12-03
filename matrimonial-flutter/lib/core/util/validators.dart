import '../../l10n/generated/app_localizations.dart';

/// Shared client-side form validators. Where matrimonial-api enforces a
/// constraint server-side (see `CreateProfileRequest`/`UpdateProfileRequest`),
/// the check here mirrors it exactly so the user sees the same rule before
/// ever hitting the network; where the backend has no constraint, the doc
/// comment says so explicitly — those are UX-only, not a backend contract.
abstract final class Validators {
  // Letters, spaces, apostrophes, hyphens and periods (for initials) —
  // rejects digits/symbols but allows names like "Mary-Jane" or "K. Reddy".
  static final _namePattern = RegExp(r"^[a-zA-Z][a-zA-Z .'-]{1,99}$");

  // Rider_UAM's phone rule: a 10-digit Indian mobile number.
  static final _mobilePattern = RegExp(r'^[6-9]\d{9}$');

  // The onboarding service's EMAIL rule (OnboardingSubmissionService).
  static final _emailPattern = RegExp(r'^[\w.+-]+@[\w-]+\.[a-zA-Z]{2,}$');

  // The MATRIMONY_MEMBER form's optional referralCode pattern.
  static final _referralPattern = RegExp(r'^[A-Z0-9]{6,10}$');

  /// Mirrors UAM's `^[6-9]\d{9}$` — what sign-in and registration both need.
  static String? mobile(String? value, AppLocalizations l10n) {
    final v = value?.trim() ?? '';
    if (v.isEmpty) return l10n.loginEnterMobileError;
    if (!_mobilePattern.hasMatch(v)) return l10n.loginInvalidMobileError;
    return null;
  }

  /// Mirrors the onboarding form's required email rule.
  static String? email(String? value, AppLocalizations l10n) {
    final v = value?.trim() ?? '';
    if (v.isEmpty) return l10n.loginEnterEmailError;
    if (!_emailPattern.hasMatch(v)) return l10n.loginInvalidEmailError;
    return null;
  }

  /// Optional; when given it must be 6-10 uppercase letters/digits (the
  /// field upper-cases what is typed before this runs on submit).
  static String? referralCode(String? value, AppLocalizations l10n) {
    final v = value?.trim().toUpperCase() ?? '';
    if (v.isEmpty) return null;
    if (!_referralPattern.hasMatch(v)) return l10n.registerInvalidReferralError;
    return null;
  }

  /// matrimonial-api only enforces `@NotBlank` on fullName (no format check)
  /// — the character-set restriction here is UX-only.
  static String? fullName(String? value, AppLocalizations l10n) {
    final v = value?.trim() ?? '';
    if (v.isEmpty) return l10n.validatorEnterFullName;
    if (!_namePattern.hasMatch(v)) {
      return l10n.validatorNameFormat;
    }
    return null;
  }

  /// Optional place field (country/state/city). matrimonial-api has no
  /// constraint on these at all — UX-only format check.
  static String? placeName(
    String? value, {
    required String label,
    required AppLocalizations l10n,
  }) {
    final v = value?.trim() ?? '';
    if (v.isEmpty) return null;
    if (!_namePattern.hasMatch(v)) {
      return l10n.validatorPlaceFormat(label);
    }
    return null;
  }

  /// Mirrors `CreateProfileRequest`/`UpdateProfileRequest`'s
  /// `@Min(50)`/`@Max(272)` on heightCm exactly.
  static String? heightCm(String? value, AppLocalizations l10n) {
    final v = value?.trim() ?? '';
    if (v.isEmpty) return null;
    final n = int.tryParse(v);
    if (n == null) return l10n.validatorHeightWholeNumber;
    if (n < 50 || n > 272) return l10n.validatorHeightRange;
    return null;
  }

  /// No backend constraint exists for annualIncome — this is a sane
  /// UX-only floor (no negative income).
  static String? annualIncome(String? value, AppLocalizations l10n) {
    final v = value?.trim() ?? '';
    if (v.isEmpty) return null;
    final n = int.tryParse(v);
    if (n == null) return l10n.validatorIncomeWholeNumber;
    if (n < 0) return l10n.validatorIncomeNegative;
    return null;
  }

  /// matrimonial-api has no `@Size` cap on aboutMe — this is a UX-only
  /// limit, enforced as a backstop alongside the field's own `maxLength`.
  static String? aboutMe(
    String? value,
    AppLocalizations l10n, {
    int maxLength = 500,
  }) {
    final v = value?.trim() ?? '';
    if (v.length > maxLength) {
      return l10n.validatorAboutMeTooLong(maxLength, v.length);
    }
    return null;
  }
}
