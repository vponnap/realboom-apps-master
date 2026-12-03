import 'package:flutter_riverpod/flutter_riverpod.dart' show FutureProvider;
import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/monetization_repository.dart';
import '../domain/monetization.dart';

part 'monetization_providers.g.dart';

@riverpod
Future<List<SubscriptionPlan>> subscriptionPlans(Ref ref) {
  return ref
      .watch(monetizationRepositoryProvider)
      .getSubscriptionPlans()
      .then((p) => p.items);
}

@riverpod
Future<Subscription?> mySubscription(Ref ref) {
  return ref.watch(monetizationRepositoryProvider).getMySubscription();
}

/// The member's past and current plans; refetched after a purchase or cancel
/// (both invalidate [mySubscriptionProvider], which this watches).
final planHistoryProvider = FutureProvider.autoDispose<List<PlanHistoryEntry>>((
  ref,
) {
  ref.watch(mySubscriptionProvider);
  return ref.watch(monetizationRepositoryProvider).getSubscriptionHistory();
});

/// Two-step purchase flow, split to match `PurchaseCheckoutResponse`'s
/// contract: [purchase] starts checkout, then [confirm] finalizes it. Kept as
/// two explicit calls so the UI can insert a "complete payment, then confirm"
/// step for a real gateway without changing this controller's shape.
@riverpod
class SubscriptionPurchaseController extends _$SubscriptionPurchaseController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<PurchaseCheckout?> purchase(String planId) async {
    state = const AsyncLoading();
    try {
      final checkout = await ref
          .read(monetizationRepositoryProvider)
          .purchaseSubscription(planId);
      state = const AsyncData(null);
      return checkout;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return null;
    }
  }

  Future<bool> confirm(String transactionId) async {
    state = const AsyncLoading();
    try {
      await ref
          .read(monetizationRepositoryProvider)
          .confirmSubscriptionPurchase(transactionId);
      state = const AsyncData(null);
      ref.invalidate(mySubscriptionProvider);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> cancel() async {
    state = const AsyncLoading();
    try {
      await ref.read(monetizationRepositoryProvider).cancelSubscription();
      state = const AsyncData(null);
      ref.invalidate(mySubscriptionProvider);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
