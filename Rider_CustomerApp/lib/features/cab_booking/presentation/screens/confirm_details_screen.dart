import 'package:flutter/material.dart';
import '../../../wallet_credits/data/wallet_credits_repository.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/socket/socket_service.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/vehicle_asset.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../cab_booking_constants.dart';
import '../../domain/map_models.dart';
import '../../providers/booking_flow_provider.dart';
import '../widgets/service_area_widgets.dart';

// ignore_for_file: use_build_context_synchronously

class ConfirmDetailsScreen extends ConsumerStatefulWidget {
  const ConfirmDetailsScreen({super.key});

  @override
  ConsumerState<ConfirmDetailsScreen> createState() =>
      _ConfirmDetailsScreenState();
}

class _ConfirmDetailsScreenState extends ConsumerState<ConfirmDetailsScreen> {
  // Local copy of selected method shown in UI; synced to provider on request.
  String _selectedMethod = 'Cash';

  Future<void> _onConfirmTap() async {
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (userId == null || userId.isEmpty || !mounted) return;

    if (_selectedMethod == 'Wallet') {
      final flow = ref.read(bookingFlowProvider);
      final requiredAmount = flow.selectedTotal ?? flow.selectedFare ?? 0;
      try {
        final summary =
            await ref.read(walletCreditsRepositoryProvider).getSummary();
        final balance = summary.balance.doubleValue;
        if (balance < requiredAmount) {
          if (!mounted) return;
          final messenger = ScaffoldMessenger.of(context);
          messenger.clearSnackBars();
          messenger.showSnackBar(
            SnackBar(
              duration: const Duration(seconds: 10),
              content: Text(
                'Insufficient wallet balance. Required ₹${requiredAmount.toStringAsFixed(2)}, '
                'available ₹${balance.toStringAsFixed(2)}.',
              ),
            ),
          );
          return;
        }
      } catch (error) {
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Unable to verify wallet balance: $error')),
        );
        return;
      }
    }

    ref.read(bookingFlowProvider.notifier).setPaymentMethod(_selectedMethod);

    try {
      final rideId =
          await ref.read(bookingFlowProvider.notifier).requestRide(userId);
      // Rider_RideService publishes lifecycle events (driver-assigned,
      // started, completed, etc.) only to its own /topic/rides/{rideId} —
      // the old monolith socket's driver_assigned handler that used to open
      // this subscription never fires for rides created via this flow.
      ref.read(socketServiceProvider).subscribeToRideLifecycleEvents(rideId);
    } catch (_) {
      return;
    }

