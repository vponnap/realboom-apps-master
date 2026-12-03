import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../data/agent_feedback_repository.dart';
import '../domain/my_complaint.dart';

/// The member's own complaints, newest first as served.
final myComplaintsProvider = FutureProvider.autoDispose<List<MyComplaint>>((
  ref,
) {
  return ref.watch(agentFeedbackRepositoryProvider).mine();
});
