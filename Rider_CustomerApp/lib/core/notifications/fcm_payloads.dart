import '../money/money.dart';
import '../constants/app_constants.dart';

class DriverAssignedPayload {
  final String rideId;
  final String driverName;
  final String vehicleNumber;
  final double etaMinutes;

  const DriverAssignedPayload({
    required this.rideId,
    required this.driverName,
    required this.vehicleNumber,
    required this.etaMinutes,
  });

  factory DriverAssignedPayload.fromMap(Map<String, dynamic> d) =>
      DriverAssignedPayload(
        rideId: d['rideId'] as String? ?? '',
        driverName: d['driverName'] as String? ?? 'Your Driver',
        vehicleNumber: d['vehicleNumber'] as String? ?? '',
        etaMinutes: double.tryParse(d['etaMinutes']?.toString() ?? '') ?? 0,
      );
}

class RideCompletedPayload {
  final String rideId;
  final double fare;

  const RideCompletedPayload({required this.rideId, required this.fare});

  factory RideCompletedPayload.fromMap(Map<String, dynamic> d) =>
      RideCompletedPayload(
        rideId: d['rideId'] as String? ?? '',
        fare: Money.fromJson(d['fare'])?.doubleValue ?? 0,
      );
}

class RideCancelledPayload {
  final String rideId;
  final String reason;

  const RideCancelledPayload({required this.rideId, required this.reason});

  factory RideCancelledPayload.fromMap(Map<String, dynamic> d) =>
      RideCancelledPayload(
        rideId: d['rideId'] as String? ?? '',
        reason: d['reason'] as String? ?? '',
      );
}

class ChatPayload {
  final String senderId;
  final String senderName;
  final String message;

  const ChatPayload({
    required this.senderId,
    required this.senderName,
    required this.message,
  });

  factory ChatPayload.fromMap(Map<String, dynamic> d) => ChatPayload(
        senderId: d['senderId'] as String? ?? '',
        senderName: d['senderName'] as String? ?? 'Driver',
        message: d['message'] as String? ?? '',
      );
}

class CallInvitePayload {
  final String rideId;
  final String callerRole;

  const CallInvitePayload({required this.rideId, required this.callerRole});

  factory CallInvitePayload.fromMap(Map<String, dynamic> d) => CallInvitePayload(
        rideId: d['rideId'] as String? ?? '',
        callerRole: d['callerRole'] as String? ?? ActorRoles.driver,
      );
}