    if (mounted) context.go('/locate-driver');
  }

  @override
  Widget build(BuildContext context) {
    final flow = ref.watch(bookingFlowProvider);
    final fare = flow.selectedFare ?? 0;
    final total = flow.selectedTotal ?? fare;

    void onBack() {
      if (context.canPop())
        context.pop();
      else
        context.go('/vehicle-select');
    }

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) onBack();
      },
      child: Scaffold(
        backgroundColor: context.palette.background,
        body: Column(
          children: [
            AppScreenHeader(
              title: 'Confirm Details',
              subtitle: 'Review your ride before booking',
              onBack: onBack,
            ),
            Expanded(
              child: ListView(
                keyboardDismissBehavior:
                    ScrollViewKeyboardDismissBehavior.onDrag,
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(20, 16, 20, 32),
                children: [
                  _RideCard(
                    vehicle: flow.vehicleType ?? 'Cab',
                    pickup: flow.pickup?.label ?? 'Pickup',
                    drop: flow.drop?.label ?? 'Destination',
                    distance: flow.route?.distanceKm,
                    duration: flow.route?.durationMinutes,
                  ),
                  if ((flow.vehicleType ?? '').toLowerCase().contains('bike') ||
                      (flow.vehicleType ?? '')
                          .toLowerCase()
                          .contains('motor')) ...[
                    const SizedBox(height: 12),
                    const _BikeHelmetBanner(),
                  ],
                  const SizedBox(height: 16),
                  const _ScheduleSection(),
                  const SizedBox(height: 16),
                  _TipSelector(
                    selectedTip: flow.tipAmount,
                    onSelected: (tip) =>
                        ref.read(bookingFlowProvider.notifier).selectTip(tip),
                  ),
                  const SizedBox(height: 16),
                  const _RidePreferencesSection(),
                  const SizedBox(height: 16),
                  const _NotesSection(),
                  const SizedBox(height: 16),
                  const _PromoCodeSection(),
                  const SizedBox(height: 16),
                  _PaymentMethodSelector(
                    selected: _selectedMethod,
                    onSelected: (m) => setState(() => _selectedMethod = m),
                  ),
                  if (flow.serviceAreaIssue != null) ...[
                    const SizedBox(height: 16),
                    ServiceAreaNotice(
                        issue: flow.serviceAreaIssue!,
                        serviceRequest: flow.areaServiceRequest),
                  ],
                  const SizedBox(height: 16),
                  _PaymentSummaryCard(
                    fare: fare,
                    tip: flow.tipAmount,
                    total: total,
                    method: _selectedMethod,
                    discountAmount: flow.discountAmount,
                    promoCode: flow.promoCode,
                    distanceKm: flow.route?.distanceKm,
                    breakdown: flow.selectedBreakdown,
                  ),
                  if (flow.error != null) ...[
                    const SizedBox(height: 12),
                    _ErrorBanner(message: flow.error!),
                  ],
                ],
              ),
            ),
          ],
        ),
        bottomNavigationBar: SafeArea(
          child: Container(
            padding: const EdgeInsets.fromLTRB(20, 12, 20, 12),
            decoration: BoxDecoration(
              color: context.palette.card,
              border: Border(
                top: BorderSide(color: context.palette.border),
              ),
              boxShadow: [
                BoxShadow(
                  color: AppColors.black.withValues(alpha: 0.05),
                  blurRadius: 18,
                  offset: const Offset(0, -4),
                ),
              ],
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                FilledButton(
                  onPressed: flow.isLoading || !flow.canBook
                      ? null
                      : _onConfirmTap,
                  child: flow.isLoading
                      ? const AnimatedCarLoader(
                          compact: true,
                          onPrimary: true,
                        )
                      : Text('Book ${flow.vehicleType ?? 'ride'}'),
                ),
                _PaymentTimingNote(method: _selectedMethod),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// IRCTC-style compact page header
// ─────────────────────────────────────────────────────────────────────────────

class _ConfirmDetailsHeader extends StatelessWidget {
  const _ConfirmDetailsHeader({required this.onBack});

  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    return Container(
      color: context.palette.card,
      child: SafeArea(
        bottom: false,
        child: Container(
          height: 68,
          padding: const EdgeInsets.symmetric(horizontal: 20),
          decoration: BoxDecoration(
            border: Border(
              bottom: BorderSide(color: context.palette.border),
            ),
          ),
          child: Stack(
            alignment: Alignment.center,
            children: [
              Align(
                alignment: Alignment.centerLeft,
                child: IconButton(
                  onPressed: onBack,
                  style: IconButton.styleFrom(
                    backgroundColor: context.palette.background,
                    side: BorderSide(color: context.palette.border),
                  ),
                  icon: Icon(Icons.arrow_back_rounded),
                  color: context.palette.textPrimary,
                  tooltip: 'Back',
                ),
              ),
              Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    'Confirm details',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'Review your ride before booking',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: context.palette.textSecondary,
                        ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

// ── Payment timing note ───────────────────────────────────────────────────

class _PaymentTimingNote extends StatelessWidget {
  const _PaymentTimingNote({required this.method});

  final String method;

  @override
  Widget build(BuildContext context) {
    if (method == 'Cash') return const SizedBox.shrink();
    final note = method == 'Wallet'
        ? 'Wallet balance will be deducted automatically at ride end.'
        : '$method payment will be collected after the ride completes.';
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        Icon(Icons.info_outline_rounded,
            size: 14, color: context.palette.textSecondary),
        const SizedBox(width: 6),
        Flexible(
          child: Text(
            note,
            style:
                TextStyle(fontSize: 12, color: context.palette.textSecondary),
            textAlign: TextAlign.center,
          ),
        ),
      ],
    );
  }
}

// ── Payment Method Selector ────────────────────────────────────────────────

class _PaymentMethodSelector extends StatelessWidget {
  const _PaymentMethodSelector(
      {required this.selected, required this.onSelected});

  final String selected;
  final ValueChanged<String> onSelected;

  static final _methods = [
    ('Cash', Icons.currency_rupee_rounded, 'Pay driver after the trip'),
    ('UPI', Icons.qr_code_rounded, UpiDirectPaymentStrings.methodSubtitle),
    (
      'Card',
      Icons.credit_card_rounded,
      'Debit / Credit card — charged at ride end'
    ),
    (
      'Wallet',
      Icons.account_balance_wallet_rounded,
      'Deducted from BEST RIDE wallet at ride end'
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Payment method',
            style: TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 15,
              color: palette.textPrimary,
            ),
          ),
          const SizedBox(height: 12),
          ..._methods.map((entry) {
            final (label, icon, sub) = entry;
            final isSelected = selected == label;
            return GestureDetector(
              onTap: () => onSelected(label),
              child: Container(
                margin: const EdgeInsets.only(bottom: 8),
                padding:
                    const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
                decoration: BoxDecoration(
                  color: isSelected
                      ? palette.primary.withValues(alpha: 0.08)
                      : AppColors.transparent,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(
                    color: isSelected ? palette.primary : palette.border,
                    width: isSelected ? 1.5 : 1,
                  ),
                ),
                child: Row(
                  children: [
                    Icon(icon,
                        color: isSelected
                            ? palette.primary
                            : palette.textSecondary,
                        size: 22),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(label,
                              style: TextStyle(
                                fontWeight: FontWeight.w800,
                                color: isSelected
                                    ? palette.primary
                                    : palette.textPrimary,
                              )),
                          Text(sub,
                              style: TextStyle(
                                  fontSize: 12, color: palette.textSecondary)),
                        ],
                      ),
                    ),
                    if (isSelected)
                      Icon(Icons.check_circle_rounded,
                          color: palette.primary, size: 20),
                  ],
                ),
              ),
            );
          }),
        ],
      ),
    );
  }
}

// ── Ride Card ─────────────────────────────────────────────────────────────

class _RideCard extends StatelessWidget {
  const _RideCard({
    required this.vehicle,
    required this.pickup,
    required this.drop,
    required this.distance,
    required this.duration,
  });

  final String vehicle;
  final String pickup;
  final String drop;
  final double? distance;
  final double? duration;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        boxShadow: [
          BoxShadow(
            color: AppColors.black.withValues(alpha: 0.035),
            blurRadius: 14,
            offset: const Offset(0, 5),
          ),
        ],
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          Row(
            children: [
              Hero(
                tag: 'vehicle-$vehicle',
                child: VehicleAsset(
                  vehicleType: vehicle,
                  width: 82,
                  height: 62,
                  borderRadius: BorderRadius.circular(16),
                ),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(vehicle,
                        style: TextStyle(
                          fontWeight: FontWeight.w700,
                          fontSize: 15,
                          color: palette.textPrimary,
                        )),
                    const SizedBox(height: 3),
                    Text(
                      distance == null
                          ? 'Ride estimate'
                          : '${distance!.toStringAsFixed(1)} km · ${duration?.toStringAsFixed(0) ?? '-'} min',
                      style: TextStyle(
                        fontSize: 12,
                        color: palette.textSecondary,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 18),
          _RouteLine(color: AppColors.success, title: pickup),
          Container(
              margin: const EdgeInsets.only(left: 5),
              width: 2,
              height: 18,
              color: palette.border),
          _RouteLine(color: AppColors.error, title: drop),
        ],
      ),
    );
  }
}

class _RouteLine extends StatelessWidget {
  const _RouteLine({required this.color, required this.title});

  final Color color;
  final String title;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Container(
            width: 12,
            height: 12,
            decoration: BoxDecoration(color: color, shape: BoxShape.circle)),
        const SizedBox(width: 12),
        Expanded(
          child: Text(title,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                fontSize: 13,
                color: context.palette.textPrimary,
                fontWeight: FontWeight.w700,
              )),
        ),
      ],
    );
  }
}

