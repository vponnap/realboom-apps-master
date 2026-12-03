import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_back_navigation.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../data/booking_repository.dart';
import '../../domain/booking_details.dart';
import '../../providers/booking_flow_provider.dart';
import '../../services/invoice_service.dart';
import '../../cab_booking_constants.dart';
import '../fare_format.dart';
import '../cancel_ride_actions.dart';
import '../ride_help_actions.dart';
import '../trip_status_helpers.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Shared helpers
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

String _shortName(String? location) {
  if (location == null || location.isEmpty) return 'Unknown destination';
  return location.split(',').first.trim();
}

// ─────────────────────────────────────────────────────────────────────────────
// Main screen
// ─────────────────────────────────────────────────────────────────────────────

class MyTripsScreen extends ConsumerStatefulWidget {
  const MyTripsScreen({super.key});

  @override
  ConsumerState<MyTripsScreen> createState() => _MyTripsScreenState();
}

class _MyTripsScreenState extends ConsumerState<MyTripsScreen> {
  String _filter = TripFilters.all;
  static const _filters = TripFilters.values;

  List<BookingDetails> _apply(List<BookingDetails> all) => tripsForFilter(all, _filter);

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AppBackScope(
      child: Scaffold(
        backgroundColor: palette.background,
        body: SafeArea(
          bottom: false,
          child: FutureBuilder<String?>(
            future: ref.read(secureStorageProvider).getUserId(),
            builder: (context, userSnap) {
              if (userSnap.connectionState != ConnectionState.done) {
                return _Shell(palette: palette, filter: _filter, filters: _filters, onFilter: _setFilter, content: const AppLoadingState(label: 'Loading…'));
              }
              final userId = userSnap.data;
              if (userId == null || userId.isEmpty) {
                return _Shell(
                  palette: palette, filter: _filter, filters: _filters, onFilter: _setFilter,
                  content: const _EmptyState(icon: Icons.person_outline_rounded, title: 'Not signed in', subtitle: 'Sign in to view your trips'),
                );
              }
              return FutureBuilder<BookingList>(
                future: ref.read(bookingRepositoryProvider).fetchUserBookings(userId),
                builder: (context, snap) {
                  if (snap.connectionState != ConnectionState.done) {
                    return _Shell(palette: palette, filter: _filter, filters: _filters, onFilter: _setFilter, content: const AppLoadingState(label: 'Loading your trips…'));
                  }
                  final data = snap.data ?? const BookingList(activeBookings: [], tripHistory: []);
                  final all = [...data.activeBookings, ...data.tripHistory];
                  final filtered = _apply(all);
                  return _Shell(
                    palette: palette,
                    filter: _filter,
                    filters: _filters,
                    onFilter: _setFilter,
                    content: filtered.isEmpty
                        ? _EmptyState(
                            icon: Icons.route_outlined,
                            title: _filter == TripFilters.all ? 'No trips yet' : 'No ${_filter.toLowerCase()} trips',
                            subtitle: 'Your rides will appear here once you complete a booking',
                            actionLabel: 'Book your first ride',
                            onAction: () => context.push('/book-ride'),
                          )
                        : _TripList(trips: filtered, userId: userId),
                  );
                },
              );
            },
          ),
        ),
        floatingActionButton: FloatingActionButton.extended(
          onPressed: () => context.push('/book-ride'),
          backgroundColor: AppColors.primary,
          icon: Icon(Icons.add_rounded, color: AppColors.white),
          label: Text('Book a Ride', style: TextStyle(color: AppColors.white, fontWeight: FontWeight.w800)),
        ),
      ),
    );
  }

  void _setFilter(String f) => setState(() => _filter = f);
}

// ─────────────────────────────────────────────────────────────────────────────
// Shell (header + filter chips + content slot)
// ─────────────────────────────────────────────────────────────────────────────

class _Shell extends StatelessWidget {
  const _Shell({
    required this.palette,
    required this.filter,
    required this.filters,
    required this.onFilter,
    required this.content,
  });

  final AppPalette palette;
  final String filter;
  final List<String> filters;
  final ValueChanged<String> onFilter;
  final Widget content;

