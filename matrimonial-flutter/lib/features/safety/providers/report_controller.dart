import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/report_repository.dart';
import '../domain/report.dart';

part 'report_controller.g.dart';

@riverpod
class ReportController extends _$ReportController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> submit({
    required String reportedProfileId,
    required ReportReason reason,
    String? notes,
  }) async {
    state = const AsyncLoading();
    try {
      await ref
          .read(reportRepositoryProvider)
          .submitReport(
            reportedProfileId: reportedProfileId,
            reason: reason,
            notes: notes,
          );
      // Guarded for the same reason DataExportController is: nothing watches
      // this autoDispose provider, so it is already disposed by the time the
      // submit returns, and an unguarded write threw right past the caller -
      // the report was filed but the confirmation snackbar never appeared.
      if (ref.mounted) state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      if (ref.mounted) state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
