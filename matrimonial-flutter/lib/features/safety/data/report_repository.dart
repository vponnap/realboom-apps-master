import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';
import '../domain/report.dart';

final reportRepositoryProvider = Provider<ReportRepository>((ref) {
  return ReportRepository(ref.watch(dioProvider));
});

class ReportRepository {
  ReportRepository(this._dio);

  final Dio _dio;

  /// One-way submission — there is no customer-facing endpoint to list a
  /// user's own past reports or their resolution status.
  Future<void> submitReport({
    required String reportedProfileId,
    required ReportReason reason,
    String? notes,
  }) {
    return guardApi(
      () => _dio.post(
        '/reports',
        data: {
          'reportedProfileId': reportedProfileId,
          'reason': reason.apiValue,
          if (notes != null && notes.trim().isNotEmpty) 'notes': notes.trim(),
        },
      ),
    );
  }
}
