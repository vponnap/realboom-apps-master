import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/storage/secure_storage.dart';
import '../cab_booking_constants.dart';
import '../data/booking_repository.dart';
import '../domain/cancellation_reason.dart';
import '../providers/booking_flow_provider.dart';
import 'fare_format.dart';
import 'widgets/cancellation_reasons_sheet.dart';

/// Whether a customer may still cancel a ride in [status] (the ride service refuses once the trip has started).
bool canCustomerCancel(String? status) => status == null || CancelRideConfig.cancellableStatuses.contains(status);

/// The message shown after a customer cancel: the fee when one was charged.
String cancelOutcomeMessage(CancelRideOutcome outcome) =>
    outcome.hasFee ? CancelRideStrings.cancelledWithFee(formatFare(outcome.fee!)) : CancelRideStrings.cancelled;

/// Every customer cancel (9.8): asks the reason first, then cancels [rideId] with it and tells the outcome (with the
/// cancellation fee when the driver was already arriving). When [rideId] is the ride of the booking flow, the flow
/// forgets it (the trip is kept) so nothing of it is shown as current. Returns true when the ride was cancelled; false
/// when the customer kept it or the cancel failed (a message says so).
Future<bool> cancelRideWithReason(
  BuildContext context,
  WidgetRef ref, {
  required String rideId,
  String? status,
}) async {
  if (rideId.isEmpty) return false;
  final repository = ref.read(bookingRepositoryProvider);
  final reason = await showCancellationReasonsSheet(
    context,
    loadReasons: repository.getCancellationReasons,
    feeMayApply: CancelRideConfig.feeStatuses.contains(status),
  );
  if (reason == null || reason.trim().isEmpty || !context.mounted) return false;
  final messenger = ScaffoldMessenger.maybeOf(context);
  try {
    final userId = await ref.read(secureStorageProvider).getUserId() ?? '';
    final outcome = await repository.cancelRide(rideId: rideId, userId: userId, reason: reason);
    final flow = ref.read(bookingFlowProvider.notifier);
    if (ref.read(bookingFlowProvider).rideId == rideId) flow.clearEndedSearch();
    messenger?.showSnackBar(SnackBar(content: Text(cancelOutcomeMessage(outcome))));
    return true;
  } catch (_) {
    messenger?.showSnackBar(const SnackBar(content: Text(CancelRideStrings.failed)));
    return false;
  }
}
