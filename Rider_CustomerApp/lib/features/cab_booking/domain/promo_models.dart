import '../../../core/money/money.dart';
import 'json_readers.dart';

class PromoValidationResult {
  final bool valid;
  final Money? discountAmount;
  final Money? finalAmount;
  final String message;
  final String promoCode;
  final String? discountType;

  /// A percentage when [discountType] is PERCENTAGE, otherwise a flat amount;
  /// kept as a plain number because its meaning depends on the type (a flat
  /// amount sent as the `{code, value}` object is read for its value).
  final double? discountValue;

  const PromoValidationResult({
    required this.valid,
    required this.discountAmount,
    required this.finalAmount,
    required this.message,
    required this.promoCode,
    this.discountType,
    this.discountValue,
  });

  factory PromoValidationResult.fromJson(Map<String, dynamic> json) {
    return PromoValidationResult(
      valid: json['valid'] as bool? ?? false,
      discountAmount: readMoney(json['discountAmount']),
      finalAmount: readMoney(json['finalAmount']),
      message: json['message'] as String? ?? '',
      promoCode: json['promoCode'] as String? ?? '',
      discountType: json['discountType'] as String?,
      discountValue: readAmount(json['discountValue']),
    );
  }
}
