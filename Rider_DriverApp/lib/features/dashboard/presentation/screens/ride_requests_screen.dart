import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/models/money.dart';
import '../../../../core/socket/driver_socket_service.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../../core/widgets/app_scroll_view.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../../core/widgets/common_app_header.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../trips/presentation/trip_action_flow.dart';
import '../../data/dashboard_repository.dart';
import '../../domain/ride_request_events.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../trips/domain/ride_request.dart';

class RideRequestsScreen extends ConsumerWidget {
  const RideRequestsScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final requests = ref.watch(driverSocketProvider).requests;
    return Scaffold(
      backgroundColor: context.palette.background,
      body: SafeArea(
        bottom: false,
        child: Focus(
          autofocus: true,
          child: AppScrollView(
              // DriverShell's outer Scaffold already reserves space above
              // its bottomNavigationBar for this body.
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 24),
              separator: const SizedBox(height: 12),
              children: [
                CommonSecondaryHeader(
                  title: 'Ride Requests',
                  subtitle: requests.isEmpty
                      ? 'No pending requests'
                      : '${requests.length} request${requests.length == 1 ? '' : 's'} pending',
                  icon: Icons.assignment_rounded,
                  accent: context.palette.requestOrange,
                  fallback: '/dashboard',
                ),
                if (requests.isEmpty)
                  const Padding(
                    padding: EdgeInsets.only(top: 32),
                    child: AppEmptyState(
                      icon: Icons.assignment_turned_in_rounded,
                      title: 'No pending requests',
                      subtitle: 'New ride requests will appear here the moment they come in.',
                    ),
                  )
                else
                  for (final ride in requests) _RideRequestTile(ride: ride),
              ],
          ),
        ),
      ),
    );
  }
}

class _RideRequestTile extends ConsumerWidget {
  const _RideRequestTile({required this.ride});

  final RideRequest ride;

  Future<void> _decline(WidgetRef ref) async {
    final driverId = ref.read(authStateProvider).driverId;
    ref.read(driverSocketProvider.notifier).removeRequest(ride.rideId);
    if (driverId == null) return;
    try {
      await ref.read(dashboardRepositoryProvider).recordRideRequestEvent(
            driverId: driverId,
            rideId: ride.rideId,
            eventType: RideRequestEvents.declined,
            reason: 'Driver declined from requests list',
          );
    } catch (_) {
      // The ride should still leave the local request queue even if analytics fails.
    }
  }

  Future<void> _accept(BuildContext context, WidgetRef ref) async {
    final driverId = ref.read(authStateProvider).driverId;
    if (driverId == null) return;
    try {
      final response =
          await ref.read(dashboardRepositoryProvider).acceptRide(ride, driverId);
      ref.read(driverSocketProvider.notifier).removeRequest(ride.rideId);
      // Best-effort progress signal for the customer's UI — never blocks the driver's flow.
      unawaited(ref
          .read(tripActionFlowProvider)
          .markEnRoute(rideId: ride.rideId, driverId: driverId)
          .catchError((_) {}));
      // copyWith keeps every field of the offer (paymentMethod included) and adds the OTP.
      final accepted = ride.copyWith(otp: response['otp']?.toString());
      if (context.mounted) context.push('/trip-details', extra: accepted);
    } catch (_) {
      if (!context.mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Could not accept this ride.')),
      );
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    return AppCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                Money.formatOrZero(ride.amount, decimalDigits: 0),
                style: TextStyle(
                  color: palette.primaryDark,
                  fontSize: 28,
                  fontWeight: FontWeight.w900,
                  height: 1,
                ),
              ),
              const Spacer(),
              Column(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  if (ride.vehicleType != null)
                    Container(
                      margin: const EdgeInsets.only(bottom: 6),
                      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                      decoration: BoxDecoration(
                        color: palette.primarySoft,
                        borderRadius: BorderRadius.circular(6),
                      ),
                      child: Text(
                        ride.vehicleType!,
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                          color: palette.primaryDark,
                        ),
                      ),
                    ),
                  Text(
                    '${(ride.distanceKm ?? 0).toStringAsFixed(1)} km',
                    style: TextStyle(color: palette.textSecondary, fontWeight: FontWeight.w600),
                  ),
                ],
              ),
            ],
          ),
          if (ride.tipAmount?.isPositive ?? false) ...[
            const SizedBox(height: 4),
            Row(
              children: [
                Icon(Icons.add_circle_outline_rounded, size: 14, color: palette.success),
                const SizedBox(width: 4),
                Text(
                  '${ride.tipAmount!.format(decimalDigits: 0)} tip included',
                  style: TextStyle(color: palette.success, fontWeight: FontWeight.w700, fontSize: 12.5),
                ),
              ],
            ),
          ],
          const SizedBox(height: 16),
          _LocationLine(icon: Icons.radio_button_checked, color: palette.success, text: ride.pickup ?? 'Pickup location unavailable'),
          Padding(
            padding: const EdgeInsets.only(left: 10),
            child: Column(
              children: List.generate(
                3,
                (_) => Container(
                  width: 2,
                  height: 4,
                  margin: const EdgeInsets.symmetric(vertical: 2),
                  decoration: BoxDecoration(
                    color: palette.border,
                    borderRadius: BorderRadius.circular(1),
                  ),
                ),
              ),
            ),
          ),
          _LocationLine(icon: Icons.location_on_rounded, color: palette.error, text: ride.drop ?? 'Drop location unavailable'),
          const SizedBox(height: 18),
          Row(
            children: [
              Expanded(
                child: CommonSecondaryButton(
                  label: 'Decline',
                  onPressed: () => _decline(ref),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: CommonPrimaryButton(
                  label: 'Accept',
                  onPressed: () => _accept(context, ref),
                  color: palette.statusGreen,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _LocationLine extends StatelessWidget {
  const _LocationLine({required this.icon, required this.color, required this.text});

  final IconData icon;
  final Color color;
  final String text;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Icon(icon, color: color, size: 22),
        const SizedBox(width: 10),
        Expanded(child: Text(text)),
      ],
    );
  }
}
