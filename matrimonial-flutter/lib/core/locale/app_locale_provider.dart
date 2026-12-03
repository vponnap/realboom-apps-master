import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../features/account/providers/account_controller.dart';
import '../storage/secure_storage.dart';

const _prefsKey = 'app_locale_code';

/// The UI display language: `null` means "follow the device's system
/// locale" (Flutter's own [WidgetsApp.localeResolutionCallback] then falls
/// back to English if the device locale isn't one of
/// [AppLocaleOption.supportedLocales]). Non-null means the customer
/// explicitly overrode it from Settings > App Language.
///
/// Also best-effort mirrors the choice to the account's backend *notification*
/// language (see `AccountController.updateLanguage`) so the two stay in sync
/// rather than drifting apart — matrimonial-api's `DomainEnums.Language`
/// supports the same set of codes as [AppLocaleOption]. Only attempted while
/// signed in; always persisted locally regardless, since the UI language is a
/// device preference that must survive being signed out.
class AppLocaleNotifier extends Notifier<Locale?> {
  AppLocaleNotifier([this._initial]);

  final Locale? _initial;

  @override
  Locale? build() => _initial;

  Future<void> setLocale(Locale? locale) async {
    state = locale;
    final preferences = await SharedPreferences.getInstance();
    if (locale == null) {
      await preferences.remove(_prefsKey);
      return;
    }
    await preferences.setString(_prefsKey, locale.languageCode);

    if (await ref.read(secureStorageProvider).hasToken()) {
      unawaited(
        ref
            .read(accountControllerProvider.notifier)
            .updateLanguage(locale.languageCode.toUpperCase()),
      );
    }
  }

  /// Read synchronously-ish before `runApp` so the very first frame already
  /// renders in the customer's chosen language instead of flashing English
  /// (or the device locale) for a frame and then switching.
  static Future<Locale?> loadPersisted() async {
    final preferences = await SharedPreferences.getInstance();
    final code = preferences.getString(_prefsKey);
    return code == null ? null : Locale(code);
  }
}

final appLocaleProvider = NotifierProvider<AppLocaleNotifier, Locale?>(
  AppLocaleNotifier.new,
);
