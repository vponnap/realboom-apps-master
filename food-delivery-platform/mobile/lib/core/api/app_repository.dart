import 'package:dio/dio.dart';
import '../errors/app_exception.dart';
import '../network/api_client.dart';
import '../../shared/models/catalog_models.dart';
import '../../shared/models/cart_models.dart';

class AppRepository {
  Future<Map<String, dynamic>> preferences() =>
      _get('/api/v1/profile/preferences', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> savePreferences(Map<String, dynamic> value) =>
      _put(
        '/api/v1/profile/preferences',
        value,
        (d) => d as Map<String, dynamic>,
      );
  Future<List<Map<String, dynamic>>> supportTickets() => _get(
    '/api/v1/support/tickets',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> createTicket(
    String subject,
    String description,
  ) => _send('/api/v1/support/tickets', {
    'subject': subject,
    'description': description,
  }, (d) => d as Map<String, dynamic>);
  AppRepository(this._client);
  final ApiClient _client;
  Future<HomeModel> home() => _get(
    '/api/v1/home',
    (d) => HomeModel.fromJson(d as Map<String, dynamic>),
  );
  Future<List<FoodModel>> menu(String id) => _get(
    '/api/v1/restaurants/$id/menu',
    (d) =>
        (d as List)
            .map((e) => FoodModel.fromJson(e as Map<String, dynamic>))
            .toList(),
  );
  Future<List<Map<String, dynamic>>> categories() => _get(
    '/api/v1/categories',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> category(String id) =>
      _get('/api/v1/categories/$id', (d) => d as Map<String, dynamic>);
  Future<List<Map<String, dynamic>>> categoryRestaurants(String id) => _get(
    '/api/v1/categories/$id/restaurants',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<List<Map<String, dynamic>>> categoryFoods(String id) => _get(
    '/api/v1/categories/$id/foods',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> restaurant(String id) =>
      _get('/api/v1/restaurants/$id', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> food(String id) =>
      _get('/api/v1/foods/$id', (d) => d as Map<String, dynamic>);
  Future<List<Map<String, dynamic>>> restaurantOffers(String id) => _get(
    '/api/v1/restaurants/$id/offers',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<List<Map<String, dynamic>>> nearbyRestaurants(
    double latitude,
    double longitude, {
    double radius = 5,
  }) => _get(
    '/api/v1/restaurants/nearby?lat=$latitude&lng=$longitude&radius=$radius',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<List<RestaurantModel>> restaurants({
    required int page,
    double? rating,
    bool? vegetarian,
    int? deliveryTime,
    String sort = 'rating',
  }) => _get(
    '/api/v1/restaurants?page=$page&size=10&sort=$sort'
    '${rating == null ? '' : '&rating=$rating'}'
    '${vegetarian == null ? '' : '&veg=$vegetarian'}'
    '${deliveryTime == null ? '' : '&deliveryTime=$deliveryTime'}',
    (d) =>
        ((d as Map<String, dynamic>)['content'] as List)
            .map((e) => RestaurantModel.fromJson(e as Map<String, dynamic>))
            .toList(),
  );
  Future<Map<String, dynamic>> search(String q) => _get(
    '/api/v1/search?q=${Uri.encodeQueryComponent(q)}',
    (d) => d as Map<String, dynamic>,
  );
  Future<List<String>> searchSuggestions(
    String q, {
    String city = 'all',
  }) => _get(
    '/api/v1/search/suggestions?q=${Uri.encodeQueryComponent(q)}&city=${Uri.encodeQueryComponent(city)}',
    (d) => (d as List).cast<String>(),
  );
  Future<List<String>> popularSearches({String city = 'all'}) => _get(
    '/api/v1/search/popular?city=${Uri.encodeQueryComponent(city)}',
    (d) => (d as List).cast<String>(),
  );
  Future<CartModel> cart() => _get(
    '/api/v1/cart',
    (d) => CartModel.fromJson(d as Map<String, dynamic>),
  );
  Future<CartModel> add(
    String id, {
    String? variant,
    List<String> addons = const [],
  }) => _send('/api/v1/cart/items', {
    'foodItemId': id,
    'quantity': 1,
    'variant': variant,
    'addons': addons,
  }, (d) => CartModel.fromJson(d as Map<String, dynamic>));
  Future<CartModel> quantity(String id, int value) => _put(
    '/api/v1/cart/items/$id',
    {'quantity': value},
    (d) => CartModel.fromJson(d as Map<String, dynamic>),
  );
  Future<CartModel> removeCartItem(String id) => _delete(
    '/api/v1/cart/items/$id',
    (d) => CartModel.fromJson(d as Map<String, dynamic>),
  );
  Future<void> clearCart() async {
    await _delete<Object?>('/api/v1/cart', (_) => null);
  }

  Future<CartModel> coupon(String code) => _send('/api/v1/cart/apply-coupon', {
    'code': code,
  }, (d) => CartModel.fromJson(d as Map<String, dynamic>));
  Future<CartModel> removeCoupon() => _delete(
    '/api/v1/cart/coupon',
    (d) => CartModel.fromJson(d as Map<String, dynamic>),
  );
  Future<List<Map<String, dynamic>>> addresses() => _get(
    '/api/v1/addresses',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> createAddress(Map<String, dynamic> value) =>
      _send('/api/v1/addresses', value, (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> address(String id) =>
      _get('/api/v1/addresses/$id', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> updateAddress(
    String id,
    Map<String, dynamic> value,
  ) => _put('/api/v1/addresses/$id', value, (d) => d as Map<String, dynamic>);
  Future<void> deleteAddress(String id) async {
    await _delete<Object?>('/api/v1/addresses/$id', (_) => null);
  }

  Future<Map<String, dynamic>> setDefaultAddress(String id) => _put(
    '/api/v1/addresses/$id/default',
    const {},
    (d) => d as Map<String, dynamic>,
  );
  Future<Map<String, dynamic>> createOrder(
    String checkoutSession,
    String address,
    String instructions,
  ) => _send(
    '/api/v1/orders',
    {
      'checkoutSessionId': checkoutSession,
      'addressId': address,
      'specialInstructions': instructions,
    },
    (d) => d as Map<String, dynamic>,
    headers: {
      'Idempotency-Key': DateTime.now().microsecondsSinceEpoch.toString(),
    },
  );
  Future<Map<String, dynamic>> checkout(String address) => _send(
    '/api/v1/checkout',
    {'addressId': address},
    (d) => d as Map<String, dynamic>,
    headers: {
      'Idempotency-Key':
          'checkout-$address-${DateTime.now().microsecondsSinceEpoch}',
    },
  );
  Future<Map<String, dynamic>> activeCheckout() =>
      _get('/api/v1/checkout', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> createPayment(String order) => _send(
    '/api/v1/payments/create',
    {'internalOrderId': order},
    (d) => d as Map<String, dynamic>,
    headers: {'Idempotency-Key': 'payment-$order'},
  );
  Future<void> verifyPayment(Map<String, dynamic> value) async {
    await _send<Object?>('/api/v1/payments/verify', value, (_) => null);
  }

  Future<List<Map<String, dynamic>>> orders() => _get(
    '/api/v1/orders',
    (d) =>
        ((d as Map<String, dynamic>)['content'] as List)
            .cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> profile() =>
      _get('/api/v1/profile', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> updateProfile(Map<String, dynamic> value) =>
      _put('/api/v1/profile', value, (d) => d as Map<String, dynamic>);
  Future<void> changePassword(
    String currentPassword,
    String newPassword,
  ) async {
    await _put<Object?>('/api/v1/profile/password', {
      'currentPassword': currentPassword,
      'newPassword': newPassword,
    }, (_) => null);
  }

  Future<Map<String, dynamic>> uploadProfileImage(
    List<int> bytes,
    String filename,
  ) async {
    try {
      final response = await _client.dio.post<Map<String, dynamic>>(
        '/api/v1/profile/image',
        data: FormData.fromMap({
          'image': MultipartFile.fromBytes(
            bytes,
            filename: filename,
            contentType: DioMediaType(
              'image',
              filename.toLowerCase().endsWith('.png')
                  ? 'png'
                  : filename.toLowerCase().endsWith('.webp')
                  ? 'webp'
                  : 'jpeg',
            ),
          ),
        }),
      );
      return response.data!['data'] as Map<String, dynamic>;
    } on DioException catch (error) {
      throw AppException(
        error.response?.data?['message']?.toString() ?? 'Image upload failed',
      );
    }
  }

  Future<List<Map<String, dynamic>>> searchPlaces(
    String query, {
    double? latitude,
    double? longitude,
  }) => _get(
    '/api/v1/maps/search?q=${Uri.encodeQueryComponent(query)}'
    '${latitude == null ? '' : '&lat=$latitude&lng=$longitude'}',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> reverseLocation(
    double latitude,
    double longitude,
  ) => _get(
    '/api/v1/maps/reverse?lat=$latitude&lng=$longitude',
    (d) => d as Map<String, dynamic>,
  );
  Future<Map<String, dynamic>> route(
    double fromLatitude,
    double fromLongitude,
    double toLatitude,
    double toLongitude,
  ) => _get(
    '/api/v1/maps/route?fromLat=$fromLatitude&fromLng=$fromLongitude&toLat=$toLatitude&toLng=$toLongitude',
    (d) => d as Map<String, dynamic>,
  );
  Future<List<Map<String, dynamic>>> favorites(String type) => _get(
    '/api/v1/favorites/$type',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<void> addFavorite(String type, String id) async {
    await _send<Object?>('/api/v1/favorites/$type/$id', const {}, (_) => null);
  }

  Future<void> removeFavorite(String type, String id) async {
    await _delete<Object?>('/api/v1/favorites/$type/$id', (_) => null);
  }

  Future<List<Map<String, dynamic>>> coupons() =>
      _get('/api/v1/coupons', (d) => (d as List).cast<Map<String, dynamic>>());
  Future<List<Map<String, dynamic>>> payments() => _get(
    '/api/v1/payments/history',
    (d) =>
        ((d as Map<String, dynamic>)['content'] as List)
            .cast<Map<String, dynamic>>(),
  );
  Future<List<Map<String, dynamic>>> notifications() => _get(
    '/api/v1/notifications',
    (d) =>
        ((d as Map<String, dynamic>)['content'] as List)
            .cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> order(String id) =>
      _get('/api/v1/orders/$id', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> cancelOrder(String id) => _send(
    '/api/v1/orders/$id/cancel',
    const {},
    (d) => d as Map<String, dynamic>,
  );
  Future<CartModel> reorder(String id) => _send(
    '/api/v1/orders/$id/reorder',
    const {},
    (d) => CartModel.fromJson(d as Map<String, dynamic>),
  );
  Future<Map<String, dynamic>> refundOrder(String id) => _send(
    '/api/v1/payments/orders/$id/refund',
    const {},
    (d) => d as Map<String, dynamic>,
  );
  Future<Map<String, dynamic>> delivery(String id) =>
      _get('/api/v1/delivery/orders/$id', (d) => d as Map<String, dynamic>);
  Future<Map<String, dynamic>> submitReview({
    required String orderId,
    String? foodItemId,
    required int rating,
    required String comment,
  }) => _send('/api/v1/reviews', {
    'orderId': orderId,
    'foodItemId': foodItemId,
    'rating': rating,
    'comment': comment,
    'images': <String>[],
  }, (d) => d as Map<String, dynamic>);
  Future<List<Map<String, dynamic>>> restaurantReviews(String id) => _get(
    '/api/v1/restaurants/$id/reviews',
    (d) => (d as List).cast<Map<String, dynamic>>(),
  );
  Future<Map<String, dynamic>> updateReview(
    String id,
    Map<String, dynamic> value,
  ) => _put('/api/v1/reviews/$id', value, (d) => d as Map<String, dynamic>);
  Future<void> deleteReview(String id) async {
    await _delete<Object?>('/api/v1/reviews/$id', (_) => null);
  }

  Future<void> readNotification(String id) async {
    await _put<Object?>(
      '/api/v1/notifications/$id/read',
      const {},
      (_) => null,
    );
  }

  Future<void> readAllNotifications() async {
    await _put<Object?>(
      '/api/v1/notifications/read-all',
      const {},
      (_) => null,
    );
  }

  Future<T> _get<T>(String path, T Function(dynamic) map) =>
      _request(() => _client.dio.get<Map<String, dynamic>>(path), map);
  Future<T> _send<T>(
    String path,
    Object data,
    T Function(dynamic) map, {
    Map<String, dynamic>? headers,
  }) => _request(
    () => _client.dio.post<Map<String, dynamic>>(
      path,
      data: data,
      options: Options(headers: headers),
    ),
    map,
  );
  Future<T> _put<T>(String path, Object data, T Function(dynamic) map) =>
      _request(
        () => _client.dio.put<Map<String, dynamic>>(path, data: data),
        map,
      );
  Future<T> _delete<T>(String path, T Function(dynamic) map) =>
      _request(() => _client.dio.delete<Map<String, dynamic>>(path), map);
  Future<T> _request<T>(
    Future<Response<Map<String, dynamic>>> Function() call,
    T Function(dynamic) map,
  ) async {
    try {
      final r = await call();
      return map(r.data!['data']);
    } on DioException catch (e) {
      final d = e.response?.data;
      throw AppException(
        d is Map<String, dynamic>
            ? d['message'] as String? ?? 'Request failed'
            : 'Unable to reach the server',
      );
    }
  }
}
