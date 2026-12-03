import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../network/providers.dart';
import '../../features/auth/presentation/auth_controller.dart';
import 'app_repository.dart';
import '../../shared/models/catalog_models.dart';
import '../../shared/models/cart_models.dart';

final appRepositoryProvider = Provider((ref) {
  // Discard cached account data and failed requests when the session changes.
  ref.watch(authControllerProvider);
  return AppRepository(ref.watch(apiClientProvider));
});
final homeProvider = FutureProvider<HomeModel>(
  (ref) => ref.watch(appRepositoryProvider).home(),
);
final cartProvider =
    StateNotifierProvider<CartController, AsyncValue<CartModel?>>(
      (ref) => CartController(ref.watch(appRepositoryProvider))..load(),
    );
final ordersProvider = FutureProvider<List<Map<String, dynamic>>>(
  (ref) => ref.watch(appRepositoryProvider).orders(),
);
final profileProvider = FutureProvider<Map<String, dynamic>>(
  (ref) => ref.watch(appRepositoryProvider).profile(),
);

final deliveryAddressesProvider = FutureProvider<List<Map<String, dynamic>>>(
  (ref) => ref.watch(appRepositoryProvider).addresses(),
);

class CartController extends StateNotifier<AsyncValue<CartModel?>> {
  CartController(this.repo) : super(const AsyncLoading());
  final AppRepository repo;
  Future<void> load() async => state = await AsyncValue.guard(repo.cart);
  Future<void> add(
    String id, {
    String? variant,
    List<String> addons = const [],
  }) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(
      () => repo.add(id, variant: variant, addons: addons),
    );
  }

  Future<void> quantity(String id, int q) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(() => repo.quantity(id, q));
  }

  Future<void> coupon(String c) async {
    state = const AsyncLoading();
    state = await AsyncValue.guard(() => repo.coupon(c));
  }
}
