import 'package:flutter/material.dart';

import '../../../core/constants/app_constants.dart';
import '../cab_booking_constants.dart';
import '../domain/booking_details.dart';

/// My Trips filter keys (also shown as the chip text).
class TripFilters {
  const TripFilters._();

  static const String all = 'All';
  static const String upcoming = 'Upcoming';
  static const String completed = 'Completed';
  static const String cancelled = 'Cancelled';

  static const List<String> values = [all, upcoming, completed, cancelled];
}

/// Trips shown under [filter]. "Upcoming" holds rides that are still ahead or
/// in progress; a finished trip whose fare is still due (PAYMENT_PENDING,
/// PAYMENT_FAILED) is not a future trip, so it sits under "Completed" with a
/// "Payment pending" label instead.
List<BookingDetails> tripsForFilter(List<BookingDetails> all, String filter) => switch (filter) {
      TripFilters.upcoming => all.where((t) => t.isActive).toList(),
      TripFilters.completed => all.where((t) => t.isCompleted || t.isPaymentDue).toList(),
      TripFilters.cancelled => all.where((t) => t.status == RideStatuses.cancelled).toList(),
      _ => all,
    };

/// Label for a ride status code; codes without a label are humanised
/// (RIDE_STARTED -> "Ride Started"). The code itself is never translated.
String tripStatusLabel(String status) => switch (status) {
      RideStatuses.rideCompleted || RideStatuses.paymentCompleted || RideStatuses.closed => TripStatusStrings.completed,
      RideStatuses.paymentPending => TripStatusStrings.paymentPending,
      RideStatuses.paymentFailed => TripStatusStrings.paymentFailed,
      RideStatuses.earlyDropRequested => TripStatusStrings.earlyDropRequested,
      _ => status
          .split('_')
          .map((w) => w.isEmpty ? w : '${w[0].toUpperCase()}${w.substring(1).toLowerCase()}')
          .join(' '),
    };

const Color _completedColor = Color(0xFF0A7A42);
const Color _cancelledColor = Color(0xFFD92D20);
const Color _inProgressColor = Color(0xFF176FA8);
const Color _pendingColor = Color(0xFFB05A00);

/// Colour of a ride status chip: green once the trip is completed, red when
/// cancelled, blue while riding, amber otherwise (including payment pending).
Color tripStatusColor(String status) {
  if (RideStatuses.completed.contains(status)) return _completedColor;
  if (status == RideStatuses.cancelled) return _cancelledColor;
  if (RideStatuses.inTrip.contains(status)) return _inProgressColor;
  return _pendingColor;
}