// ── Tip Selector ──────────────────────────────────────────────────────────

class _TipSelector extends StatelessWidget {
  const _TipSelector({required this.selectedTip, required this.onSelected});

  final double selectedTip;
  final ValueChanged<double> onSelected;

  static const _tips = [0.0, 20.0, 50.0, 100.0];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Add a tip',
              style: TextStyle(
                fontWeight: FontWeight.w700,
                fontSize: 15,
                color: palette.textPrimary,
              )),
          const SizedBox(height: 4),
          Text('Tips can help nearby drivers accept faster.',
              style: TextStyle(
                fontSize: 12,
                color: palette.textSecondary,
                fontWeight: FontWeight.w600,
              )),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final tip in _tips)
                ChoiceChip(
                  selected: selectedTip == tip,
                  label:
                      Text(tip == 0 ? 'No tip' : '₹${tip.toStringAsFixed(0)}'),
                  onSelected: (_) => onSelected(tip),
                  selectedColor: palette.primary,
                  labelStyle: TextStyle(
                    color: selectedTip == tip
                        ? AppColors.white
                        : palette.textPrimary,
                    fontWeight: FontWeight.w800,
                  ),
                  shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(12)),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

// ── Schedule Section ──────────────────────────────────────────────────────

class _ScheduleSection extends ConsumerWidget {
  const _ScheduleSection();

