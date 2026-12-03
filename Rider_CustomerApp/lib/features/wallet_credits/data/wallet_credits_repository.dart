import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';
import '../domain/wallet_credits_exception.dart';
import '../domain/wallet_credits_models.dart';
import '../wallet_credits_constants.dart';

final walletCreditsRepositoryProvider = Provider<WalletCreditsRepository>((
  ref,
) {
  return WalletCreditsRepository(ref.watch(walletServiceDioProvider));
});

/// Read-only access to the signed-in customer's RealBoom credits on
/// Rider_WalletService. Uses the shared authenticated Dio (Bearer token from
/// the UAM session, refresh-and-retry on 401). Identity is the token's
/// subject: no user id is ever sent. Every failure surfaces as a
/// [WalletCreditsException].
class WalletCreditsRepository {
  WalletCreditsRepository(this._dio);

  final Dio _dio;

  /// GET /me — balance, held amount and per-app totals.
  Future<WalletSummary> getSummary() async {
    final obj = await _getObject(WalletServiceEndpoints.me());
    return WalletSummary.fromJson(obj);
  }

  /// GET /me/transactions — one page of the caller's ledger, newest first.
  Future<PageResult<EntryView>> getTransactions({
    String? app,
    String? direction,
    String? type,
    DateTime? from,
    DateTime? to,
    int page = 0,
    int size = WalletCreditsCodes.pageSize,
  }) async {
    final obj = await _getObject(
      WalletServiceEndpoints.myTransactions(),
      query: {
        if (app != null && app.isNotEmpty) WalletCreditsCodes.paramApp: app,
        if (direction != null && direction.isNotEmpty)
          WalletCreditsCodes.paramDirection: direction,
        if (type != null && type.isNotEmpty) WalletCreditsCodes.paramType: type,
        if (from != null)
          WalletCreditsCodes.paramFrom: from.toUtc().toIso8601String(),
        if (to != null)
          WalletCreditsCodes.paramTo: to.toUtc().toIso8601String(),
        WalletCreditsCodes.paramPage: page,
        WalletCreditsCodes.paramSize: size,
      },
    );
    return PageResult.fromJson(obj, EntryView.fromJson);
  }

  /// GET /me/transactions/{journalId} — one journal with its lots and allocations.
  Future<JournalDetail> getTransaction(String journalId) async {
    final obj = await _getObject(
      WalletServiceEndpoints.myTransaction(journalId),
    );
    return JournalDetail.fromJson(obj);
  }

  Future<Map<String, dynamic>> _getObject(
    String path, {
    Map<String, dynamic>? query,
  }) async {
    final Response<dynamic> response;
    try {
      response = await _dio.get<dynamic>(path, queryParameters: query);
    } on DioException catch (e) {
      throw mapError(e);
    }
    return unwrap(response.data, statusCode: response.statusCode);
  }

  /// Unwraps the `CommonResponseObject` envelope and returns its
  /// `responseObject` map, or throws when the envelope reports a failure.
  static Map<String, dynamic> unwrap(Object? body, {int? statusCode}) {
    if (body is! Map) {
      throw WalletCreditsException(
        WalletCreditsFailure.invalidResponse,
        statusCode: statusCode,
      );
    }
    final envelope = Map<String, dynamic>.from(body);
    if (envelope['success'] == false) {
      final code = envelope['errorCode']?.toString();
      throw WalletCreditsException(
        _failureFor(statusCode, code),
        errorCode: code,
        message: envelope['message']?.toString(),
        statusCode: statusCode,
      );
    }
    final obj = envelope['responseObject'];
    if (obj is! Map) {
      throw WalletCreditsException(
        WalletCreditsFailure.invalidResponse,
        statusCode: statusCode,
      );
    }
    return Map<String, dynamic>.from(obj);
  }

  /// Maps a transport/HTTP failure to a typed [WalletCreditsException],
  /// reading the envelope's `errorCode` when the body carries one (the
  /// gateway's own 503 fallback body has none; the status decides then).
  static WalletCreditsException mapError(DioException e) {
    switch (e.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.sendTimeout:
      case DioExceptionType.receiveTimeout:
      case DioExceptionType.connectionError:
        return WalletCreditsException(
          WalletCreditsFailure.unavailable,
          message: e.message,
        );
      default:
        break;
    }
    final status = e.response?.statusCode;
    final body = e.response?.data;
    String? code;
    String? message;
    if (body is Map) {
      code = body['errorCode']?.toString();
      message = body['message']?.toString();
    }
    if (status == null && e.type != DioExceptionType.badResponse) {
      return WalletCreditsException(
        WalletCreditsFailure.unavailable,
        message: e.message,
      );
    }
    return WalletCreditsException(
      _failureFor(status, code),
      errorCode: code,
      message: message ?? e.message,
      statusCode: status,
    );
  }

  static WalletCreditsFailure _failureFor(int? status, String? code) {
    if (code == WalletCreditsCodes.errorDownstreamUnavailable ||
        status == 502 ||
        status == 503 ||
        status == 504) {
      return WalletCreditsFailure.unavailable;
    }
    if (code == WalletCreditsCodes.errorNotFound || status == 404) {
      return WalletCreditsFailure.notFound;
    }
    if (code == WalletCreditsCodes.errorForbidden || status == 403) {
      return WalletCreditsFailure.forbidden;
    }
    if (status == 401) return WalletCreditsFailure.unauthorized;
    return WalletCreditsFailure.other;
  }
}
