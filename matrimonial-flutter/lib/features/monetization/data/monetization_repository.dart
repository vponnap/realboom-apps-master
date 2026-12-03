import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/network/paged_result.dart';
import '../domain/monetization.dart';

final monetizationRepositoryProvider = Provider<MonetizationRepository>((ref) {
  return MonetizationRepository(ref.watch(dioProvider));
});

/// Subscriptions only. Credit packs (`/api/credit-packs`, `/api/credits/*`)
/// are discontinued server-side (HTTP 410): every credit now comes from the
/// shared RealBoom wallet (Rider_WalletService, see `wallet_credits`).
class MonetizationRepository {
  MonetizationRepository(this._dio);

  final Dio _dio;

  Future<PagedResult<SubscriptionPlan>> getSubscriptionPlans({
    int page = 0,
    int size = 50,
  }) {
    return guardApi(() async {
      final response = await _dio.get(
        '/subscription-plans',
        queryParameters: {'page': page, 'size': size},
      );
      return PagedResult.fromJson(
        response.data as Map<String, dynamic>,
        SubscriptionPlan.fromJson,
      );
    });
  }

  Future<PurchaseCheckout> purchaseSubscription(String planId) {
    return guardApi(() async {
      final response = await _dio.post('/subscriptions/purchase/$planId');
      return PurchaseCheckout.fromJson(response.data as Map<String, dynamic>);
    });
  }

  Future<Subscription> confirmSubscriptionPurchase(String transactionId) {
    return guardApi(() async {
      final response = await _dio.post('/subscriptions/confirm/$transactionId');
      return Subscription.fromJson(response.data as Map<String, dynamic>);
    });
  }

  /// Null (204) means no subscription has ever been purchased.
  Future<Subscription?> getMySubscription() {
    return guardApi(() async {
      final response = await _dio.get('/subscriptions/me');
      final data = response.data;
      if (data is! Map) return null;
      return Subscription.fromJson(Map<String, dynamic>.from(data));
    });
  }

  /// Every plan the member has had, newest first, with usage during each.
  Future<List<PlanHistoryEntry>> getSubscriptionHistory() {
    return guardApi(() async {
      final response = await _dio.get('/subscriptions/history');
      final data = response.data;
      if (data is! List) return const <PlanHistoryEntry>[];
      return [
        for (final item in data)
          PlanHistoryEntry.fromJson(Map<String, dynamic>.from(item as Map)),
      ];
    });
  }

  Future<Subscription> cancelSubscription() {
    return guardApi(() async {
      final response = await _dio.post('/subscriptions/cancel');
      return Subscription.fromJson(response.data as Map<String, dynamic>);
    });
  }
}
