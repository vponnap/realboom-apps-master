import 'package:flutter/widgets.dart';

/// One selectable UI display language, with both its native-script name
/// (shown first, so a Telugu speaker recognizes "తెలుగు" without reading
/// English) and its English name (shown as a subtitle, for a customer who
/// picked the wrong language by accident and needs to find their way back).
///
/// This is the single source of truth for "which languages does this app's
/// UI support" — adding a language is: add an [AppLocaleOption] to [all],
/// drop a matching `lib/l10n/app_<code>.arb` next to app_en.arb, and run
/// `flutter gen-l10n`. Nothing else in the app needs to change.
class AppLocaleOption {
  const AppLocaleOption(this.locale, this.englishName, this.nativeName);

  final Locale locale;
  final String englishName;
  final String nativeName;

  static const english = AppLocaleOption(Locale('en'), 'English', 'English');
  static const hindi = AppLocaleOption(Locale('hi'), 'Hindi', 'हिन्दी');
  static const telugu = AppLocaleOption(Locale('te'), 'Telugu', 'తెలుగు');
  static const tamil = AppLocaleOption(Locale('ta'), 'Tamil', 'தமிழ்');
  static const kannada = AppLocaleOption(Locale('kn'), 'Kannada', 'ಕನ್ನಡ');
  static const malayalam = AppLocaleOption(
    Locale('ml'),
    'Malayalam',
    'മലയാളം',
  );
  static const odia = AppLocaleOption(Locale('or'), 'Odia', 'ଓଡ଼ିଆ');

  /// Order here is the order shown in the language picker.
  static const List<AppLocaleOption> all = [
    english,
    hindi,
    telugu,
    tamil,
    kannada,
    malayalam,
    odia,
  ];

  static List<Locale> get supportedLocales =>
      all.map((option) => option.locale).toList(growable: false);

  static AppLocaleOption? forLocale(Locale? locale) {
    if (locale == null) return null;
    for (final option in all) {
      if (option.locale.languageCode == locale.languageCode) return option;
    }
    return null;
  }
}
