import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../core/network/api_exception.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/util/error_message.dart';
import '../../../core/widgets/premium_dialog.dart';
import '../../../l10n/generated/app_localizations.dart';
import '../../interest/providers/interest_providers.dart';
import '../domain/agent_request.dart';
import '../providers/engagement_providers.dart';

/// Withdraws a sent interest / agent request.
///
/// Self-service ([agentLed] false): withdraws straight away, exactly as the
/// plain withdraw always did. Agent-led: asks for confirmation first, and
/// explains with a snackbar when the server refuses because the agent already
/// started (INVALID_PROPOSAL) or the call fails otherwise. On success the
/// interest and agent-request providers are refreshed by the controller.
///
/// Returns true when the withdraw went through.
Future<bool> withdrawInterestOrAgentRequest(
  BuildContext context,
  WidgetRef ref, {
  required String interestId,
  required String receiverProfileId,
  required bool agentLed,
}) async {
  final controller = ref.read(interestActionControllerProvider.notifier);
  if (!agentLed) {
    return controller.withdrawById(interestId, receiverProfileId);
  }
  final l10n = AppLocalizations.of(context);
  final messenger = ScaffoldMessenger.of(context);
  final confirmed = await showPremiumConfirmDialog(
    context,
    icon: PhosphorIconsBold.userCircleCheck,
    title: l10n.agentWithdrawConfirmTitle,
    message: l10n.agentWithdrawConfirmMessage,
    confirmLabel: l10n.interestsWithdraw,
    cancelLabel: l10n.commonCancel,
    destructive: true,
  );
  if (confirmed != true) return false;
  final ok = await controller.withdrawById(interestId, receiverProfileId);
  if (ok) return true;
  final error = ref.read(interestActionControllerProvider).error;
  final message =
      error is ApiException && error.errorCode == ApiErrorCodes.invalidProposal
      ? l10n.errorAgentRequestStarted
      : error == null
      ? l10n.errorAgentRequestStarted
      : friendlyErrorMessage(error);
  messenger.showSnackBar(SnackBar(content: Text(message)));
  return false;
}

/// Action row for one agent request: a Withdraw button while it is still
/// REQUESTED, a "Contact your agent to cancel" hint once the agent has
/// started (IN_PROGRESS / MEETING / FAMILY_TALKS), nothing when it is over.
class AgentRequestWithdrawAction extends ConsumerWidget {
  const AgentRequestWithdrawAction({super.key, required this.request});

  final AgentRequest request;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context);
    switch (request.status) {
      case AgentRequestStatus.requested:
        final loading = ref.watch(interestActionControllerProvider).isLoading;
        return Align(
          alignment: AlignmentDirectional.centerEnd,
          child: TextButton(
            onPressed: loading
                ? null
                : () => withdrawInterestOrAgentRequest(
                    context,
                    ref,
                    interestId: request.id,
                    receiverProfileId: request.profileId,
                    agentLed: true,
                  ),
            child: Text(l10n.interestsWithdraw),
          ),
        );
      case AgentRequestStatus.inProgress:
      case AgentRequestStatus.meeting:
      case AgentRequestStatus.familyTalks:
        return Text(
          l10n.agentContactToCancel,
          style: TextStyle(color: context.palette.textMuted, fontSize: 12),
        );
      case AgentRequestStatus.married:
      case AgentRequestStatus.closed:
        return const SizedBox.shrink();
    }
  }
}
