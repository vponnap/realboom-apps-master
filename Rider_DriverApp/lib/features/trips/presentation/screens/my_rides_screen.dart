import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';
import 'package:url_launcher/url_launcher.dart';
import '../../../../core/models/money.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_skeleton.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../../../core/widgets/common_buttons.dart';
import '../../../../core/widgets/staggered_fade_in.dart';
import '../../../auth/providers/auth_provider.dart';
import '../../../dashboard/data/dashboard_repository.dart';
import '../../../../core/constants/app_constants.dart';
import '../../domain/booking_details.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

String _fmtDate(DateTime? dt) {
  if (dt == null) return '—';
  return formatInZone(dt, 'dd MMM yyyy • hh:mm a');
}

String _vehicleLabel(String? type) {
  if (type == null || type.isEmpty) return 'Cab Ride';
  final words = type.split('_').map((w) =>
      w.isEmpty ? w : '${w[0].toUpperCase()}${w.substring(1).toLowerCase()}');
  return '${words.join(' ')} Ride';
}

IconData _vehicleIcon(String? type) => switch (type?.toUpperCase()) {
      'AUTO' || 'AUTO_RICKSHAW' => Icons.electric_rickshaw_rounded,
      'BIKE' || 'MOTORCYCLE' => Icons.two_wheeler_rounded,
      'VAN' || 'MINIVAN' || 'MINI' => Icons.airport_shuttle_rounded,
      'TRUCK' || 'PARCEL' || 'GOODS' => Icons.local_shipping_rounded,
      _ => Icons.local_taxi_rounded,
    };

Color _statusColor(AppPalette palette, String status) => switch (status) {
      'COMPLETED' || RideStatuses.rideCompleted || RideStatuses.closed => palette.success,
      'CANCELLED' => palette.error,
      'STARTED' || RideStatuses.rideStarted || RideStatuses.earlyDropRequested => palette.primary,
      _ => palette.requestOrange,
    };

String _statusLabel(String status) {
  final words = status.split('_').map((w) =>
      w.isEmpty ? w : '${w[0].toUpperCase()}${w.substring(1).toLowerCase()}');
  return words.join(' ');
}

String _shortName(String? location) {
  if (location == null || location.isEmpty) return 'Unknown destination';
  return location.split(',').first.trim();
}

// ─────────────────────────────────────────────────────────────────────────────
// Main screen
// ─────────────────────────────────────────────────────────────────────────────

class MyRidesScreen extends ConsumerWidget {
  const MyRidesScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auth = ref.watch(authStateProvider);
    final driverId = auth.driverId;
    final driverName = auth.user?.name?.trim();
    final displayName = driverName?.isNotEmpty == true ? driverName! : 'Driver Partner';

    if (driverId == null) {
      return _RidesShell(
        displayName: displayName,
        filter: 'All',
        onFilter: (_) {},
        content: const AppEmptyState(
          icon: Icons.person_off_outlined,
          title: 'Driver profile is not ready',
          subtitle: 'Please try again in a moment.',
        ),
      );
    }

    return _RidesLoader(driverId: driverId, displayName: displayName);
  }
}

class _RidesLoader extends ConsumerStatefulWidget {
  const _RidesLoader({required this.driverId, required this.displayName});
  final String driverId;
  final String displayName;

  @override
  ConsumerState<_RidesLoader> createState() => _RidesLoaderState();
}

class _RidesLoaderState extends ConsumerState<_RidesLoader> {
  String _filter = 'All';
  late Future<BookingList> _future = _load();

  Future<BookingList> _load() =>
      ref.read(dashboardRepositoryProvider).fetchDriverBookings(widget.driverId);

  Future<void> _refresh() async {
    final next = _load();
    setState(() => _future = next);
    await next;
  }

  List<BookingDetails> _apply(List<BookingDetails> all) => switch (_filter) {
        'Active' => all.where((t) => t.isActive).toList(),
        'Completed' => all.where((t) => t.status == 'COMPLETED').toList(),
        'Cancelled' => all.where((t) => t.status == 'CANCELLED').toList(),
        _ => all,
      };

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<BookingList>(
      future: _future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return _RidesShell(
            displayName: widget.displayName,
            filter: _filter,
            onFilter: (f) => setState(() => _filter = f),
            content: const SkeletonList(itemCount: 5, itemHeight: 74, showLeading: true),
          );
        }

