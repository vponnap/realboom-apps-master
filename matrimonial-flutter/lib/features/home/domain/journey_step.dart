import '../../../l10n/generated/app_localizations.dart';
import '../../profile/domain/profile.dart';
import '../../profile/domain/profile_enums.dart';

/// Where the customer is in the matrimony journey, and the one thing worth
/// doing next.
///
/// The app already had every stage of that journey — register, get the profile
/// approved, search, shortlist, send an interest, match, message — but nothing
/// on screen said which stage you were at. A launcher grid tells you what
/// exists; it doesn't tell you what to do. This is the missing narration, and
/// it doubles as the thing that makes the flow legible in a client demo.
enum JourneyStage {
  settingUp,
  profileRejected,
  awaitingReview,
  completeProfile,
  replyToInterests,
  startConversation,
  sendFirstInterest,
  browsing,
}

class JourneyStep {
  const JourneyStep({
    required this.stage,
    required this.title,
    required this.message,
    required this.actionLabel,
    required this.route,
  });

  final JourneyStage stage;
  final String title;
  final String message;
  final String actionLabel;
  final String route;
}

/// Picks the single next step from real state, in priority order.
///
/// Order matters more than the copy does. A blocked profile outranks anything
/// the customer could do with it, and someone waiting on *their* reply outranks
/// going out to find more people — answering a person who already reached out
/// is both better manners and a better outcome than adding to the pile.
///
/// Deliberately returns exactly one step: a checklist of five things is the
/// same paralysis as no guidance at all.
JourneyStep resolveJourneyStep({
  required MyProfile? profile,
  required int pendingReceivedInterests,
  required int mutualMatches,
  required int sentInterests,
  required int conversations,
  required AppLocalizations l10n,
  bool chatAllowed = true,
}) {
  if (profile == null) {
    return JourneyStep(
      // Registration creates the profile server-side, so a signed-in member
      // with none is simply waiting for account setup to finish.
      stage: JourneyStage.settingUp,
      title: l10n.journeySettingUpTitle,
      message: l10n.journeySettingUpMessage,
      actionLabel: l10n.journeySettingUpAction,
      route: '/profile',
    );
  }

  if (profile.reviewStatus == ReviewStatus.rejected) {
    return JourneyStep(
      stage: JourneyStage.profileRejected,
      title: l10n.journeyRejectedTitle,
      message: l10n.journeyRejectedMessage,
      actionLabel: l10n.journeyRejectedAction,
      route: '/profile',
    );
  }

  // Under review, the customer genuinely cannot progress the funnel — so point
  // at the one thing that still moves: making the profile stronger for when it
  // does go live.
  if (profile.reviewStatus == ReviewStatus.pendingReview) {
    return JourneyStep(
      stage: JourneyStage.awaitingReview,
      title: l10n.journeyAwaitingReviewTitle,
      message: l10n.journeyAwaitingReviewMessage,
      actionLabel: l10n.journeyAwaitingReviewAction,
      route: '/profile',
    );
  }

  if (pendingReceivedInterests > 0) {
    return JourneyStep(
      stage: JourneyStage.replyToInterests,
      title: l10n.journeyReplyToInterestsTitle(pendingReceivedInterests),
      message: l10n.journeyReplyToInterestsMessage,
      actionLabel: l10n.journeyReplyToInterestsAction,
      route: '/interests',
    );
  }

  if (chatAllowed && mutualMatches > 0 && conversations == 0) {
    return JourneyStep(
      stage: JourneyStage.startConversation,
      title: l10n.journeyStartConversationTitle,
      message: l10n.journeyStartConversationMessage,
      actionLabel: l10n.journeyStartConversationAction,
      route: '/messages',
    );
  }

  if (profile.completionPercentage < 100) {
    return JourneyStep(
      stage: JourneyStage.completeProfile,
      title: l10n.journeyCompleteProfileTitle(profile.completionPercentage),
      message: l10n.journeyCompleteProfileMessage,
      actionLabel: l10n.journeyCompleteProfileAction,
      route: '/profile',
    );
  }

  if (sentInterests == 0) {
    return JourneyStep(
      stage: JourneyStage.sendFirstInterest,
      title: l10n.journeySendFirstInterestTitle,
      message: l10n.journeySendFirstInterestMessage,
      actionLabel: l10n.journeySendFirstInterestAction,
      route: '/search',
    );
  }

  return JourneyStep(
    stage: JourneyStage.browsing,
    title: l10n.journeyBrowsingTitle,
    message: l10n.journeyBrowsingMessage,
    actionLabel: l10n.journeyBrowsingAction,
    route: '/search',
  );
}

/// One milestone on the journey strip shown at the top of Home.
class JourneyMilestone {
  const JourneyMilestone({
    required this.label,
    required this.done,
    required this.current,
  });

  final String label;

  /// Reached and behind them.
  final bool done;

  /// The one they are working on now — exactly one milestone is current unless
  /// every one is done.
  final bool current;
}

/// The whole journey at a glance: which stages are behind the customer, which
/// one they are on, and what is still ahead.
///
/// This is the counterpart to [resolveJourneyStep] - that answers "what do I do
/// next", this answers "where am I". Both read the same state, so they can
/// never disagree with each other.
///
/// Milestones are cumulative and ordered: reaching a later one implies the
/// earlier ones, so a customer who is already chatting shows every earlier step
/// as done even if, say, their interest count was reset.
List<JourneyMilestone> resolveJourneyMilestones({
  required MyProfile? profile,
  required int sentInterests,
  required int mutualMatches,
  required int conversations,
  required AppLocalizations l10n,
  bool chatAllowed = true,
}) {
  final hasProfile = profile != null;
  final approved = profile?.reviewStatus == ReviewStatus.approved;
  final searching = sentInterests > 0;
  final matched = mutualMatches > 0;
  final talking = conversations > 0;

  // Later progress back-fills earlier steps - you cannot be talking to a match
  // without having been approved, whatever the individual counters say.
  final done = <bool>[
    hasProfile || approved || searching || matched || talking,
    approved || searching || matched || talking,
    searching || matched || talking,
    matched || talking,
    talking,
  ];
  final labels = [
    l10n.journeyMilestoneProfile,
    l10n.journeyMilestoneApproved,
    l10n.journeyMilestoneSearching,
    l10n.journeyMilestoneMatched,
    l10n.journeyMilestoneTalking,
  ];

  // Without direct chat (agent-led) the last milestone, "talking", can never
  // be reached, so the strip stops at "matched".
  final count = chatAllowed ? labels.length : labels.length - 1;
  final currentIndex = done.take(count).toList().indexWhere((d) => !d);
  return [
    for (var i = 0; i < count; i++)
      JourneyMilestone(
        label: labels[i],
        done: done[i],
        current: i == currentIndex,
      ),
  ];
}
