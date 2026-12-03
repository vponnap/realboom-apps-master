import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/app_providers.dart';
import '../../../core/network/order_updates_service.dart';
import '../../../core/network/providers.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';
import 'package:url_launcher/url_launcher.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../profile/presentation/support_screen.dart';

class OrderDetailScreen extends ConsumerStatefulWidget {
  const OrderDetailScreen({required this.orderId, super.key});
  final String orderId;

  @override
  ConsumerState<OrderDetailScreen> createState() => _OrderDetailScreenState();
}

class _OrderDetailScreenState extends ConsumerState<OrderDetailScreen> {
  Map<String, dynamic>? order;
  Map<String, dynamic>? delivery;
  Timer? timer;
  OrderUpdateSubscription? updates;
  StreamSubscription<Map<String, dynamic>>? updateListener;
  String? error;

  @override
  void initState() {
    super.initState();
    load();
    connectUpdates();
    timer = Timer.periodic(
      const Duration(seconds: 5),
      (_) => load(silent: true),
    );
  }

  @override
  void dispose() {
    timer?.cancel();
    updateListener?.cancel();
    updates?.dispose();
    super.dispose();
  }

  Future<void> connectUpdates() async {
    try {
      final subscription = await ref
          .read(orderUpdatesProvider)
          .subscribe(widget.orderId);
      updates = subscription;
      updateListener = subscription.updates.listen((event) {
        if (!mounted) return;
        if (event['eventType'] == 'DRIVER_LOCATION') {
          setState(() {
            delivery = {...?delivery, ...event};
            error = null;
          });
          return;
        }
        setState(() {
          order = {...?order, ...event};
          error = null;
        });
        load(silent: true);
      });
    } catch (_) {
      // Periodic REST refresh remains the fallback when WebSocket is unavailable.
    }
  }

  Future<void> load({bool silent = false}) async {
    try {
      final value = await ref.read(appRepositoryProvider).order(widget.orderId);
      Map<String, dynamic>? tracking;
      try {
        tracking = await ref
            .read(appRepositoryProvider)
            .delivery(widget.orderId);
      } catch (_) {}
      if (mounted)
        setState(() {
          order = value;
          delivery = tracking;
          error = null;
        });
    } catch (exception) {
      if (!silent && mounted) setState(() => error = '$exception');
    }
  }

