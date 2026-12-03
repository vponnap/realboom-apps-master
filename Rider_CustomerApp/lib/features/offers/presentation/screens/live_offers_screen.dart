import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/money/money.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/app_ui.dart';
import '../../data/offers_repository.dart';
import '../../../../core/timezone/app_date_time.dart';

class LiveOffersScreen extends ConsumerWidget {
  const LiveOffersScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Scaffold(
      backgroundColor: context.palette.background,
      body: Column(
        children: [
          AppScreenHeader(
            title: 'Offers & Rewards',
            subtitle: 'Live savings available for your journeys',
            actions: [
              AppNotificationButton(
                onPressed: () => context.push('/notifications'),
              ),
            ],
          ),
          Expanded(
            child: AppContentSurface(
              child: FutureBuilder<String?>(
                future: ref.read(secureStorageProvider).getUserId(),
                builder: (context, userSnapshot) {
                  if (userSnapshot.connectionState != ConnectionState.done) {
                    return const Center(child: CircularProgressIndicator());
                  }
                  final userId = userSnapshot.data;
                  if (userId == null || userId.isEmpty) {
                    return const AppEmptyState(
                      icon: Icons.login_rounded,
                      title: 'Sign in required',
                      subtitle: 'Sign in to view offers available to you.',
                    );
                  }
                  return FutureBuilder<List<Map<String, dynamic>>>(
                    future:
                        ref.read(offersRepositoryProvider).getOffers(userId),
                    builder: (context, snapshot) {
                      if (snapshot.connectionState != ConnectionState.done) {
                        return const Center(child: CircularProgressIndicator());
                      }
                      if (snapshot.hasError) {
                        return const AppEmptyState(
                          icon: Icons.cloud_off_rounded,
                          title: 'Offers unavailable',
                          subtitle: 'Try again later to load active coupons.',
                        );
                      }
                      final offers = snapshot.data ?? const [];
                      return ListView(
                        padding: EdgeInsets.fromLTRB(
                          20,
                          20,
                          20,
                          24 + MediaQuery.paddingOf(context).bottom,
                        ),
                        children: [
                          FilledButton.icon(
                            onPressed: () => context.push('/book-ride'),
                            icon: const Icon(Icons.local_taxi_rounded),
                            label: const Text('Book a ride with a coupon'),
                          ),
                          const SizedBox(height: 20),
                          AppSectionHeader(
                            title: 'Available now',
                            action: '${offers.length} offers',
                          ),
                          const SizedBox(height: 10),
                          if (offers.isEmpty)
                            const AppEmptyState(
                              icon: Icons.local_offer_outlined,
                              title: 'No active offers',
                              subtitle:
                                  'New coupons will appear here automatically.',
                            )
                          else
                            for (final offer in offers)
                              _OfferCard(offer: offer),
                        ],
                      );
                    },
                  );
                },
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _OfferCard extends StatelessWidget {
  const _OfferCard({required this.offer});

  final Map<String, dynamic> offer;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final code = offer['code']?.toString() ?? '';
    // A percentage, or a flat amount ({code, value} object or a legacy number).
    final discount = Money.fromJsonOrZero(offer['discountValue']);
    final percentage = offer['discountType'] == 'PERCENTAGE';
    final validUntil =
        formatInZone(offer['validUntil']?.toString(), 'd/M/yyyy');
    final title = percentage
        ? '${discount.value.toStringAsFixed(0)}% off'
        : 'Save ${discount.format(decimalDigits: 0)}';

    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      child: ListTile(
        leading: Icon(Icons.local_offer_rounded, color: palette.primary),
        title: Text(title, style: const TextStyle(fontWeight: FontWeight.w900)),
        subtitle: Text(
          '${offer['description'] ?? 'BEST RIDE ride offer'}\n'
          '${validUntil.isEmpty ? code : '$code · Expires $validUntil'}',
        ),
        isThreeLine: true,
        trailing: IconButton(
          tooltip: 'Copy coupon',
          onPressed: code.isEmpty
              ? null
              : () async {
                  await Clipboard.setData(ClipboardData(text: code));
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(content: Text('$code copied')),
                    );
                  }
                },
          icon: const Icon(Icons.copy_rounded),
        ),
      ),
    );
  }
}
