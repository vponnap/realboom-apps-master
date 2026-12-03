import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/network/dio_client.dart';

final splitFareRepositoryProvider = Provider<SplitFareRepository>((ref) {
  return SplitFareRepository(ref.watch(paymentServiceDioProvider));
});

class SplitFareRepository {
  SplitFareRepository(this._dio);

  final Dio _dio;

  /// POST /split-fare — create a new split fare request. Each member map must
  /// use 'phoneNumber'/'name' keys, matching Rider_PaymentService's
  /// SplitMemberDto exactly.
  Future<Map<String, dynamic>> createSplitRequest(
    String rideId,
    String initiatorUserId,
    List<Map<String, String>> members,
  ) async {
    final response = await _dio.post(
      PaymentServiceEndpoints.splitFare(),
      data: {
        'rideId': rideId,
        'initiatorUserId': initiatorUserId,
        'members': members,
      },
    );
    return _unwrapMap(response.data);
  }

  /// GET /split-fare/{splitId} — fetch current split status.
  Future<Map<String, dynamic>> getSplitStatus(String splitId) async {
    final response = await _dio.get(PaymentServiceEndpoints.splitFareStatus(splitId));
    return _unwrapMap(response.data);
  }

  /// POST /split-fare/{splitId}/participants/{participantOrder}/pay — mark a
  /// participant's share paid. participantOrder is the 0-based index into the
  /// split's participants list (as returned by createSplitRequest/getSplitStatus),
  /// not a phone number — Rider_PaymentService has no phone-based lookup here.
  Future<void> confirmParticipantPayment(String splitId, int participantOrder) async {
    await _dio.post(PaymentServiceEndpoints.splitFareParticipantPay(splitId, participantOrder));
  }

  // ── helpers ────────────────────────────────────────────────────────────────

  Map<String, dynamic> _unwrapMap(dynamic data) {
    if (data is Map && data.containsKey('object')) {
      final obj = data['object'];
      if (obj is Map) return Map<String, dynamic>.from(obj);
    }
    if (data is Map) return Map<String, dynamic>.from(data);
    return const {};
  }
}