  @override
  Widget build(BuildContext context) {
    return Column(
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
                      onPressed: () => context.go('/home'),
                      color: palette.textPrimary,
                    ),
                    const SizedBox(width: 2),
                    Text(
                      'Ride History',
                      style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: palette.textPrimary),
                    ),
                  ],
                ),
              ),
              // Filter chips
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.fromLTRB(16, 10, 16, 14),
                child: Row(
                  children: filters.map((f) {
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
                              color: selected ? Colors.white : palette.textSecondary,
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
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Trip list
// ─────────────────────────────────────────────────────────────────────────────

class _TripList extends StatelessWidget {
  const _TripList({required this.trips, required this.userId});

  final List<BookingDetails> trips;
  final String userId;

  @override
  Widget build(BuildContext context) {
    return RefreshIndicator(
      onRefresh: () async {},
      child: ListView.builder(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: EdgeInsets.only(bottom: MediaQuery.paddingOf(context).bottom + 88),
        itemCount: trips.length + 1,
        itemBuilder: (context, index) {
          if (index == trips.length) return const _OlderTripsFooter();
          final b = trips[index];
          return Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              _TripListItem(booking: b, userId: userId),
              Divider(
                height: 1,
                thickness: 1,
                indent: 74,
                color: const Color(0xFFEEF0F4),
              ),
            ],
          );
        },
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Flat list item (Rapido style)
// ─────────────────────────────────────────────────────────────────────────────

class _TripListItem extends StatelessWidget {
  const _TripListItem({required this.booking, required this.userId});

  final BookingDetails booking;
  final String userId;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final sc = tripStatusColor(booking.status);
    final amount = (booking.totalAmount ?? booking.fareAmount)?.value;

    return InkWell(
      onTap: () => Navigator.of(context).push(MaterialPageRoute(
        builder: (_) => _TripDetailScreen(booking: booking, userId: userId),
      )),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        child: Row(
          children: [
            // Vehicle icon box
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: palette.background,
                borderRadius: BorderRadius.circular(10),
                border: Border.all(color: palette.border),
              ),
              child: Icon(_vehicleIcon(booking.vehicleType), size: 22, color: palette.textSecondary),
            ),
            const SizedBox(width: 14),
            // Text column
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
                    _fmtDate(booking.createdAt ?? booking.scheduledAt),
                    style: TextStyle(fontSize: 12, color: palette.textMuted),
                  ),
                  const SizedBox(height: 3),
                  Row(
                    children: [
                      if (amount != null) ...[
                        Text(
                          '₹${amount.toStringAsFixed(0)}',
                          style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: palette.textSecondary),
                        ),
                        Text('  •  ', style: TextStyle(fontSize: 12, color: palette.textMuted)),
                      ],
                      Text(
                        tripStatusLabel(booking.status),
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
// "Older trips" footer
// ─────────────────────────────────────────────────────────────────────────────

class _OlderTripsFooter extends StatelessWidget {
  const _OlderTripsFooter();

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Column(
      children: [
        Divider(height: 1, color: palette.border),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 20, 16, 20),
          child: Row(
            children: [
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(color: palette.border, shape: BoxShape.circle),
                child: Icon(Icons.help_outline_rounded, size: 18, color: palette.textMuted),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Text(
                  'Looking for rides older than 90 days?',
                  style: TextStyle(fontSize: 13, color: palette.textSecondary),
                ),
              ),
              TextButton(
                onPressed: () {},
                child: Text(
                  'Request Ride History',
                  style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: palette.primary),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Trip detail screen
// ─────────────────────────────────────────────────────────────────────────────

class _TripDetailScreen extends ConsumerStatefulWidget {
  const _TripDetailScreen({required this.booking, required this.userId});

  final BookingDetails booking;
  final String userId;

  @override
  ConsumerState<_TripDetailScreen> createState() => _TripDetailScreenState();
}

class _TripDetailScreenState extends ConsumerState<_TripDetailScreen> {
  bool _addressExpanded = true;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final b = widget.booking;

    return Scaffold(
      backgroundColor: const Color(0xFFF0F4F8),
      appBar: AppBar(
        title: const Text('Details'),
        centerTitle: false,
        elevation: 0,
        backgroundColor: Colors.white,
        foregroundColor: const Color(0xFF172033),
        surfaceTintColor: Colors.transparent,
        // Theme's titleTextStyle and iconTheme have onPrimary (white) colour;
        // override explicitly so text and back-arrow are visible on white background.
        titleTextStyle: const TextStyle(
          color: Color(0xFF172033),
          fontWeight: FontWeight.w700,
          fontSize: 18,
        ),
        iconTheme: const IconThemeData(color: Color(0xFF172033)),
      ),
      body: ListView(
        padding: EdgeInsets.fromLTRB(16, 16, 16, 24 + MediaQuery.paddingOf(context).bottom),
        children: [
          // Active ride: track + cancel at the top
          if (b.isActive) ...[
            _ActiveBanner(booking: b, userId: widget.userId),
            const SizedBox(height: 12),
          ],

          // OTP chip for active rides
          if (b.otp != null && b.isActive) ...[
            _OtpBanner(otp: b.otp!),
            const SizedBox(height: 12),
          ],

          // Main info card
          _InfoCard(
            booking: b,
            addressExpanded: _addressExpanded,
            onToggleAddress: () => setState(() => _addressExpanded = !_addressExpanded),
          ),

          const SizedBox(height: 12),

          // Need help with this ride (9.10): the ticket form about this ride.
          NeedHelpWithRideButton(rideId: b.rideId),

          const SizedBox(height: 20),

          // Summary section label
          Row(
            children: [
              Icon(Icons.receipt_long_rounded, size: 15, color: palette.textMuted),
              const SizedBox(width: 6),
              Text(
                'RIDE SUMMARY',
                style: TextStyle(fontSize: 11, fontWeight: FontWeight.w800, color: palette.textMuted, letterSpacing: 0.9),
              ),
            ],
          ),
          const SizedBox(height: 10),

          // Fare summary card
          _SummaryCard(booking: b),

          // Book again (completed)
          if (b.isCompleted) ...[
            const SizedBox(height: 12),
            _BookAgainButton(booking: b),
          ],

          const SizedBox(height: 24),
          Text(
            'BEST RIDE serves as a facilitator between you and independent drivers. '
            'The fare displayed is an estimate; the final fare is subject to mutual agreement.',
            style: TextStyle(fontSize: 10, color: palette.textMuted, height: 1.6),
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Info card (vehicle + address)
// ─────────────────────────────────────────────────────────────────────────────

class _InfoCard extends StatelessWidget {
  const _InfoCard({required this.booking, required this.addressExpanded, required this.onToggleAddress});

  final BookingDetails booking;
  final bool addressExpanded;
  final VoidCallback onToggleAddress;

  @override
  Widget build(BuildContext context) {
    final sc = tripStatusColor(booking.status);
    final amount = (booking.totalAmount ?? booking.fareAmount)?.value;
    final b = booking;

    return Container(
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(16)),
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
                        style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800, color: Color(0xFF172033)),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        _fmtDate(b.createdAt ?? b.scheduledAt),
                        style: const TextStyle(fontSize: 12, color: Color(0xFF7C8999)),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          if (amount != null) ...[
                            Text(
                              '₹${amount.toStringAsFixed(0)}',
                              style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w900, color: Color(0xFF172033)),
                            ),
                            const SizedBox(width: 4),
                            const Text('(est)', style: TextStyle(fontSize: 11, color: Color(0xFF7C8999))),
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
                                if (b.isCompleted) Icon(Icons.check_rounded, size: 12, color: sc),
                                if (b.isCompleted) const SizedBox(width: 3),
                                Text(
                                  tripStatusLabel(b.status),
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
                  decoration: BoxDecoration(
                    color: const Color(0xFFF0F4F8),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Icon(_vehicleIcon(b.vehicleType), size: 28, color: const Color(0xFF526174)),
                ),
              ],
            ),
          ),

          // Address section header (toggle)
          const Divider(height: 1),
          InkWell(
            onTap: onToggleAddress,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
              child: Row(
                children: [
                  const Text('Address details', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: Color(0xFF172033))),
                  const Spacer(),
                  Icon(
                    addressExpanded ? Icons.keyboard_arrow_up_rounded : Icons.keyboard_arrow_down_rounded,
                    color: const Color(0xFF7C8999),
                  ),
                ],
              ),
            ),
          ),

          // Address body
          if (addressExpanded)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 18),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  _RideIdChip(rideId: b.rideId),
                  const SizedBox(height: 14),
                  _AddressTimeline(booking: b),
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
    return GestureDetector(
      onTap: () => _copy(context),
      child: Row(
        children: [
          const Text('Ride ID  ', style: TextStyle(fontSize: 11, color: Color(0xFF7C8999))),
          Text(
            '#$rideId',
            style: const TextStyle(fontSize: 11, color: Color(0xFF526174), fontWeight: FontWeight.w700),
          ),
          const SizedBox(width: 6),
          const Icon(Icons.copy_rounded, size: 12, color: Color(0xFF7C8999)),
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
    final hasDistance = (booking.distanceKm ?? 0) > 0;

    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        // Timeline dots + connector
        Padding(
          padding: const EdgeInsets.only(top: 2),
          child: Column(
            children: [
              Container(
                width: 11, height: 11,
                decoration: const BoxDecoration(color: Color(0xFF0A7A42), shape: BoxShape.circle),
              ),
              ...List.generate(7, (_) => Container(
                width: 1.5, height: 5,
                margin: const EdgeInsets.symmetric(vertical: 2),
                color: const Color(0xFFCBD5E1),
              )),
              Container(
                width: 11, height: 11,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  border: Border.all(color: const Color(0xFFD92D20), width: 2.5),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(width: 14),
        // Addresses
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                booking.pickupLocation ?? 'Pickup location',
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: Color(0xFF172033), height: 1.4),
              ),
              const SizedBox(height: 28),
              Text(
                booking.dropLocation ?? 'Drop location',
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: Color(0xFF172033), height: 1.4),
              ),
              if (hasDistance) ...[
                const SizedBox(height: 10),
                Text(
                  '${(booking.distanceKm ?? 0).toStringAsFixed(1)} kms (est)',
                  style: const TextStyle(fontSize: 12, color: Color(0xFF7C8999), fontWeight: FontWeight.w500),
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
    return GestureDetector(
      onTap: () => _copy(context),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
        decoration: BoxDecoration(
          color: AppColors.primary.withValues(alpha: 0.08),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(color: AppColors.primary.withValues(alpha: 0.2)),
        ),
        child: Row(
          children: [
            Icon(Icons.key_rounded, size: 18, color: AppColors.primary),
            const SizedBox(width: 10),
            Text('Ride OTP: ', style: TextStyle(fontSize: 14, color: AppColors.primary)),
            Text(otp, style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900, color: AppColors.primary, letterSpacing: 2)),
            const Spacer(),
            Icon(Icons.copy_rounded, size: 16, color: AppColors.primary),
          ],
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Fare summary card
// ─────────────────────────────────────────────────────────────────────────────

class _SummaryCard extends ConsumerStatefulWidget {
  const _SummaryCard({required this.booking});
  final BookingDetails booking;

  @override
  ConsumerState<_SummaryCard> createState() => _SummaryCardState();
}

class _SummaryCardState extends ConsumerState<_SummaryCard> {
  bool _invoiceLoading = false;

  Future<void> _downloadInvoice() async {
    if (_invoiceLoading) return;
    setState(() => _invoiceLoading = true);
    try {
      final userId = await ref.read(secureStorageProvider).getUserId() ?? '';
      final invoice = await ref
          .read(bookingRepositoryProvider)
          .fetchInvoice(userId: userId, rideId: widget.booking.rideId);
      await InvoiceService.shareInvoice(invoice);
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Could not generate receipt: $e')));
    } finally {
      if (mounted) setState(() => _invoiceLoading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final b = widget.booking;
    final num fare = (b.fareAmount ?? b.totalAmount)?.value ?? 0;
    final num tip = b.tipAmount?.value ?? 0;
    final num total = b.totalAmount?.value ?? (fare + tip);

    return Container(
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(16)),
      child: Column(
        children: [
          // Fare row
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 12),
            child: Row(
              children: [
                const Text('Suggested Fare', style: TextStyle(fontSize: 14, color: Color(0xFF172033))),
                const Spacer(),
                Text('₹${fare.toStringAsFixed(0)}', style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: Color(0xFF172033))),
              ],
            ),
          ),
          if (b.hasLongPickupFee)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
              child: Row(
                children: [
                  const Text(ServiceAreaStrings.longPickupFeeLabel, style: TextStyle(fontSize: 14, color: Color(0xFF526174))),
                  const Spacer(),
                  Text(formatFare(b.longPickupFee!.value), style: const TextStyle(fontSize: 14, color: Color(0xFF526174))),
                ],
              ),
            ),
          if (b.hasWaitingCharge)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
              child: Row(
                children: [
                  Text(WaitingStrings.fareLineWithMinutes(b.waitingMinutes),
                      style: const TextStyle(fontSize: 14, color: Color(0xFF526174))),
                  const Spacer(),
                  Text(formatFare(b.waitingCharge!.value), style: const TextStyle(fontSize: 14, color: Color(0xFF526174))),
                ],
              ),
            ),
          if (tip > 0)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
              child: Row(
                children: [
                  const Text('Tip', style: TextStyle(fontSize: 14, color: Color(0xFF526174))),
                  const Spacer(),
                  Text('₹${tip.toStringAsFixed(0)}', style: const TextStyle(fontSize: 14, color: Color(0xFF526174))),
                ],
              ),
            ),
          // Dashed divider
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: _DashedLine(),
          ),
          // Total
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 14, 16, 0),
            child: Row(
              children: [
                const Text('Total Fare', style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: Color(0xFF172033))),
                const Spacer(),
                Text('₹${total.toStringAsFixed(0)}', style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w800, color: Color(0xFF172033))),
              ],
            ),
          ),
          // Invoice download (completed only)
          if (b.isCompleted) ...[
            const Divider(height: 28, indent: 16, endIndent: 16),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              child: GestureDetector(
                onTap: _invoiceLoading ? null : _downloadInvoice,
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    if (_invoiceLoading)
                      SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2, color: AppColors.primary))
                    else
                      Icon(Icons.email_outlined, size: 18, color: AppColors.primary),
                    const SizedBox(width: 8),
                    Text(
                      _invoiceLoading ? 'Generating…' : 'Download Invoice',
                      style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: AppColors.primary),
                    ),
                  ],
                ),
              ),
            ),
          ] else
            const SizedBox(height: 16),
        ],
      ),
    );
  }
}

class _DashedLine extends StatelessWidget {
  const _DashedLine();

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(builder: (_, constraints) {
      const dash = 6.0;
      const gap = 4.0;
      final n = (constraints.maxWidth / (dash + gap)).floor();
      return Row(
        children: List.generate(n, (_) => Container(
          width: dash, height: 1,
          margin: const EdgeInsets.only(right: gap),
          color: const Color(0xFFE2E8F0),
        )),
      );
    });
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Active ride actions (track + cancel)
// ─────────────────────────────────────────────────────────────────────────────

class _ActiveBanner extends ConsumerStatefulWidget {
  const _ActiveBanner({required this.booking, required this.userId});
  final BookingDetails booking;
  final String userId;

  @override
  ConsumerState<_ActiveBanner> createState() => _ActiveBannerState();
}

class _ActiveBannerState extends ConsumerState<_ActiveBanner> {
  bool _cancelling = false;

  void _track() {
    ref.read(bookingFlowProvider.notifier).restoreBooking(widget.booking);
    context.go('/ride-active');
  }

  Future<void> _cancel() async {
    if (_cancelling) return;
    setState(() => _cancelling = true);
    // Asks the reason first (9.8), then cancels and tells the outcome (with the fee, if any).
    final cancelled = await cancelRideWithReason(
      context,
      ref,
      rideId: widget.booking.rideId,
      status: widget.booking.status,
    );
    if (!mounted) return;
    setState(() => _cancelling = false);
    if (cancelled) Navigator.of(context).pop();
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(16)),
      child: Row(
        children: [
          Expanded(
            child: FilledButton.icon(
              onPressed: _track,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.primary,
                minimumSize: const Size.fromHeight(46),
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
              ),
              icon: const Icon(Icons.navigation_rounded, size: 16),
              label: const Text('Track Ride', style: TextStyle(fontWeight: FontWeight.w800)),
            ),
          ),
          const SizedBox(width: 10),
          OutlinedButton(
            onPressed: _cancelling || !canCustomerCancel(widget.booking.status) ? null : _cancel,
            style: OutlinedButton.styleFrom(
              foregroundColor: AppColors.error,
              side: BorderSide(color: AppColors.error),
              minimumSize: const Size(90, 46),
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
            ),
            child: Text(_cancelling ? '…' : 'Cancel', style: const TextStyle(fontWeight: FontWeight.w800)),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Book again (completed trips)
// ─────────────────────────────────────────────────────────────────────────────

class _BookAgainButton extends ConsumerStatefulWidget {
  const _BookAgainButton({required this.booking});
  final BookingDetails booking;

  @override
  ConsumerState<_BookAgainButton> createState() => _BookAgainButtonState();
}

class _BookAgainButtonState extends ConsumerState<_BookAgainButton> {
  bool _loading = false;

  Future<void> _bookAgain() async {
    if (_loading) return;
    setState(() => _loading = true);
    try {
      await ref.read(bookingFlowProvider.notifier).repeatBooking(widget.booking);
      if (mounted) context.push('/vehicle-select');
    } catch (_) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Unable to prepare this ride again')));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      child: FilledButton.icon(
        onPressed: _loading ? null : _bookAgain,
        style: FilledButton.styleFrom(
          backgroundColor: AppColors.primary,
          minimumSize: const Size.fromHeight(50),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        ),
        icon: _loading
            ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
            : const Icon(Icons.repeat_rounded, size: 18),
        label: Text(_loading ? 'Preparing…' : 'Book this route again', style: const TextStyle(fontWeight: FontWeight.w800)),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Empty state
// ─────────────────────────────────────────────────────────────────────────────

class _EmptyState extends StatelessWidget {
  const _EmptyState({
    required this.icon,
    required this.title,
    required this.subtitle,
    this.actionLabel,
    this.onAction,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    return AppEmptyState(
      icon: icon,
      title: title,
      subtitle: subtitle,
      actionLabel: actionLabel,
      onAction: onAction,
    );
  }
}
