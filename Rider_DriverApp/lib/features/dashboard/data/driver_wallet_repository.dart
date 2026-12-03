import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/models/money.dart';
import '../../../core/network/dio_client.dart';

final driverWalletRepositoryProvider = Provider<DriverWalletRepository>((ref) {
  return DriverWalletRepository(ref.watch(walletServiceDioProvider));
});

/// The signed-in driver's credit balance on Rider_WalletService, where their share of wallet-paid rides lands.
class DriverWalletRepository {
  DriverWalletRepository(this._dio);

  final Dio _dio;

  /// GET /me; null when the balance can not be read, so the screen simply leaves it out.
  Future<Money?> fetchBalance() async {
    try {
      final response = await _dio.get<dynamic>(WalletServiceEndpoints.me());
      final body = response.data;
      final wallet = body is Map ? body['responseObject'] : null;
      final balance = wallet is Map ? wallet['balance'] : null;
      return Money.fromJson(balance);
    } on DioException {
      return null;
    }
  }
}
