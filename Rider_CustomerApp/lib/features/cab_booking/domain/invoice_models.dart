import '../../../core/money/money.dart';
import 'json_readers.dart';

class RideInvoice {
  const RideInvoice({
    required this.invoiceNumber,
    required this.rideId,
    required this.status,
    this.tripDate,
    this.completedAt,
    this.customerName,
    this.customerPhone,
    this.driverName,
    this.vehicleType,
    this.vehicleNumber,
    this.vehicleModel,
    this.pickupLocation,
    this.dropLocation,
    this.distanceKm = 0,
    this.fareAmount,
    this.tipAmount,
    this.waitingCharge,
    this.totalAmount,
    this.paymentMethod,
    this.paymentStatus,
  });

  final String invoiceNumber;
  final String rideId;
  final String status;
  final String? tripDate;
  final String? completedAt;
  final String? customerName;
  final String? customerPhone;
  final String? driverName;
  final String? vehicleType;
  final String? vehicleNumber;
  final String? vehicleModel;
  final String? pickupLocation;
  final String? dropLocation;
  final double distanceKm;
  final Money? fareAmount;
  final Money? tipAmount;

  /// Waiting charge inside the fare (null when none or not sent).
  final Money? waitingCharge;
  final Money? totalAmount;
  final String? paymentMethod;
  final String? paymentStatus;

  factory RideInvoice.fromJson(Map<String, dynamic> json) {
    double number(String key) => (json[key] as num?)?.toDouble() ?? 0;
    return RideInvoice(
      invoiceNumber: json['invoiceNumber']?.toString() ?? '',
      rideId: json['rideId']?.toString() ?? '',
      status: json['status']?.toString() ?? '',
      tripDate: json['tripDate']?.toString(),
      completedAt: json['completedAt']?.toString(),
      customerName: json['customerName']?.toString(),
      customerPhone: json['customerPhone']?.toString(),
      driverName: json['driverName']?.toString(),
      vehicleType: json['vehicleType']?.toString(),
      vehicleNumber: json['vehicleNumber']?.toString(),
      vehicleModel: json['vehicleModel']?.toString(),
      pickupLocation: json['pickupLocation']?.toString(),
      dropLocation: json['dropLocation']?.toString(),
      distanceKm: number('distanceKm'),
      fareAmount: readMoney(json['fareAmount']),
      tipAmount: readMoney(json['tipAmount']),
      waitingCharge: readMoney(json['waitingCharge']),
      totalAmount: readMoney(json['totalAmount']),
      paymentMethod: json['paymentMethod']?.toString(),
      paymentStatus: json['paymentStatus']?.toString(),
    );
  }
}
