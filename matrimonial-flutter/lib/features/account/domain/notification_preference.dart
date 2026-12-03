import '../../../core/util/enum_json.dart';
import '../../../l10n/generated/app_localizations.dart';

enum NotificationChannel { push, email, sms, none }

extension NotificationChannelX on NotificationChannel {
  String get apiValue => switch (this) {
    NotificationChannel.push => 'PUSH',
    NotificationChannel.email => 'EMAIL',
    NotificationChannel.sms => 'SMS',
    NotificationChannel.none => 'NONE',
  };
  String label(AppLocalizations l10n) => switch (this) {
    NotificationChannel.push => l10n.notificationChannelPush,
    NotificationChannel.email => l10n.notificationChannelEmail,
    NotificationChannel.sms => l10n.notificationChannelSms,
    NotificationChannel.none => l10n.notificationChannelOff,
  };
  static NotificationChannel? fromApi(String? raw) =>
      enumFromApi(NotificationChannel.values, raw, (v) => v.apiValue);
}

/// `NotificationPreferenceRequest`/`NotificationPreferenceResponse` — one
/// channel choice per event type. No row server-side means "everything on
/// PUSH" (see matrimonial-api's NotificationPreferenceService).
class NotificationPreference {
  const NotificationPreference({
    required this.newInterestChannel,
    required this.interestAcceptedChannel,
    required this.newMatchChannel,
    required this.newMessageChannel,
  });

  final NotificationChannel newInterestChannel;
  final NotificationChannel interestAcceptedChannel;
  final NotificationChannel newMatchChannel;
  final NotificationChannel newMessageChannel;

  factory NotificationPreference.fromJson(
    Map<String, dynamic> json,
  ) => NotificationPreference(
    newInterestChannel:
        NotificationChannelX.fromApi(json['newInterestChannel'] as String?) ??
        NotificationChannel.push,
    interestAcceptedChannel:
        NotificationChannelX.fromApi(
          json['interestAcceptedChannel'] as String?,
        ) ??
        NotificationChannel.push,
    newMatchChannel:
        NotificationChannelX.fromApi(json['newMatchChannel'] as String?) ??
        NotificationChannel.push,
    newMessageChannel:
        NotificationChannelX.fromApi(json['newMessageChannel'] as String?) ??
        NotificationChannel.push,
  );

  Map<String, dynamic> toJson() => {
    'newInterestChannel': newInterestChannel.apiValue,
    'interestAcceptedChannel': interestAcceptedChannel.apiValue,
    'newMatchChannel': newMatchChannel.apiValue,
    'newMessageChannel': newMessageChannel.apiValue,
  };

  NotificationPreference copyWith({
    NotificationChannel? newInterestChannel,
    NotificationChannel? interestAcceptedChannel,
    NotificationChannel? newMatchChannel,
    NotificationChannel? newMessageChannel,
  }) => NotificationPreference(
    newInterestChannel: newInterestChannel ?? this.newInterestChannel,
    interestAcceptedChannel:
        interestAcceptedChannel ?? this.interestAcceptedChannel,
    newMatchChannel: newMatchChannel ?? this.newMatchChannel,
    newMessageChannel: newMessageChannel ?? this.newMessageChannel,
  );
}
