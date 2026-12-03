import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'driver_provider.dart';

class HomeScreen extends ConsumerWidget {
  const HomeScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final s = ref.watch(driverProvider);
    return Scaffold(
      appBar: AppBar(
        title: const Text('Driver dashboard'),
        actions: [
          IconButton(
            onPressed: () => context.push('/notifications'),
            icon: const Icon(Icons.notifications_outlined),
          ),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () => ref.read(driverProvider.notifier).load(),
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Card(
              color:
                  s.online ? const Color(0xFFDDF5E8) : const Color(0xFFFFE8E4),
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  children: [
                    Icon(
                      s.online
                          ? Icons.wifi_tethering
                          : Icons.power_settings_new,
                      size: 52,
                    ),
                    const SizedBox(height: 10),
                    Text(
                      s.online ? 'YOU ARE ONLINE' : 'YOU ARE OFFLINE',
                      style: const TextStyle(
                        fontSize: 22,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    SwitchListTile(
                      title: Text(
                        s.online
                            ? 'Looking for delivery requests…'
                            : 'Go online to receive deliveries',
                      ),
                      value: s.online,
                      onChanged:
                          s.busy
                              ? null
                              : (v) =>
                                  ref.read(driverProvider.notifier).toggle(v),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 16),
            Row(
              children: [
                Expanded(
                  child: _Metric(
                    'Requests',
                    '${s.available.length}',
                    Icons.delivery_dining,
                  ),
                ),
                const SizedBox(width: 12),
                const Expanded(child: _Metric('Rating', '—', Icons.star)),
              ],
            ),
            if (s.current != null) ...[
              const SizedBox(height: 18),
              FilledButton(
                onPressed: () => context.push('/delivery'),
                child: Text('ACTIVE DELIVERY · ${s.current!.orderNumber}'),
              ),
            ],
            const SizedBox(height: 24),
            Text(
              'Available delivery requests',
              style: Theme.of(
                context,
              ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
            ),
            const SizedBox(height: 12),
            if (!s.online)
              const Center(
                child: Padding(
                  padding: EdgeInsets.all(32),
                  child: Text('You are offline'),
                ),
              ),
            if (s.online && s.available.isEmpty)
              const Center(
                child: Padding(
                  padding: EdgeInsets.all(32),
                  child: Text('Looking for nearby orders…'),
                ),
              ),
            for (final a in s.available)
              Card(
                margin: const EdgeInsets.only(bottom: 12),
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        a.orderNumber,
                        style: const TextStyle(fontWeight: FontWeight.w800),
                      ),
                      Text(
                        '${a.restaurantName}\n${a.pickupAddress}\n→ ${a.deliveryAddress}',
                      ),
                      const SizedBox(height: 8),
                      Text('Earning ₹${a.earning} · ${a.paymentType}'),
                      const SizedBox(height: 12),
                      Row(
                        children: [
                          Expanded(
                            child: OutlinedButton(
                              onPressed:
                                  s.busy
                                      ? null
                                      : () => ref
                                          .read(driverProvider.notifier)
                                          .act(a, 'reject'),
                              child: const Text('REJECT'),
                            ),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: FilledButton(
                              onPressed:
                                  s.busy
                                      ? null
                                      : () async {
                                        await ref
                                            .read(driverProvider.notifier)
                                            .act(a, 'accept');
                                        if (context.mounted) {
                                          context.push('/delivery');
                                        }
                                      },
                              child: const Text('ACCEPT'),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            if (s.error != null)
              Text(s.error!, style: const TextStyle(color: Colors.red)),
          ],
        ),
      ),
    );
  }
}

class _Metric extends StatelessWidget {
  const _Metric(this.label, this.value, this.icon);
  final String label, value;
  final IconData icon;
  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(18),
      child: Column(
        children: [
          Icon(icon),
          Text(
            value,
            style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w800),
          ),
          Text(label),
        ],
      ),
    ),
  );
}