        if (snapshot.hasError) {
          return _RidesShell(
            displayName: widget.displayName,
            filter: _filter,
            onFilter: (f) => setState(() => _filter = f),
            content: AppErrorState(
              message: 'Unable to load your rides. Check your connection and try again.',
              onRetry: _refresh,
            ),
          );
        }

        final data = snapshot.data ?? const BookingList(activeBookings: [], tripHistory: []);
        final all = [...data.activeBookings, ...data.tripHistory];
        final filtered = _apply(all);

        return _RidesShell(
          displayName: widget.displayName,
          filter: _filter,
          onFilter: (f) => setState(() => _filter = f),
          content: filtered.isEmpty
              ? _EmptyState(filter: _filter, onRefresh: _refresh)
              : _RideList(trips: filtered, onRefresh: _refresh),
        );
      },
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shell (header + filter chips + content)
// ─────────────────────────────────────────────────────────────────────────────

class _RidesShell extends StatelessWidget {
  const _RidesShell({
    required this.displayName,
    required this.filter,
    required this.onFilter,
    required this.content,
  });

  final String displayName;
  final String filter;
  final ValueChanged<String> onFilter;
  final Widget content;

  static const _filters = ['All', 'Active', 'Completed', 'Cancelled'];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: SafeArea(
        bottom: false,
        child: Column(
          children: [
            // Header
            Material(
              color: palette.card,
              elevation: 0,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Padding(
                    padding: const EdgeInsets.fromLTRB(4, 8, 16, 0),
                    child: Row(
                      children: [
                        IconButton(
                          icon: const Icon(Icons.arrow_back_rounded),
                          onPressed: () => context.go('/dashboard'),
                          color: palette.textPrimary,
                        ),
                        const SizedBox(width: 2),
                        Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'My Rides',
                              style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: palette.textPrimary),
                            ),
                            Text(
                              displayName,
                              style: TextStyle(fontSize: 12, color: palette.textMuted),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                  // Filter chips
                  SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    padding: const EdgeInsets.fromLTRB(16, 10, 16, 14),
                    child: Row(
                      children: _filters.map((f) {
                        final selected = filter == f;
                        return Padding(
                          padding: const EdgeInsets.only(right: 8),
                          child: GestureDetector(
                            onTap: () => onFilter(f),
                            child: AnimatedContainer(
                              duration: const Duration(milliseconds: 150),
                              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 7),
                              decoration: BoxDecoration(
                                color: selected ? palette.primary : palette.background,
                                borderRadius: BorderRadius.circular(20),
                                border: Border.all(
                                  color: selected ? palette.primary : palette.border,
                                  width: 1.2,
                                ),
                              ),
                              child: Text(
                                f,
                                style: TextStyle(
                                  fontSize: 13,
                                  fontWeight: FontWeight.w600,
                                  color: selected ? palette.textOnPrimary : palette.textSecondary,
                                ),
                              ),
                            ),
                          ),
                        );
                      }).toList(),
                    ),
                  ),
                ],
              ),
            ),
            Divider(height: 1, thickness: 1, color: palette.border),
            Expanded(child: content),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Ride list
// ─────────────────────────────────────────────────────────────────────────────

class _RideList extends StatelessWidget {
  const _RideList({required this.trips, required this.onRefresh});
  final List<BookingDetails> trips;
  final Future<void> Function() onRefresh;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return RefreshIndicator(
      onRefresh: onRefresh,
      child: ListView.builder(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: EdgeInsets.only(bottom: MediaQuery.paddingOf(context).bottom + 24),
        itemCount: trips.length,
        itemBuilder: (context, index) {
          final b = trips[index];
          return StaggeredFadeIn(
            delay: Duration(milliseconds: 35 * index.clamp(0, 10)),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                _RideListItem(booking: b),
                Divider(
                  height: 1,
                  thickness: 1,
                  indent: 74,
                  color: palette.border,
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Flat list item
// ─────────────────────────────────────────────────────────────────────────────

class _RideListItem extends StatelessWidget {
  const _RideListItem({required this.booking});
  final BookingDetails booking;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final sc = _statusColor(palette, booking.status);
    final amount = booking.totalAmount ?? booking.fareAmount;

    return InkWell(
      onTap: () => context.push('/my-rides/${booking.rideId}', extra: booking),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        child: Row(
          children: [
            // Vehicle icon
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: palette.backgroundSoft,
                borderRadius: BorderRadius.circular(10),
                border: Border.all(color: palette.border),
              ),
              child: Icon(_vehicleIcon(booking.vehicleType), size: 22, color: palette.textSecondary),
            ),
            const SizedBox(width: 14),
            // Text
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _shortName(booking.dropLocation),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: palette.textPrimary),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    _fmtDate(null),
                    style: TextStyle(fontSize: 12, color: palette.textMuted),
                  ),
                  const SizedBox(height: 3),
                  Row(
                    children: [
                      if (amount != null) ...[
                        Text(
                          amount.format(decimalDigits: 0),
                          style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: palette.textSecondary),
                        ),
                        Text('  •  ', style: TextStyle(fontSize: 12, color: palette.textMuted)),
                      ],
                      Text(
                        _statusLabel(booking.status),
                        style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: sc),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            Icon(Icons.chevron_right_rounded, color: palette.textMuted, size: 22),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Ride detail screen
// ─────────────────────────────────────────────────────────────────────────────

/// S64 — Ride History Detail. Reached via `/my-rides/:id` with the booking
/// passed as `extra` (the id path segment exists for deep-link readability;
/// the object itself carries the data, matching the `/trip-details` pattern).
class RideHistoryDetailScreen extends StatefulWidget {
  const RideHistoryDetailScreen({super.key, required this.booking});
  final BookingDetails? booking;

  @override
  State<RideHistoryDetailScreen> createState() => _RideHistoryDetailScreenState();
}

class _RideHistoryDetailScreenState extends State<RideHistoryDetailScreen> {
  bool _addressExpanded = true;

  void _resume() {
    final b = widget.booking;
    if (b == null) return;
    context.push(b.resumeRoute, extra: b.toRideRequest());
  }

  Future<void> _openRoute() async {
    final b = widget.booking;
    if (b == null || b.pickupLat == null || b.dropLat == null) return;
    final uri = Uri.https('www.google.com', '/maps/dir/', {
      'api': '1',
      'origin': '${b.pickupLat},${b.pickupLng}',
      'destination': '${b.dropLat},${b.dropLng}',
      'travelmode': 'driving',
    });
    await launchUrl(uri, mode: LaunchMode.externalApplication);
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final b = widget.booking;

    if (b == null) {
      return Scaffold(
        backgroundColor: palette.background,
        appBar: AppBar(title: const Text('Ride Details')),
        body: AppErrorState(
          message: 'This ride could not be found.',
          onRetry: () => Navigator.of(context).maybePop(),
        ),
      );
    }

    final isActive = b.isActive;

    return Scaffold(
      backgroundColor: palette.backgroundSoft,
      appBar: AppBar(
        title: const Text('Ride Details'),
        centerTitle: false,
        elevation: 0,
        backgroundColor: palette.card,
        foregroundColor: palette.textPrimary,
        surfaceTintColor: Colors.transparent,
        titleTextStyle: Theme.of(context).textTheme.titleMedium?.copyWith(
              color: palette.textPrimary,
            ),
        iconTheme: IconThemeData(color: palette.textPrimary),
      ),
      body: ListView(
        padding: EdgeInsets.fromLTRB(16, 16, 16, 24 + MediaQuery.paddingOf(context).bottom),
        children: [
          // Resume banner for active rides
          if (isActive) ...[
            _ResumeBanner(booking: b, onResume: _resume),
            const SizedBox(height: 12),
          ],

          // OTP for active rides
          if (b.otp != null && isActive) ...[
            _OtpBanner(otp: b.otp!),
            const SizedBox(height: 12),
          ],

          // Main info card
          _InfoCard(
            booking: b,
            addressExpanded: _addressExpanded,
            onToggleAddress: () => setState(() => _addressExpanded = !_addressExpanded),
            onOpenMaps: _openRoute,
          ),

          const SizedBox(height: 12),

          // Support card
          const _SupportCard(),

          const SizedBox(height: 20),

          // Earnings summary label
          Row(
            children: [
              Icon(Icons.account_balance_wallet_rounded, size: 15, color: palette.textMuted),
              const SizedBox(width: 6),
              Text(
                'TRIP SUMMARY',
                style: TextStyle(fontSize: 11, fontWeight: FontWeight.w800, color: palette.textMuted, letterSpacing: 0.9),
              ),
            ],
          ),
          const SizedBox(height: 10),

          _EarningsSummaryCard(booking: b),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Resume / start trip banner
// ─────────────────────────────────────────────────────────────────────────────

class _ResumeBanner extends StatelessWidget {
  const _ResumeBanner({required this.booking, required this.onResume});
  final BookingDetails booking;
  final VoidCallback onResume;

  @override
  Widget build(BuildContext context) {
    final started = booking.isInTrip;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(color: context.palette.card, borderRadius: BorderRadius.circular(16)),
      child: CommonPrimaryButton(
        label: started ? 'Resume — Complete Trip' : 'Resume — Start Trip',
        onPressed: onResume,
        icon: started ? Icons.flag_outlined : Icons.play_arrow_rounded,
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// OTP banner
// ─────────────────────────────────────────────────────────────────────────────

class _OtpBanner extends StatelessWidget {
  const _OtpBanner({required this.otp});
  final String otp;

  Future<void> _copy(BuildContext context) async {
    await Clipboard.setData(ClipboardData(text: otp));
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('OTP copied')));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return GestureDetector(
      onTap: () => _copy(context),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
        decoration: BoxDecoration(
          color: palette.primary.withValues(alpha: 0.08),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: palette.primary.withValues(alpha: 0.2)),
        ),
        child: Row(
          children: [
            Icon(Icons.key_rounded, size: 18, color: palette.primary),
            const SizedBox(width: 10),
            Text('Trip OTP: ', style: TextStyle(fontSize: 14, color: palette.primary)),
            Text(otp, style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900, color: palette.primary, letterSpacing: 2)),
            const Spacer(),
            Icon(Icons.copy_rounded, size: 16, color: palette.primary),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Info card (vehicle + expandable address)
// ─────────────────────────────────────────────────────────────────────────────

class _InfoCard extends StatelessWidget {
  const _InfoCard({
    required this.booking,
    required this.addressExpanded,
    required this.onToggleAddress,
    required this.onOpenMaps,
  });

  final BookingDetails booking;
  final bool addressExpanded;
  final VoidCallback onToggleAddress;
  final VoidCallback onOpenMaps;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final sc = _statusColor(palette, booking.status);
    final amount = booking.totalAmount ?? booking.fareAmount;
    final b = booking;
    final hasRoute = b.pickupLat != null && b.dropLat != null;

    return Container(
      decoration: BoxDecoration(color: palette.card, borderRadius: BorderRadius.circular(16)),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Vehicle row
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 14),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        _vehicleLabel(b.vehicleType),
                        style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800, color: palette.textPrimary),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        _fmtDate(null),
                        style: TextStyle(fontSize: 12, color: palette.textMuted),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          if (amount != null) ...[
                            Text(
                              amount.format(decimalDigits: 0),
                              style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900, color: palette.textPrimary),
                            ),
                            const SizedBox(width: 10),
                          ],
                          Container(
                            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                            decoration: BoxDecoration(
                              color: sc.withValues(alpha: 0.12),
                              borderRadius: BorderRadius.circular(20),
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                if (b.status == 'COMPLETED') Icon(Icons.check_rounded, size: 12, color: sc),
                                if (b.status == 'COMPLETED') const SizedBox(width: 3),
                                Text(
                                  _statusLabel(b.status),
                                  style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: sc),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
                Container(
                  width: 52,
                  height: 52,
                  decoration: BoxDecoration(color: palette.backgroundSoft, borderRadius: BorderRadius.circular(14)),
                  child: Icon(_vehicleIcon(b.vehicleType), size: 28, color: palette.textSecondary),
                ),
              ],
            ),
          ),

          // Address section header
          Divider(height: 1, color: palette.border),
          InkWell(
            onTap: onToggleAddress,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
              child: Row(
                children: [
                  Text('Address details', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: palette.textPrimary)),
                  const Spacer(),
                  Icon(
                    addressExpanded ? Icons.keyboard_arrow_up_rounded : Icons.keyboard_arrow_down_rounded,
                    color: palette.textMuted,
                  ),
                ],
              ),
            ),
          ),

          if (addressExpanded)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  _RideIdChip(rideId: b.rideId),
                  const SizedBox(height: 14),
                  _AddressTimeline(booking: b),
                  if (hasRoute) ...[
                    const SizedBox(height: 12),
                    SizedBox(
                      width: double.infinity,
                      child: OutlinedButton.icon(
                        onPressed: onOpenMaps,
                        icon: const Icon(Icons.map_rounded, size: 16),
                        label: const Text('Open route in Maps'),
                        style: OutlinedButton.styleFrom(
                          foregroundColor: palette.primary,
                          side: BorderSide(color: palette.primary.withValues(alpha: 0.4)),
                          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ),
        ],
      ),
    );
  }
}

class _RideIdChip extends StatelessWidget {
  const _RideIdChip({required this.rideId});
  final String rideId;

  Future<void> _copy(BuildContext context) async {
    await Clipboard.setData(ClipboardData(text: rideId));
    if (!context.mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Ride ID copied')));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return GestureDetector(
      onTap: () => _copy(context),
      child: Row(
        children: [
          Text('Ride ID  ', style: TextStyle(fontSize: 11, color: palette.textMuted)),
          Text('#$rideId', style: TextStyle(fontSize: 11, color: palette.textSecondary, fontWeight: FontWeight.w700)),
          const SizedBox(width: 6),
          Icon(Icons.copy_rounded, size: 12, color: palette.textMuted),
        ],
      ),
    );
  }
}

class _AddressTimeline extends StatelessWidget {
  const _AddressTimeline({required this.booking});
  final BookingDetails booking;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final hasDistance = (booking.distanceKm ?? 0) > 0;

    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsets.only(top: 2),
          child: Column(
            children: [
              Container(
                width: 11, height: 11,
                decoration: BoxDecoration(color: palette.statusGreen, shape: BoxShape.circle),
              ),
              ...List.generate(7, (_) => Container(
                width: 1.5, height: 5,
                margin: const EdgeInsets.symmetric(vertical: 2),
                color: palette.border,
              )),
              Container(
                width: 11, height: 11,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  border: Border.all(color: palette.error, width: 2.5),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(width: 14),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                booking.pickupLocation ?? 'Pickup location',
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: palette.textPrimary, height: 1.4),
              ),
              const SizedBox(height: 28),
              Text(
                booking.dropLocation ?? 'Drop location',
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: palette.textPrimary, height: 1.4),
              ),
              if (hasDistance) ...[
                const SizedBox(height: 10),
                Text(
                  '${(booking.distanceKm ?? 0).toStringAsFixed(1)} kms',
                  style: TextStyle(fontSize: 12, color: palette.textMuted, fontWeight: FontWeight.w500),
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Need help card
// ─────────────────────────────────────────────────────────────────────────────

class _SupportCard extends StatelessWidget {
  const _SupportCard();

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Material(
      color: palette.accentBlue.withValues(alpha: 0.08),
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        // A top-level route (not the /detail/support one nested inside
        // DriverShell's ShellRoute) — this card lives on a standalone
        // route itself (/my-rides/:id, outside the shell), and pushing a
        // shell-nested destination from there was rendering blank.
        onTap: () => context.push('/support'),
        borderRadius: BorderRadius.circular(16),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
          child: Row(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(color: palette.primary, shape: BoxShape.circle),
                child: Icon(Icons.headset_mic_rounded, color: palette.textOnPrimary, size: 22),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Need help?', style: TextStyle(fontSize: 14, fontWeight: FontWeight.w800, color: palette.textPrimary)),
                    const SizedBox(height: 2),
                    Text("We're a tap away", style: TextStyle(fontSize: 12, color: palette.textSecondary)),
                  ],
                ),
              ),
              Icon(Icons.chevron_right_rounded, color: palette.primary),
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Earnings / trip summary card
// ─────────────────────────────────────────────────────────────────────────────

class _EarningsSummaryCard extends StatelessWidget {
  const _EarningsSummaryCard({required this.booking});
  final BookingDetails booking;

  @override
  Widget build(BuildContext context) {
    final b = booking;
    final code = (b.fareAmount ?? b.totalAmount ?? b.tipAmount)?.code;
    final fare = b.fareAmount ?? b.totalAmount ?? Money.zero(Money.normalizeCode(code));
    final tip = b.tipAmount ?? Money.zero(fare.code);
    final total = b.totalAmount ?? (fare + tip);
    final dist = b.distanceKm ?? 0;

    return Container(
      decoration: BoxDecoration(color: context.palette.card, borderRadius: BorderRadius.circular(16)),
      child: Column(
        children: [
          if (dist > 0)
            _SummaryRow(label: 'Distance', value: '${dist.toStringAsFixed(1)} km'),
          _SummaryRow(label: 'Trip Fare', value: fare.format(decimalDigits: 0)),
          if (tip.isPositive) _SummaryRow(label: 'Tip', value: tip.format(decimalDigits: 0)),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: const _DashedLine(),
          ),
          _SummaryRow(
            label: 'Total Earnings',
            value: total.format(decimalDigits: 0),
            bold: true,
          ),
          const SizedBox(height: 4),
        ],
      ),
    );
  }
}

class _SummaryRow extends StatelessWidget {
  const _SummaryRow({required this.label, required this.value, this.bold = false});
  final String label;
  final String value;
  final bool bold;

  @override
  Widget build(BuildContext context) {
    final textPrimary = context.palette.textPrimary;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 0),
      child: Row(
        children: [
          Text(
            label,
            style: TextStyle(
              fontSize: bold ? 15 : 14,
              fontWeight: bold ? FontWeight.w700 : FontWeight.w400,
              color: textPrimary,
            ),
          ),
          const Spacer(),
          Text(
            value,
            style: TextStyle(
              fontSize: bold ? 15 : 14,
              fontWeight: bold ? FontWeight.w800 : FontWeight.w600,
              color: textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}

class _DashedLine extends StatelessWidget {
  const _DashedLine();

  @override
  Widget build(BuildContext context) {
    final border = context.palette.border;
    return LayoutBuilder(builder: (_, constraints) {
      const dash = 6.0;
      const gap = 4.0;
      final n = (constraints.maxWidth / (dash + gap)).floor();
      return Padding(
        padding: const EdgeInsets.symmetric(vertical: 14),
        child: Row(
          children: List.generate(n, (_) => Container(
            width: dash, height: 1,
            margin: const EdgeInsets.only(right: gap),
            color: border,
          )),
        ),
      );
    });
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Empty state
// ─────────────────────────────────────────────────────────────────────────────

class _EmptyState extends StatelessWidget {
  const _EmptyState({required this.filter, required this.onRefresh});
  final String filter;
  final Future<void> Function() onRefresh;

  @override
  Widget build(BuildContext context) {
    return RefreshIndicator(
      onRefresh: onRefresh,
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          Padding(
            padding: const EdgeInsets.only(top: 60),
            child: AppEmptyState(
              icon: Icons.route_outlined,
              title: filter == 'All' ? 'No rides yet' : 'No ${filter.toLowerCase()} rides',
              subtitle: 'Your ride history will appear here.',
            ),
          ),
        ],
      ),
    );
  }
}
