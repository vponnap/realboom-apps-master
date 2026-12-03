class DeliveryAssignment {
  const DeliveryAssignment({
    required this.id,
    required this.orderId,
    required this.orderNumber,
    required this.restaurantName,
    required this.pickupAddress,
    required this.deliveryAddress,
    required this.status,
    required this.earning,
    this.pickupLatitude,
    this.pickupLongitude,
    this.deliveryLatitude,
    this.deliveryLongitude,
    this.paymentType = 'PREPAID',
    this.codAmount = 0,
  });
  final String id,
      orderId,
      orderNumber,
      restaurantName,
      pickupAddress,
      deliveryAddress,
      status,
      paymentType;
  final num earning, codAmount;
  final double? pickupLatitude,
      pickupLongitude,
      deliveryLatitude,
      deliveryLongitude;
  factory DeliveryAssignment.fromJson(Map<String, dynamic> j) =>
      DeliveryAssignment(
        id: j['assignmentId']?.toString() ?? '',
        orderId: j['orderId']?.toString() ?? '',
        orderNumber: j['orderNumber']?.toString() ?? '',
        restaurantName: j['restaurantName']?.toString() ?? 'Restaurant',
        pickupAddress: j['pickupAddress']?.toString() ?? '',
        deliveryAddress: j['deliveryAddress']?.toString() ?? '',
        status: j['status']?.toString() ?? 'ASSIGNED',
        earning: j['driverEarning'] as num? ?? 0,
        paymentType: j['paymentType']?.toString() ?? 'PREPAID',
        codAmount: j['codAmount'] as num? ?? 0,
        pickupLatitude: (j['pickupLatitude'] as num?)?.toDouble(),
        pickupLongitude: (j['pickupLongitude'] as num?)?.toDouble(),
        deliveryLatitude: (j['deliveryLatitude'] as num?)?.toDouble(),
        deliveryLongitude: (j['deliveryLongitude'] as num?)?.toDouble(),
      );
}