  Future<void> _pickDateTime(BuildContext context, WidgetRef ref) async {
    final now = DateTime.now();
    final date = await showDatePicker(
      context: context,
      initialDate: now.add(const Duration(hours: 1)),
      firstDate: now,
      lastDate: now.add(const Duration(days: 30)),
    );
    if (date == null || !context.mounted) return;

    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(now.add(const Duration(hours: 1))),
    );
    if (time == null) return;

    final scheduled = DateTime(
      date.year,
      date.month,
      date.day,
      time.hour,
      time.minute,
    );
    if (scheduled.isAfter(now)) {
      ref.read(bookingFlowProvider.notifier).setScheduledTime(scheduled);
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final scheduled = ref.watch(bookingFlowProvider).scheduledTime;
    final isScheduled = scheduled != null;

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Ride time',
            style: TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 15,
              color: palette.textPrimary,
            ),
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: _TimeChip(
                  label: 'Ride now',
                  icon: Icons.flash_on_rounded,
                  selected: !isScheduled,
                  onTap: () => ref
                      .read(bookingFlowProvider.notifier)
                      .setScheduledTime(null),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _TimeChip(
                  label: 'Schedule',
                  icon: Icons.schedule_rounded,
                  selected: isScheduled,
                  onTap: () => _pickDateTime(context, ref),
                ),
              ),
            ],
          ),
          if (isScheduled) ...[
            const SizedBox(height: 12),
            GestureDetector(
              onTap: () => _pickDateTime(context, ref),
              child: Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                decoration: BoxDecoration(
                  color: palette.primary.withValues(alpha: 0.07),
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(
                      color: palette.primary.withValues(alpha: 0.25)),
                ),
                child: Row(
                  children: [
                    Icon(Icons.event_rounded, color: palette.primary, size: 18),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        formatInZone(scheduled, 'EEE, dd MMM · hh:mm a'),
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          color: palette.primary,
                          fontSize: 13,
                        ),
                      ),
                    ),
                    Icon(Icons.edit_rounded, color: palette.primary, size: 15),
                  ],
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _TimeChip extends StatelessWidget {
  const _TimeChip({
    required this.label,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(vertical: 10),
        decoration: BoxDecoration(
          color: selected
              ? palette.primary.withValues(alpha: 0.10)
              : AppColors.transparent,
          borderRadius: BorderRadius.circular(12),
          border: Border.all(
            color: selected ? palette.primary : palette.border,
            width: selected ? 1.5 : 1,
          ),
        ),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Icon(icon,
                size: 16,
                color: selected ? palette.primary : palette.textSecondary),
            const SizedBox(width: 6),
            Text(
              label,
              style: TextStyle(
                fontWeight: FontWeight.w800,
                fontSize: 13,
                color: selected ? palette.primary : palette.textPrimary,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

// ── Promo Code Section ─────────────────────────────────────────────────────

class _PromoCodeSection extends ConsumerStatefulWidget {
  const _PromoCodeSection();

  @override
  ConsumerState<_PromoCodeSection> createState() => _PromoCodeSectionState();
}

class _PromoCodeSectionState extends ConsumerState<_PromoCodeSection> {
  final _controller = TextEditingController();
  bool _loading = false;
  String? _localError;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _apply() async {
    final code = _controller.text.trim();
    if (code.isEmpty) return;

    final userId = await ref.read(secureStorageProvider).getUserId() ?? '';
    if (!mounted) return;

    setState(() {
      _loading = true;
      _localError = null;
    });

    final error = await ref
        .read(bookingFlowProvider.notifier)
        .applyPromo(code: code, userId: userId);

    if (!mounted) return;
    setState(() {
      _loading = false;
      _localError = error;
    });
    if (error == null) _controller.clear();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final flow = ref.watch(bookingFlowProvider);
    final applied = flow.promoCode != null;

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Promo code',
              style: TextStyle(
                fontWeight: FontWeight.w700,
                fontSize: 15,
                color: palette.textPrimary,
              )),
          const SizedBox(height: 12),
          if (applied) ...[
            // Applied chip row
            Row(
              children: [
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                  decoration: BoxDecoration(
                    color: AppColors.success.withValues(alpha: 0.10),
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(
                        color: AppColors.success.withValues(alpha: 0.40)),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(Icons.local_offer_rounded,
                          color: AppColors.success, size: 16),
                      const SizedBox(width: 6),
                      Text(flow.promoCode!,
                          style: TextStyle(
                            fontWeight: FontWeight.w800,
                            color: AppColors.success,
                          )),
                    ],
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    flow.promoMessage ?? '',
                    style: TextStyle(fontSize: 12, color: AppColors.success),
                  ),
                ),
                IconButton(
                  onPressed: () =>
                      ref.read(bookingFlowProvider.notifier).removePromo(),
                  icon: Icon(Icons.close_rounded, size: 18),
                  color: palette.textSecondary,
                  padding: EdgeInsets.zero,
                  constraints: const BoxConstraints(),
                ),
              ],
            ),
          ] else ...[
            // Input row
            Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _controller,
                    textCapitalization: TextCapitalization.characters,
                    decoration: InputDecoration(
                      hintText: 'Enter promo code',
                      hintStyle:
                          TextStyle(color: palette.textMuted, fontSize: 14),
                      contentPadding: const EdgeInsets.symmetric(
                          horizontal: 14, vertical: 12),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(28),
                        borderSide: BorderSide(color: palette.border),
                      ),
                      enabledBorder: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(28),
                        borderSide: BorderSide(color: palette.border),
                      ),
                      focusedBorder: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(28),
                        borderSide:
                            BorderSide(color: palette.primary, width: 1.5),
                      ),
                      isDense: true,
                    ),
                    onSubmitted: (_) => _apply(),
                  ),
                ),
                const SizedBox(width: 10),
                FilledButton(
                  onPressed: _loading ? null : _apply,
                  style: FilledButton.styleFrom(
                    backgroundColor: palette.secondary,
                    minimumSize: const Size(72, 44),
                    shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12)),
                  ),
                  child: _loading
                      ? const SizedBox(
                          width: 18,
                          height: 18,
                          child: CircularProgressIndicator(
                              strokeWidth: 2, color: AppColors.white),
                        )
                      : Text('Apply',
                          style: TextStyle(fontWeight: FontWeight.w800)),
                ),
              ],
            ),
            if (_localError != null) ...[
              const SizedBox(height: 8),
              Text(_localError!,
                  style: TextStyle(
                      color: AppColors.error,
                      fontSize: 12,
                      fontWeight: FontWeight.w600)),
            ],
          ],
        ],
      ),
    );
  }
}

