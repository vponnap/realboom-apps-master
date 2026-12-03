class CartItemModel {
  const CartItemModel({
    required this.foodItemId,
    required this.foodName,
    required this.quantity,
    required this.unitPrice,
    required this.itemTotal,
    this.imageUrl = '',
  });
  final String foodItemId, foodName, imageUrl;
  final int quantity;
  final num unitPrice, itemTotal;
  factory CartItemModel.fromJson(Map<String, dynamic> j) => CartItemModel(
    foodItemId: j['foodItemId'] as String,
    foodName: j['foodName'] as String,
    quantity: j['quantity'] as int,
    unitPrice: j['unitPrice'] as num,
    itemTotal: j['itemTotal'] as num,
    imageUrl: j['imageUrl'] as String? ?? '',
  );
}

class CartModel {
  const CartModel({
    required this.restaurantId,
    required this.items,
    required this.subtotal,
    required this.discount,
    required this.tax,
    required this.deliveryFee,
    required this.packingCharge,
    required this.platformFee,
    required this.grandTotal,
    this.couponCode,
  });
  final String? restaurantId, couponCode;
  final List<CartItemModel> items;
  final num subtotal,
      discount,
      tax,
      deliveryFee,
      packingCharge,
      platformFee,
      grandTotal;
  factory CartModel.fromJson(Map<String, dynamic> j) => CartModel(
    restaurantId: j['restaurantId'] as String?,
    items:
        (j['items'] as List)
            .map((e) => CartItemModel.fromJson(e as Map<String, dynamic>))
            .toList(),
    subtotal: j['subtotal'] as num,
    discount: j['discount'] as num,
    tax: j['tax'] as num,
    deliveryFee: j['deliveryFee'] as num,
    packingCharge: j['packingCharge'] as num,
    platformFee: j['platformFee'] as num,
    grandTotal: j['grandTotal'] as num,
    couponCode: j['couponCode'] as String?,
  );
}
