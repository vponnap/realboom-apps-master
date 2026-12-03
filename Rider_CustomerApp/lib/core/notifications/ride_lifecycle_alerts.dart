import '../../features/cab_booking/cab_booking_constants.dart';
import '../../features/cab_booking/domain/json_readers.dart';
import '../../features/cab_booking/presentation/fare_format.dart';
import 'fcm_message_type.dart';

/// Title and body of a ride alert.
class RideAlert {
  const RideAlert(this.title, this.body);

  final String title;
  final String body;
}

/// The local notification text for a ride lifecycle push (or socket frame)
/// of [type] with [data] (push data values are strings); null for types that
/// have their own notification or none. NMS's own notification text wins when
/// given ([title] / [body]).
RideAlert? rideLifecycleAlert(FcmMessageType type, Map<String, dynamic> data, {String? title, String? body}) {
  String? money(String key) {
    final value = readAmount(data[key]);
    return value == null ? null : formatFare(value);
  }

  final fallback = switch (type) {
    FcmMessageType.driverNearby => RideAlert(
        RidePushStrings.driverNearbyTitle,
        RidePushStrings.driverNearbyBody(readDouble(data['distanceMeters'])?.round()),
      ),
    FcmMessageType.waitingChargeStarted => RideAlert(
        RidePushStrings.waitingChargeTitle,
        RidePushStrings.waitingChargeBody(money('waitingChargePerMin')),
      ),
    FcmMessageType.rideCompleted => RideAlert(
        RidePushStrings.rideCompletedTitle,
        RidePushStrings.paymentPendingBody(money('finalFare')),
      ),
    FcmMessageType.paymentPending => RideAlert(
        RidePushStrings.paymentPendingTitle,
        RidePushStrings.paymentPendingBody(money('finalFare')),
      ),
    FcmMessageType.paymentCompleted => RideAlert(
        RidePushStrings.paymentCompletedTitle,
        RidePushStrings.paymentCompletedBody(money('finalFare')),
      ),
    FcmMessageType.paymentFailed =>
      const RideAlert(RidePushStrings.paymentFailedTitle, RidePushStrings.paymentFailedBody),
    FcmMessageType.rideClosed => const RideAlert(RidePushStrings.rideClosedTitle, RidePushStrings.rideClosedBody),
    FcmMessageType.earlyDropRequested =>
      const RideAlert(EarlyDropStrings.notificationTitle, EarlyDropStrings.notificationBody),
    FcmMessageType.earlyDropAccepted || FcmMessageType.earlyDropAutoAccepted =>
      const RideAlert(RidePushStrings.earlyDropOutcomeTitle, RidePushStrings.earlyDropAcceptedBody),
    FcmMessageType.earlyDropDeclined || FcmMessageType.earlyDropAutoDeclined =>
      const RideAlert(RidePushStrings.earlyDropOutcomeTitle, RidePushStrings.earlyDropDeclinedBody),
    FcmMessageType.rideDisputeOpened =>
      const RideAlert(RidePushStrings.disputeOpenedTitle, RidePushStrings.disputeOpenedBody),
    FcmMessageType.rideDisputeResolved =>
      const RideAlert(RidePushStrings.disputeResolvedTitle, RidePushStrings.disputeResolvedBody),
    _ => null,
  };
  if (fallback == null) return null;
  final t = title?.trim();
  final b = body?.trim();
  return RideAlert(
    t == null || t.isEmpty ? fallback.title : t,
    b == null || b.isEmpty ? fallback.body : b,
  );
}
