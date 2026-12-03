import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../auth/providers/auth_provider.dart';
import '../../dashboard/data/dashboard_repository.dart';
import '../domain/support_models.dart';

/// A ride the driver can attach to a ticket.
class TicketRideOption {
  const TicketRideOption({required this.rideId, required this.label});

  final String rideId;
  final String label;
}

/// The driver's most recent rides for the "related ride" picker. Empty when
/// they cannot be loaded: the ride is optional on a ticket.
final ticketRideOptionsProvider = FutureProvider.autoDispose<List<TicketRideOption>>((ref) async {
  final driverId = ref.watch(authStateProvider.select((s) => s.driverId));
  if (driverId == null) return const [];
  try {
    final bookings = await ref.read(dashboardRepositoryProvider).fetchDriverBookings(driverId);
    return [...bookings.activeBookings, ...bookings.tripHistory]
        .where((b) => b.rideId.isNotEmpty)
        .take(HelpdeskLimits.rideOptions)
        .map((b) => TicketRideOption(
              rideId: b.rideId,
              label: [
                _short(b.pickupLocation),
                _short(b.dropLocation),
              ].whereType<String>().join(' → ').ifEmpty(b.rideId),
            ))
        .toList();
  } catch (_) {
    return const [];
  }
});

String? _short(String? place) {
  final first = place?.split(',').first.trim();
  return first == null || first.isEmpty ? null : first;
}

extension on String {
  String ifEmpty(String fallback) => isEmpty ? fallback : this;
}