// ── Payment Summary Card ──────────────────────────────────────────────────

class _PaymentSummaryCard extends StatelessWidget {
  const _PaymentSummaryCard({
    required this.fare,
    required this.tip,
    required this.total,
    required this.method,
    this.discountAmount = 0,
    this.promoCode,
    this.distanceKm,
    this.breakdown,
  });

  final double fare;
  final double tip;
  final double total;
  final String method;
  final double discountAmount;
  final String? promoCode;
  final double? distanceKm;
  final FareBreakdown? breakdown;

  IconData get _icon => switch (method) {
        'UPI' => Icons.qr_code_rounded,
        'Card' => Icons.credit_card_rounded,
        'Wallet' => Icons.account_balance_wallet_rounded,
        _ => Icons.currency_rupee_rounded,
      };

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final bd = breakdown;

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        children: [
          if (bd != null) ...[
            // ── detailed breakdown ──────────────────────────────────
            _AmountLine(
              label: 'Base fare',
              value: '₹${bd.baseFare.value.toStringAsFixed(0)}',
            ),
            const SizedBox(height: 8),
            _AmountLine(
              label:
                  '${bd.distanceKm.toStringAsFixed(1)} km × ₹${bd.perKmRate.toStringAsFixed(1)}/km',
              value: '₹${bd.distanceCharge.value.toStringAsFixed(0)}',
            ),
            if (bd.hasSurge) ...[
              const SizedBox(height: 8),
              _AmountLine(
                label: 'Surge (${bd.surgeMultiplier.toStringAsFixed(1)}×)',
                value:
                    '₹${((bd.baseFare.value + bd.distanceCharge.value) * (bd.surgeMultiplier - 1)).toStringAsFixed(0)}',
                valueColor: AppColors.uiFFFF6B00,
                labelColor: AppColors.uiFFFF6B00,
              ),
            ],
            // Zone / outside-area fees (not surged) and long-pickup notice.
            FareAreaChargeLines(area: bd.area),
          ] else ...[
            // ── fallback single line ────────────────────────────────
            _AmountLine(
              label: 'Ride fare',
              value: '₹${fare.toStringAsFixed(0)}',
            ),
            if (distanceKm != null && distanceKm! > 0) ...[
              const SizedBox(height: 4),
              Padding(
                padding: const EdgeInsets.only(left: 2),
                child: Text(
                  '${distanceKm!.toStringAsFixed(1)} km · ₹${(fare / distanceKm!).toStringAsFixed(1)}/km · incl. taxes & fees',
                  style: TextStyle(
                    fontSize: 11,
                    color: palette.textMuted,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ),
            ],
          ],
          const SizedBox(height: 10),
          _AmountLine(
            label: 'Driver tip',
            value: '₹${tip.toStringAsFixed(0)}',
          ),
          if (discountAmount > 0) ...[
            const SizedBox(height: 10),
            _AmountLine(
              label: 'Promo (${promoCode ?? ''})',
              value: '- ₹${discountAmount.toStringAsFixed(0)}',
              valueColor: AppColors.success,
            ),
          ],
          Divider(height: 24, color: palette.border),
          Row(
            children: [
              Icon(_icon, color: palette.textPrimary),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  method == 'Cash'
                      ? 'Cash payment'
                      : '$method — charged at ride end',
                  style: TextStyle(
                      fontWeight: FontWeight.w700, color: palette.textPrimary),
                ),
              ),
              Text(
                '₹${total.toStringAsFixed(0)}',
                style: TextStyle(
                  fontSize: 20,
                  color: palette.textPrimary,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _AmountLine extends StatelessWidget {
  const _AmountLine({
    required this.label,
    required this.value,
    this.valueColor,
    this.labelColor,
  });

  final String label;
  final String value;
  final Color? valueColor;
  final Color? labelColor;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: Text(label,
              style: TextStyle(
                fontSize: 13,
                color: labelColor ?? context.palette.textSecondary,
                fontWeight: FontWeight.w600,
              )),
        ),
        Text(value,
            style: TextStyle(
              fontWeight: FontWeight.w800,
              color: valueColor ?? context.palette.textPrimary,
            )),
      ],
    );
  }
}

// ── Error Banner ──────────────────────────────────────────────────────────

class _ErrorBanner extends StatelessWidget {
  const _ErrorBanner({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppColors.error.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        children: [
          Icon(Icons.error_outline_rounded, color: AppColors.error),
          const SizedBox(width: 10),
          Expanded(
            child: Text(message,
                style: TextStyle(
                    color: AppColors.error, fontWeight: FontWeight.w700)),
          ),
        ],
      ),
    );
  }
}

// ── Bike Helmet Safety Banner ─────────────────────────────────────────────

class _BikeHelmetBanner extends StatelessWidget {
  const _BikeHelmetBanner();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        color: AppColors.uiFFFFF3E0,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: AppColors.uiFFFFB74D),
      ),
      child: const Row(
        children: [
          Text('⛑️', style: TextStyle(fontSize: 20)),
          SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Helmet is mandatory',
                  style: TextStyle(
                    fontWeight: FontWeight.w800,
                    fontSize: 13,
                    color: AppColors.uiFFE65100,
                  ),
                ),
                Text(
                  'For your safety, please wear a helmet during the ride.',
                  style: TextStyle(
                    fontSize: 12,
                    color: AppColors.uiFFBF360C,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

// ── Ride Preferences Section ──────────────────────────────────────────────

class _RidePreferencesSection extends ConsumerWidget {
  const _RidePreferencesSection();

  static const _options = [
    'AC',
    'Quiet ride',
    'Luggage help',
    'Pet friendly',
    'No smoking'
  ];

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final palette = context.palette;
    final selected = ref.watch(bookingFlowProvider).ridePreferences;

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Ride preferences',
            style: TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 15,
              color: palette.textPrimary,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Optional — let the driver know your preferences.',
            style: TextStyle(fontSize: 12, color: palette.textSecondary),
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: _options.map((pref) {
              final isSelected = selected.contains(pref);
              return FilterChip(
                label: Text(pref),
                selected: isSelected,
                onSelected: (_) => ref
                    .read(bookingFlowProvider.notifier)
                    .toggleRidePreference(pref),
                selectedColor: palette.primary.withValues(alpha: 0.15),
                checkmarkColor: palette.primary,
                labelStyle: TextStyle(
                  color: isSelected ? palette.primary : palette.textSecondary,
                  fontWeight: FontWeight.w700,
                  fontSize: 12,
                ),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(10),
                  side: BorderSide(
                    color: isSelected ? palette.primary : palette.border,
                    width: isSelected ? 1.5 : 1,
                  ),
                ),
                backgroundColor: AppColors.transparent,
                showCheckmark: isSelected,
                padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 0),
              );
            }).toList(),
          ),
        ],
      ),
    );
  }
}

