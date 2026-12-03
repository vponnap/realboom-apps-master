import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../providers/booking_flow_provider.dart';
import '../providers/trip_share_provider.dart';

/// Shares the current ride live (link + share sheet) and shows what went
/// wrong, if anything. Used by the ride screen and the Safety Center.
Future<TripShareOutcome> shareLiveTrip(BuildContext context, WidgetRef ref) async {
  final messenger = ScaffoldMessenger.maybeOf(context);
  final outcome = await ref.read(tripShareProvider.notifier).share(ref.read(bookingFlowProvider));
  final message = tripShareMessage(outcome);
  if (message != null) messenger?.showSnackBar(SnackBar(content: Text(message)));
  return outcome;
}

/// Stops sharing the current ride and says so.
Future<TripShareOutcome> stopLiveTripShare(BuildContext context, WidgetRef ref) async {
  final messenger = ScaffoldMessenger.maybeOf(context);
  final rideId = ref.read(bookingFlowProvider).rideId;
  if (rideId == null || rideId.isEmpty) return TripShareOutcome.noActiveTrip;
  final outcome = await ref.read(tripShareProvider.notifier).stop(rideId);
  final message = tripShareMessage(outcome);
  if (message != null) messenger?.showSnackBar(SnackBar(content: Text(message)));
  return outcome;
}
