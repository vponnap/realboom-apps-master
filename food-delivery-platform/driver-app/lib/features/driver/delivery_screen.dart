import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';
import 'driver_provider.dart';

class DeliveryScreen extends ConsumerStatefulWidget {
  const DeliveryScreen({super.key});

  @override
  ConsumerState<DeliveryScreen> createState() => _DeliveryScreenState();
}

class _DeliveryScreenState extends ConsumerState<DeliveryScreen> {
  bool cashCollected = false;

  @override
  Widget build(BuildContext context) {
    final s = ref.watch(driverProvider), a = s.current;
    if (a == null) {
      return const Scaffold(body: Center(child: Text('No active delivery')));
    }
    final action = switch (a.status) {
      'ASSIGNED' => 'accept',
      'ACCEPTED' => 'arrived-restaurant',
      'ARRIVED_AT_RESTAURANT' => 'pickup',
      'PICKED_UP' => 'start-delivery',
      'ON_THE_WAY' => 'arrived-customer',
      'ARRIVED_AT_CUSTOMER' => 'complete',
      _ => null,
    };
    final label = switch (action) {
      'accept' => 'ACCEPT DELIVERY',
      'arrived-restaurant' => 'REACHED RESTAURANT',
      'pickup' => 'CONFIRM PICKUP',
      'start-delivery' => 'START DELIVERY',
      'arrived-customer' => 'REACHED CUSTOMER',
      'complete' => 'COMPLETE DELIVERY',
      _ => 'REFRESH',
    };
    return Scaffold(
      appBar: AppBar(title: Text(a.orderNumber)),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Container(
            height: 230,
            color: const Color(0xFFE1EEE7),
            child: const Center(
              child: Icon(Icons.map, size: 72, color: Color(0xFF167A52)),
            ),
          ),
          const SizedBox(height: 16),
          Text(
            a.status.replaceAll('_', ' '),
            style: Theme.of(
              context,
            ).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800),
          ),
          const SizedBox(height: 12),
          ListTile(
            leading: const Icon(Icons.restaurant),
            title: Text(a.restaurantName),
            subtitle: Text(a.pickupAddress),
          ),
          ListTile(
            leading: const Icon(Icons.location_on),
            title: const Text('Customer delivery'),
            subtitle: Text(a.deliveryAddress),
          ),
          if (a.paymentType == 'CASH_ON_DELIVERY')
            Card(
              color: Colors.amber.shade50,
              child: ListTile(
                title: const Text('CASH TO COLLECT'),
                trailing: Text(
                  '₹${a.codAmount}',
                  style: const TextStyle(
                    fontSize: 20,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ),
          if (a.paymentType == 'CASH_ON_DELIVERY' &&
              a.status == 'ARRIVED_AT_CUSTOMER')
            CheckboxListTile(
              value: cashCollected,
              onChanged:
                  (value) => setState(() => cashCollected = value ?? false),
              title: const Text('Cash collected'),
              subtitle: const Text('Required before completing this delivery'),
            ),
          OutlinedButton.icon(
            onPressed: () {
              final lat =
                      a.status == 'ACCEPTED'
                          ? a.pickupLatitude
                          : a.deliveryLatitude,
                  lng =
                      a.status == 'ACCEPTED'
                          ? a.pickupLongitude
                          : a.deliveryLongitude;
              if (lat != null && lng != null) {
                launchUrl(Uri.parse('google.navigation:q=$lat,$lng'));
              }
            },
            icon: const Icon(Icons.navigation),
            label: const Text('OPEN NAVIGATION'),
          ),
          const SizedBox(height: 12),
          FilledButton(
            onPressed:
                s.busy ||
                        action == null ||
                        (action == 'complete' &&
                            a.paymentType == 'CASH_ON_DELIVERY' &&
                            !cashCollected)
                    ? null
                    : () => ref
                        .read(driverProvider.notifier)
                        .act(
                          a,
                          action,
                          body:
                              action == 'complete'
                                  ? {'cashCollected': cashCollected}
                                  : null,
                        ),
            child: Text(label),
          ),
        ],
      ),
    );
  }
}
