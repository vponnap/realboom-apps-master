/// How this deployment lets members engage with each other.
enum EngagementMode { selfService, agentLed }

/// `GET /engagement-policy`. SELF_SERVICE is today's behaviour (everything
/// allowed); AGENT_LED routes introductions through the member's agent, so
/// direct chat, contact disclosure and personal-detail edits are switched off.
class EngagementPolicy {
  const EngagementPolicy({
    required this.mode,
    this.operatingModel,
    required this.directInterestAllowed,
    required this.chatAllowed,
    required this.contactDisclosureAllowed,
    required this.personalDetailsEditable,
  });

  /// The fallback when the policy is unknown (loading, offline, old server):
  /// everything allowed, so the app behaves exactly as before.
  static const EngagementPolicy selfService = EngagementPolicy(
    mode: EngagementMode.selfService,
    directInterestAllowed: true,
    chatAllowed: true,
    contactDisclosureAllowed: true,
    personalDetailsEditable: true,
  );

  final EngagementMode mode;
  final String? operatingModel;
  final bool directInterestAllowed;
  final bool chatAllowed;
  final bool contactDisclosureAllowed;
  final bool personalDetailsEditable;

  bool get isAgentLed => mode == EngagementMode.agentLed;

  factory EngagementPolicy.fromJson(Map<String, dynamic> json) {
    final agentLed = json['mode'] == 'AGENT_LED';
    return EngagementPolicy(
      mode: agentLed ? EngagementMode.agentLed : EngagementMode.selfService,
      operatingModel: json['operatingModel'] as String?,
      directInterestAllowed:
          json['directInterestAllowed'] as bool? ?? !agentLed,
      chatAllowed: json['chatAllowed'] as bool? ?? !agentLed,
      contactDisclosureAllowed:
          json['contactDisclosureAllowed'] as bool? ?? !agentLed,
      personalDetailsEditable:
          json['personalDetailsEditable'] as bool? ?? !agentLed,
    );
  }
}