  Future<void> cancel() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder:
          (dialog) => AlertDialog(
            icon: const Icon(Icons.cancel, color: AppColors.error, size: 48),
            title: const Text('Cancel Order'),
            content: const Text(
              'Are you sure you want to cancel this order? This action cannot be undone.',
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(dialog, false),
                child: const Text('Go Back'),
              ),
              FilledButton(
                style: FilledButton.styleFrom(backgroundColor: AppColors.error),
                onPressed: () => Navigator.pop(dialog, true),
                child: const Text('Cancel Order'),
              ),
            ],
          ),
    );
    if (confirmed != true) return;
    try {
      await ref.read(appRepositoryProvider).cancelOrder(widget.orderId);
      ref.invalidate(ordersProvider);
      await load();
    } catch (e) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$e')));
    }
  }

  Future<void> refund() async {
    await ref.read(appRepositoryProvider).refundOrder(widget.orderId);
    await load();
  }

  Future<void> review() async {
    int rating = 5;
    final comment = TextEditingController();
    final submit = await showDialog<bool>(
      context: context,
      builder:
          (context) => StatefulBuilder(
            builder:
                (context, setDialogState) => AlertDialog(
                  title: const Text('Rate your order'),
                  content: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Row(
                        children: List.generate(
                          5,
                          (index) => IconButton(
                            onPressed:
                                () => setDialogState(() => rating = index + 1),
                            icon: Icon(
                              index < rating ? Icons.star : Icons.star_border,
                              color:
                                  index < rating
                                      ? AppColors.accent
                                      : AppColors.textMuted,
                            ),
                          ),
                        ),
                      ),
                      TextField(
                        controller: comment,
                        decoration: const InputDecoration(labelText: 'Review'),
                      ),
                    ],
                  ),
                  actions: [
                    TextButton(
                      onPressed: () => Navigator.pop(context, false),
                      child: const Text('Cancel'),
                    ),
                    FilledButton(
                      onPressed: () => Navigator.pop(context, true),
                      child: const Text('Submit'),
                    ),
                  ],
                ),
          ),
    );
    if (submit == true) {
      await ref
          .read(appRepositoryProvider)
          .submitReview(
            orderId: widget.orderId,
            rating: rating,
            comment: comment.text,
          );
    }
    comment.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (error != null)
      return Scaffold(
        appBar: AppBar(),
        body: AsyncErrorPanel(error!, retry: () => load()),
      );
    if (order == null)
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    final status = order!['orderStatus'].toString();
    final items = (order!['items'] as List? ?? []).cast<Map<String, dynamic>>();
    const steps = [
      'PLACED',
      'CONFIRMED',
      'PREPARING',
      'READY_FOR_PICKUP',
      'PICKED_UP',
      'OUT_FOR_DELIVERY',
      'DELIVERED',
    ];
    final current = steps.indexOf(status);
    return Scaffold(
      appBar: AppBar(
        title: Text(order!['orderNumber']?.toString() ?? 'Order details'),
      ),
      body: RefreshIndicator(
        onRefresh: load,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            if (delivery != null &&
                delivery!['latitude'] is num &&
                delivery!['longitude'] is num)
              SizedBox(
                height: 240,
                child: ClipRRect(
                  borderRadius: AppRadius.lgAll,
                  child: FlutterMap(
                    key: ValueKey(
                      '${delivery!['latitude']}:${delivery!['longitude']}',
                    ),
                    options: MapOptions(
                      initialCenter: LatLng(
                        (delivery!['latitude'] as num).toDouble(),
                        (delivery!['longitude'] as num).toDouble(),
                      ),
                      initialZoom: 15,
                    ),
                    children: [
                      TileLayer(
                        urlTemplate:
                            'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                        userAgentPackageName: 'com.fooddelivery.customer',
                      ),
                      MarkerLayer(
                        markers: [
                          Marker(
                            point: LatLng(
                              (delivery!['latitude'] as num).toDouble(),
                              (delivery!['longitude'] as num).toDouble(),
                            ),
                            child: const Icon(
                              Icons.delivery_dining,
                              color: AppColors.primary,
                              size: 40,
                            ),
                          ),
                        ],
                      ),
                      const Align(
                        alignment: Alignment.bottomRight,
                        child: ColoredBox(
                          color: Colors.white,
                          child: Text(
                            '© OpenStreetMap contributors',
                            style: TextStyle(fontSize: 10),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            const SizedBox(height: AppSpacing.lg),
            Row(
              children: [
                Expanded(
                  child: Text(
                    'Live status',
                    style: Theme.of(context).textTheme.titleLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                _OrderStatusPill(status),
              ],
            ),
            const SizedBox(height: AppSpacing.xs),
            for (var index = 0; index < steps.length; index++)
              ListTile(
                contentPadding: EdgeInsets.zero,
                leading: Icon(
                  index < current
                      ? Icons.check_circle_rounded
                      : index == current
                      ? Icons.radio_button_checked_rounded
                      : Icons.radio_button_unchecked_rounded,
                  color:
                      index <= current
                          ? AppColors.primary
                          : AppColors.textMuted,
                ),
                title: Text(
                  steps[index].replaceAll('_', ' '),
                  style: TextStyle(
                    fontWeight:
                        index == current ? FontWeight.w800 : FontWeight.w600,
                    color:
                        index <= current
                            ? AppColors.textPrimary
                            : AppColors.textMuted,
                  ),
                ),
              ),
            if (delivery != null)
              Card(
                margin: const EdgeInsets.only(top: AppSpacing.sm),
                child: ListTile(
                  onTap:
                      delivery!['deliveryPartnerMobile'] == null
                          ? null
                          : () => launchUrl(
                            Uri.parse(
                              'tel:${delivery!['deliveryPartnerMobile']}',
                            ),
                          ),
                  leading: const Icon(
                    Icons.delivery_dining,
                    color: AppColors.primary,
                  ),
                  title: Text(
                    delivery!['deliveryPartnerName']?.toString() ??
                        'Delivery partner',
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                  subtitle: Text(
                    [
                      if (delivery!['vehicleNumber'] != null)
                        'Vehicle ${delivery!['vehicleNumber']}',
                      if ((delivery!['deliveryPartnerRating'] as num?) != null)
                        '★ ${delivery!['deliveryPartnerRating']}',
                      delivery!['state']?.toString() ?? 'Assigned',
                    ].join(' · '),
                  ),
                  trailing:
                      delivery!['deliveryPartnerMobile'] == null
                          ? null
                          : const Icon(Icons.call, color: AppColors.primary),
                ),
              ),
            const Divider(height: AppSpacing.xxl),
            OutlinedButton.icon(
              onPressed:
                  () => Navigator.push(
                    context,
                    MaterialPageRoute(builder: (_) => const SupportScreen()),
                  ),
              icon: const Icon(Icons.support_agent),
              label: const Text('Get Help'),
            ),
            const SizedBox(height: AppSpacing.lg),
            Text(
              'Order items',
              style: Theme.of(
                context,
              ).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800),
            ),
            ...items.map(
              (item) => ListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(
                  item['foodName'].toString(),
                  style: const TextStyle(fontWeight: FontWeight.w600),
                ),
                subtitle: Text(
                  'Quantity ${item['quantity']}',
                  style: const TextStyle(color: AppColors.textSecondary),
                ),
                trailing: Text(
                  '₹${item['itemTotal']}',
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
              ),
            ),
            const Divider(),
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(
                'Total',
                style: Theme.of(
                  context,
                ).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800),
              ),
              trailing: Text(
                '₹${order!['totalAmount']}',
                style: const TextStyle(
                  fontWeight: FontWeight.w800,
                  fontSize: 16,
                ),
              ),
            ),
            const SizedBox(height: AppSpacing.sm),
            if (!['DELIVERED', 'CANCELLED', 'REFUNDED'].contains(status))
              OutlinedButton(
                style: OutlinedButton.styleFrom(
                  foregroundColor: AppColors.error,
                  side: const BorderSide(color: AppColors.error),
                ),
                onPressed: cancel,
                child: const Text('Cancel order'),
              ),
            if (status == 'REFUND_PENDING')
              FilledButton(
                onPressed: refund,
                child: const Text('Process refund'),
              ),
            if (status == 'DELIVERED')
              FilledButton(onPressed: review, child: const Text('Rate order')),
          ],
        ),
      ),
    );
  }
}

/// Small pill recoloring an order's status consistently: green for
/// delivered/in-progress states, error-red for cancelled, accent for
/// refund-related states. Mirrors the styling used on the orders list.
class _OrderStatusPill extends StatelessWidget {
  const _OrderStatusPill(this.status);
  final String status;

  @override
  Widget build(BuildContext context) {
    Color background;
    Color foreground;
    switch (status) {
      case 'CANCELLED':
        background = AppColors.errorSurface;
        foreground = AppColors.error;
        break;
      case 'REFUND_PENDING':
      case 'REFUNDED':
        background = AppColors.accentSurface;
        foreground = AppColors.accentDark;
        break;
      default:
        background = AppColors.primarySurface;
        foreground = AppColors.primary;
    }
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: background,
        borderRadius: AppRadius.pillAll,
      ),
      child: Text(
        status.replaceAll('_', ' '),
        style: TextStyle(
          color: foreground,
          fontWeight: FontWeight.w700,
          fontSize: 11.5,
        ),
      ),
    );
  }
}
