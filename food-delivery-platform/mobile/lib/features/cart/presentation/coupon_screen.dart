import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/coupon_card.dart';

class CouponScreen extends ConsumerStatefulWidget {
  const CouponScreen({super.key});
  @override
  ConsumerState<CouponScreen> createState() => _CouponScreenState();
}

class _CouponScreenState extends ConsumerState<CouponScreen> {
  final code = TextEditingController();
  late Future<List<Map<String, dynamic>>> offers =
      ref.read(appRepositoryProvider).coupons();
  bool busy = false;
  String? error;
  @override
  void dispose() {
    code.dispose();
    super.dispose();
  }

  Future<void> apply(String value) async {
    if (value.trim().isEmpty || busy) return;
    setState(() {
      busy = true;
      error = null;
    });
    await ref.read(cartProvider.notifier).coupon(value.trim().toUpperCase());
    if (!mounted) return;
    final state = ref.read(cartProvider);
    if (state.hasError) {
      setState(() {
        busy = false;
        error = '${state.error}';
      });
      await ref.read(cartProvider.notifier).load();
    } else {
      Navigator.pop(context);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Apply Coupon')),
    body: ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Row(
          children: [
            Expanded(
              child: TextField(
                controller: code,
                textCapitalization: TextCapitalization.characters,
                decoration: const InputDecoration(
                  hintText: 'Enter coupon code',
                ),
              ),
            ),
            const SizedBox(width: 10),
            FilledButton(
              onPressed: busy ? null : () => apply(code.text),
              child: const Text('Apply'),
            ),
          ],
        ),
        if (error != null)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 10),
            child: Text(error!, style: const TextStyle(color: AppColors.error)),
          ),
        const SizedBox(height: 20),
        Text('Available Offers', style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 12),
        FutureBuilder<List<Map<String, dynamic>>>(
          future: offers,
          builder: (context, snapshot) {
            if (snapshot.hasError)
              return AsyncErrorPanel(
                snapshot.error!,
                retry:
                    () => setState(
                      () => offers = ref.read(appRepositoryProvider).coupons(),
                    ),
              );
            if (!snapshot.hasData)
              return const Center(child: CircularProgressIndicator());
            return Column(
              children: [
                for (final offer in snapshot.data!)
                  CouponCard(
                    code: '${offer['code']}',
                    description: offer['description']?.toString(),
                    busy: busy,
                    onApply: () => apply('${offer['code']}'),
                  ),
              ],
            );
          },
        ),
      ],
    ),
  );
}
