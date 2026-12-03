import 'package:flutter_riverpod/flutter_riverpod.dart';

class CallInvite {
  final String rideId;
  final String callerRole;

  const CallInvite({required this.rideId, required this.callerRole});
}

final callInviteProvider = StateProvider<CallInvite?>((ref) => null);
final callAnsweredProvider = StateProvider<bool>((ref) => false);
