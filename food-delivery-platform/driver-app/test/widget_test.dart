import 'package:flutter_test/flutter_test.dart';
import 'package:food_delivery_driver/features/driver/driver_models.dart';

void main() {
  test('parses a delivery assignment from the backend response', () {
    final assignment = DeliveryAssignment.fromJson({
      'assignmentId': 'assignment-1',
      'orderId': 'order-1',
      'orderNumber': 'FD-1001',
      'restaurantName': 'Test Kitchen',
      'pickupAddress': 'Restaurant road',
      'deliveryAddress': 'Customer road',
      'status': 'ASSIGNED',
      'paymentType': 'PREPAID',
      'driverEarning': 40,
    });

    expect(assignment.id, 'assignment-1');
    expect(assignment.orderNumber, 'FD-1001');
    expect(assignment.status, 'ASSIGNED');
    expect(assignment.earning, 40);
  });
}
