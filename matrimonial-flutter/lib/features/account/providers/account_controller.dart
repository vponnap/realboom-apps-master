import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../core/storage/secure_storage.dart';
import '../../auth/providers/auth_session_provider.dart';
import '../data/account_repository.dart';
import '../domain/account_self.dart';
import '../domain/notification_preference.dart';

part 'account_controller.g.dart';

@riverpod
Future<AccountSelf> accountSelf(Ref ref) {
  return ref.watch(accountRepositoryProvider).getSelf();
}

/// Every controller in this file guards its post-`await` `state` writes with
/// `ref.mounted`. These are autoDispose providers driving screens the customer
/// can leave mid-request, and writing `state` to a disposed Ref throws - which
/// is exactly what "Cannot use the Ref of dataExportControllerProvider after it
/// has been disposed" was. The return value still reaches the caller, so the
/// action itself completes whether or not anything is left listening.
@riverpod
class PhoneVerificationController extends _$PhoneVerificationController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> sendOtp(String phoneNumber) async {
    state = const AsyncLoading();
    try {
      await ref.read(accountRepositoryProvider).sendPhoneOtp(phoneNumber);
      if (ref.mounted) state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> verifyOtp(String code) async {
    state = const AsyncLoading();
    try {
      await ref.read(accountRepositoryProvider).verifyPhoneOtp(code);
      if (ref.mounted) {
        state = const AsyncData(null);
        ref.invalidate(accountSelfProvider);
      }
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }
}

@riverpod
class NotificationPreferenceController
    extends _$NotificationPreferenceController {
  @override
  Future<NotificationPreference> build() {
    return ref.watch(accountRepositoryProvider).getNotificationPreferences();
  }

  Future<bool> updatePreference(NotificationPreference preference) async {
    state = const AsyncLoading();
    try {
      final updated = await ref
          .read(accountRepositoryProvider)
          .updateNotificationPreferences(preference);
      if (ref.mounted) state = AsyncData(updated);
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }
}

@riverpod
class DataExportController extends _$DataExportController {
  @override
  AsyncValue<Map<String, dynamic>?> build() => const AsyncData(null);

  /// The export is a slow call (it assembles every feature's data server-side),
  /// so this provider is routinely disposed mid-flight - the customer closes the
  /// sheet, or the Settings screen rebuilds - and writing `state` afterwards
  /// throws. The data is still returned to the caller either way, so the share
  /// sheet works even when nothing is left listening.
  Future<Map<String, dynamic>?> export() async {
    state = const AsyncLoading();
    try {
      final data = await ref.read(accountRepositoryProvider).exportData();
      if (ref.mounted) state = AsyncData(data);
      return data;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return null;
    }
  }
}

@riverpod
class AccountController extends _$AccountController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> updateLanguage(String preferredLanguage) async {
    state = const AsyncLoading();
    try {
      await ref
          .read(accountRepositoryProvider)
          .updateLanguage(preferredLanguage);
      await ref.read(secureStorageProvider).saveLocale(preferredLanguage);
      if (ref.mounted) state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> deactivate() async {
    state = const AsyncLoading();
    try {
      await ref.read(accountRepositoryProvider).deactivate();
      if (ref.mounted) state = const AsyncData(null);
      await ref.read(authSessionProvider.notifier).logoutLocally();
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> logoutAllDevices() async {
    state = const AsyncLoading();
    try {
      await ref.read(accountRepositoryProvider).logoutAllDevices();
      if (ref.mounted) state = const AsyncData(null);
      await ref.read(authSessionProvider.notifier).logoutLocally();
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> deleteAccount() async {
    state = const AsyncLoading();
    try {
      await ref.read(accountRepositoryProvider).deleteAccount();
      if (ref.mounted) state = const AsyncData(null);
      await ref.read(authSessionProvider.notifier).logoutLocally();
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