// ── Notes to Driver Section ───────────────────────────────────────────────

class _NotesSection extends ConsumerStatefulWidget {
  const _NotesSection();

  @override
  ConsumerState<_NotesSection> createState() => _NotesSectionState();
}

class _NotesSectionState extends ConsumerState<_NotesSection> {
  late final TextEditingController _controller;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(
      text: ref.read(bookingFlowProvider).notes ?? '',
    );
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Note to driver',
            style: TextStyle(
              fontWeight: FontWeight.w700,
              fontSize: 15,
              color: palette.textPrimary,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Optional — gate code, landmark, special instructions.',
            style: TextStyle(fontSize: 12, color: palette.textSecondary),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _controller,
            maxLines: 2,
            maxLength: 160,
            onChanged: (v) =>
                ref.read(bookingFlowProvider.notifier).setNotes(v),
            decoration: InputDecoration(
              hintText: 'e.g. Ring bell twice, green gate on left…',
              hintStyle: TextStyle(color: palette.textMuted, fontSize: 13),
              counterStyle: TextStyle(color: palette.textMuted, fontSize: 11),
              contentPadding:
                  const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(28),
                borderSide: BorderSide(color: palette.border),
              ),
              enabledBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(28),
                borderSide: BorderSide(color: palette.border),
              ),
              focusedBorder: OutlineInputBorder(
                borderRadius: BorderRadius.circular(28),
                borderSide: BorderSide(color: palette.primary, width: 1.5),
              ),
              isDense: true,
            ),
          ),
        ],
      ),
    );
  }
}
