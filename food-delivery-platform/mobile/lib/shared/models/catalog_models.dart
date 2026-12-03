class CategoryModel {
  const CategoryModel(this.id, this.name, this.imageUrl);
  final String id, name, imageUrl;
  factory CategoryModel.fromJson(Map<String, dynamic> j) => CategoryModel(
    j['id'] as String,
    j['name'] as String,
    j['imageUrl'] as String? ?? '',
  );
}

class RestaurantModel {
  const RestaurantModel({
    required this.id,
    required this.name,
    required this.description,
    required this.coverImage,
    required this.cuisines,
    required this.rating,
    required this.deliveryTime,
    required this.deliveryFee,
    required this.open,
  });
  final String id, name, description, coverImage;
  final List<String> cuisines;
  final double rating;
  final int deliveryTime;
  final num deliveryFee;
  final bool open;
  factory RestaurantModel.fromJson(Map<String, dynamic> j) => RestaurantModel(
    id: j['id'] as String,
    name: j['name'] as String,
    description: j['description'] as String? ?? '',
    coverImage: j['coverImage'] as String? ?? '',
    cuisines: (j['cuisines'] as List? ?? []).cast<String>(),
    rating: (j['rating'] as num).toDouble(),
    deliveryTime: j['deliveryTime'] as int,
    deliveryFee: j['deliveryFee'] as num? ?? 0,
    open: j['open'] as bool? ?? false,
  );
}

class FoodModel {
  const FoodModel({
    required this.id,
    required this.restaurantId,
    required this.name,
    required this.description,
    required this.imageUrl,
    required this.price,
    this.discountPrice,
    required this.vegetarian,
    required this.rating,
    required this.variants,
    required this.addons,
  });
  final String id, restaurantId, name, description, imageUrl;
  final num price;
  final num? discountPrice;
  final bool vegetarian;
  final double rating;
  final List<Map<String, dynamic>> variants, addons;
  num get payable => discountPrice ?? price;
  factory FoodModel.fromJson(Map<String, dynamic> j) => FoodModel(
    id: j['id'] as String,
    restaurantId: j['restaurantId'] as String,
    name: j['name'] as String,
    description: j['description'] as String? ?? '',
    imageUrl: j['imageUrl'] as String? ?? '',
    price: j['price'] as num,
    discountPrice: j['discountPrice'] as num?,
    vegetarian: j['foodType'] == 'VEG',
    rating: (j['rating'] as num).toDouble(),
    variants: (j['variants'] as List? ?? []).cast<Map<String, dynamic>>(),
    addons: (j['addons'] as List? ?? []).cast<Map<String, dynamic>>(),
  );
}

class HomeModel {
  const HomeModel(
    this.categories,
    this.recommended,
    this.popular,
    this.topRated,
    this.nearby,
    this.foods,
    this.previouslyOrdered,
    this.favorites,
    this.offers,
  );
  final List<CategoryModel> categories;
  final List<RestaurantModel> recommended, popular, topRated, favorites;
  final List<RestaurantModel> nearby;
  final List<FoodModel> foods, previouslyOrdered;
  final List<Map<String, dynamic>> offers;
  factory HomeModel.fromJson(Map<String, dynamic> j) => HomeModel(
    _list(j, 'categories', CategoryModel.fromJson),
    _list(j, 'recommended', RestaurantModel.fromJson),
    _list(j, 'popular', RestaurantModel.fromJson),
    _list(j, 'topRated', RestaurantModel.fromJson),
    (j['nearby'] as List? ?? [])
        .map(
          (e) => RestaurantModel.fromJson(
            (e as Map<String, dynamic>)['restaurant'] as Map<String, dynamic>,
          ),
        )
        .toList(),
    _list(j, 'popularFoods', FoodModel.fromJson),
    _list(j, 'previouslyOrdered', FoodModel.fromJson),
    _list(j, 'favoriteRestaurants', RestaurantModel.fromJson),
    (j['offers'] as List? ?? []).cast<Map<String, dynamic>>(),
  );
}

List<T> _list<T>(
  Map<String, dynamic> json,
  String key,
  T Function(Map<String, dynamic>) map,
) =>
    (json[key] as List? ?? [])
        .map((e) => map(e as Map<String, dynamic>))
        .toList();
