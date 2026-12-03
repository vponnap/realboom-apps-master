import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/storage/bank_details_store.dart';

final payoutAccountRepositoryProvider = Provider<PayoutAccountRepository>((ref) {
  return PayoutAccountRepository(ref.watch(dispatchServiceDioProvider));
});

/// The payout bank account as Rider_DispatchService keeps it on the driver profile. The full account number never
/// comes back: only [accountNumberMasked] and [accountNumberLast4].
class PayoutAccount {
  const PayoutAccount({
    required this.accountHolderName,
    required this.accountNumberMasked,
    required this.ifscCode,
    this.accountNumberLast4,
    this.bankName,
    this.upiId,
  });

  factory PayoutAccount.fromJson(Map<String, dynamic> json) => PayoutAccount(
        accountHolderName: json['accountHolderName']?.toString() ?? '',
        accountNumberMasked: json['accountNumberMasked']?.toString() ?? '',
        accountNumberLast4: json['accountNumberLast4']?.toString(),
        ifscCode: json['ifscCode']?.toString() ?? '',
        bankName: json['bankName']?.toString(),
        upiId: _nonEmpty(json['upiId']),
      );

  static String? _nonEmpty(Object? value) {
    final text = value?.toString().trim() ?? '';
    return text.isEmpty ? null : text;
  }

  final String accountHolderName;
  final String accountNumberMasked;
  final String? accountNumberLast4;
  final String ifscCode;
  final String? bankName;

  /// The driver's own UPI id (returned unmasked: it is meant to be shared); null when none is set. A cash ride's trip
  /// summary shows it as a QR code so the rider can pay the fare straight to the driver.
  final String? upiId;

  /// What the bank-details screen shows: the server's account, with the number masked.
  BankDetails toDisplayDetails() => BankDetails(
        accountHolderName: accountHolderName,
        accountNumber: accountNumberMasked,
        ifscCode: ifscCode,
        bankName: bankName ?? '',
      );
}

/// GET/PUT `/dispatch/drivers/{driverId}/payout-account` (envelope `{status, object}`; `object` is null when no account
/// is on file). Registration (onboarding) stores the account given on the form, so it shows after any sign-in method.
class PayoutAccountRepository {
  PayoutAccountRepository(this._dio);

  final Dio _dio;

  Future<PayoutAccount?> fetch(String driverId) async {
    final response = await _dio.get<dynamic>(DispatchServiceEndpoints.driverPayoutAccount(driverId));
    return _parse(response.data);
  }

  Future<PayoutAccount?> save(String driverId, BankDetails details) async {
    final response = await _dio.put<dynamic>(DispatchServiceEndpoints.driverPayoutAccount(driverId), data: {
      'accountHolderName': details.accountHolderName.trim(),
      'accountNumber': details.accountNumber.trim(),
      'ifscCode': details.ifscCode.trim().toUpperCase(),
      if (details.bankName.trim().isNotEmpty) 'bankName': details.bankName.trim(),
    });
    return _parse(response.data);
  }

  /// Sets ([upiId] given) or clears ([upiId] null) the UPI id. With an account on the profile ([current]) the account
  /// number is left out, so the server keeps the stored one (the app only knows it masked). With none yet, [device]
  /// (the full details remembered on this device) creates the account; without either it throws [StateError].
  Future<PayoutAccount?> saveUpiId(
    String driverId, {
    required String? upiId,
    PayoutAccount? current,
    BankDetails? device,
  }) async {
    final Map<String, dynamic> body;
    if (current != null) {
      body = {
        'accountHolderName': current.accountHolderName.trim(),
        'ifscCode': current.ifscCode.trim().toUpperCase(),
        if ((current.bankName ?? '').trim().isNotEmpty) 'bankName': current.bankName!.trim(),
        'upiId': upiId,
      };
    } else if (device != null && device.accountHolderName.isNotEmpty && device.accountNumber.isNotEmpty &&
        device.ifscCode.isNotEmpty) {
      body = {
        'accountHolderName': device.accountHolderName.trim(),
        'accountNumber': device.accountNumber.trim(),
        'ifscCode': device.ifscCode.trim().toUpperCase(),
        if (device.bankName.trim().isNotEmpty) 'bankName': device.bankName.trim(),
        'upiId': upiId,
      };
    } else {
      throw StateError('No payout account to attach the UPI ID to');
    }
    final response = await _dio.put<dynamic>(DispatchServiceEndpoints.driverPayoutAccount(driverId), data: body);
    return _parse(response.data);
  }

  static PayoutAccount? _parse(Object? body) {
    if (body is! Map) return null;
    final object = body['object'];
    return object is Map ? PayoutAccount.fromJson(Map<String, dynamic>.from(object)) : null;
  }
}

/// The bank details to show: the account stored on the driver profile, else what this device remembers (an account
/// typed at a payout before the profile could hold one). A failed lookup falls back to the device copy.
Future<BankDetails> loadDisplayBankDetails({
  required PayoutAccountRepository repository,
  required BankDetailsStore store,
  required String driverId,
}) async {
  try {
    final account = await repository.fetch(driverId);
    if (account != null) return account.toDisplayDetails();
  } catch (_) {
    // Offline or not allowed: the device copy below.
  }
  return store.load();
}
