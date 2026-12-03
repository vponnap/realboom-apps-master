import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_radius.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/async_panel.dart';
import '../../../shared/widgets/brand.dart';
import '../../../shared/widgets/coupon_card.dart';

enum AccountListType { favorites, payments, coupons, notifications }

class AccountListScreen extends ConsumerStatefulWidget {
  const AccountListScreen({required this.type, super.key});
  final AccountListType type;

  @override
  ConsumerState<AccountListScreen> createState() => _AccountListScreenState();
}

class _AccountListScreenState extends ConsumerState<AccountListScreen> {
  late Future<List<Map<String, dynamic>>> future;

  @override
  void initState() {
    super.initState();
    future = _load();
  }

  Future<List<Map<String, dynamic>>> _load() {
    final repository = ref.read(appRepositoryProvider);
    return switch (widget.type) {
      AccountListType.favorites => repository.favorites('restaurants'),
      AccountListType.payments => repository.payments(),
      AccountListType.coupons => repository.coupons(),
      AccountListType.notifications => repository.notifications(),
    };
  }

  String get title => switch (widget.type) {
    AccountListType.favorites => 'Favorite restaurants',
    AccountListType.payments => 'Payment history',
    AccountListType.coupons => 'Coupons',
    AccountListType.notifications => 'Notifications',
  };

  IconData get _emptyIcon => switch (widget.type) {
    AccountListType.favorites => Icons.favorite_outline,
    AccountListType.payments => Icons.receipt_long_outlined,
    AccountListType.coupons => Icons.local_offer_outlined,
    AccountListType.notifications => Icons.notifications_none_rounded,
  };

  String get _emptyMessage => switch (widget.type) {
    AccountListType.favorites => 'Restaurants you favorite will show up here.',
    AccountListType.payments => 'Your past payments will show up here.',
    AccountListType.coupons => 'Available coupons will show up here.',
    AccountListType.notifications => 'You\'re all caught up for now.',
  };

  IconData get _rowIcon => switch (widget.type) {
    AccountListType.favorites => Icons.favorite_rounded,
    AccountListType.payments => Icons.receipt_long_rounded,
    AccountListType.coupons => Icons.local_offer_rounded,
    AccountListType.notifications => Icons.notifications_rounded,
  };

  String _title(Map<String, dynamic> value) => switch (widget.type) {
    AccountListType.favorites =>
      (value['name'] ?? value['restaurantId'] ?? 'Restaurant').toString(),
    AccountListType.payments =>
      (value['orderNumber'] ?? value['internalOrderId'] ?? 'Payment')
          .toString(),
    AccountListType.coupons => (value['code'] ?? 'Coupon').toString(),
    AccountListType.notifications => (value['title'] ?? 'Update').toString(),
  };

  String _subtitle(Map<String, dynamic> value) => switch (widget.type) {
    AccountListType.favorites =>
      (value['cuisines'] ?? value['city'] ?? 'Saved restaurant').toString(),
    AccountListType.payments =>
      '${value['paymentStatus'] ?? value['status']} · ₹${value['amount'] ?? ''}',
    AccountListType.coupons =>
      (value['description'] ?? 'Minimum order ₹${value['minimumOrder']}')
          .toString(),
    AccountListType.notifications => (value['message'] ?? '').toString(),
  };

  Widget _row(Map<String, dynamic> item) => Container(
    margin: const EdgeInsets.only(bottom: AppSpacing.md),
    decoration: BoxDecoration(
      color: Colors.white,
      borderRadius: AppRadius.lgAll,
      border: Border.all(color: AppColors.border),
    ),
    child: InkWell(
      borderRadius: AppRadius.lgAll,
      onTap:
          widget.type == AccountListType.notifications
              ? () async {
                await ref
                    .read(appRepositoryProvider)
                    .readNotification(item['notificationId'].toString());
                setState(() => future = _load());
              }
              : null,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: AppColors.primaryLight,
                borderRadius: AppRadius.mdAll,
              ),
              child: Icon(_rowIcon, color: AppColors.primary),
            ),
            const SizedBox(width: AppSpacing.md),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _title(item),
                    style: const TextStyle(fontWeight: FontWeight.w700),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    _subtitle(item),
                    style: const TextStyle(
                      color: AppColors.textSecondary,
                      fontSize: 12.5,
                    ),
                  ),
                ],
              ),
            ),
            if (widget.type == AccountListType.notifications)
              const Icon(Icons.chevron_right, color: AppColors.textMuted),
          ],
        ),
      ),
    ),
  );

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(title),
      actions:
          widget.type == AccountListType.notifications
              ? [
                TextButton(
                  onPressed: () async {
                    await ref
                        .read(appRepositoryProvider)
                        .readAllNotifications();
                    setState(() => future = _load());
                  },
                  child: const Text('Read all'),
                ),
              ]
              : null,
    ),
    body: FutureBuilder<List<Map<String, dynamic>>>(
      future: future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return AsyncErrorPanel(
            snapshot.error!,
            retry: () => setState(() => future = _load()),
          );
        }
        final items = snapshot.data ?? const [];
        if (items.isEmpty) {
          return FoodoraState(
            icon: _emptyIcon,
            title: 'No ${title.toLowerCase()} yet',
            message: _emptyMessage,
          );
        }
        return RefreshIndicator(
          onRefresh: () async => setState(() => future = _load()),
          child: ListView.builder(
            padding: const EdgeInsets.all(AppSpacing.screen),
            itemCount: items.length,
            itemBuilder: (_, index) {
              final item = items[index];
              if (widget.type == AccountListType.coupons) {
                return CouponCard(
                  code: _title(item),
                  description: _subtitle(item),
                );
              }
              return _row(item);
            },
          ),
        );
      },
    ),
  );
}

class InformationScreen extends StatelessWidget {
  const InformationScreen({required this.title, required this.body, super.key});
  final String title;
  final String body;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(title)),
    body: ListView(
      padding: const EdgeInsets.all(AppSpacing.xxl),
      children: [
        Text(
          body,
          style: const TextStyle(color: AppColors.textPrimary, height: 1.5),
        ),
      ],
    ),
  );
}
