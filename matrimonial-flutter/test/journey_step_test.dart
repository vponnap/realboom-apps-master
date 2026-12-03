import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/features/home/domain/journey_step.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile.dart';
import 'package:pasupu_kunkuma_matrimony/features/profile/domain/profile_enums.dart';
import 'package:pasupu_kunkuma_matrimony/l10n/generated/app_localizations_en.dart';

final _l10n = AppLocalizationsEn();

MyProfile _profile({
  ReviewStatus reviewStatus = ReviewStatus.approved,
  int completionPercentage = 100,
}) => MyProfile(
  id: 'p1',
  fullName: 'Alice',
  gender: Gender.female,
  dateOfBirth: DateTime.utc(1996, 5, 20),
  maritalStatus: MaritalStatus.neverMarried,
  photoIds: const ['photo-1'],
  reviewStatus: reviewStatus,
  referralCode: 'ABC123',
  completionPercentage: completionPercentage,
);

JourneyStage stageFor({
  MyProfile? profile,
  int pendingReceivedInterests = 0,
  int mutualMatches = 0,
  int sentInterests = 1,
  int conversations = 1,
}) => resolveJourneyStep(
  profile: profile,
  pendingReceivedInterests: pendingReceivedInterests,
  mutualMatches: mutualMatches,
  sentInterests: sentInterests,
  conversations: conversations,
  l10n: _l10n,
).stage;

void main() {
  test('no profile comes before everything else', () {
    expect(
      stageFor(profile: null, pendingReceivedInterests: 3),
      JourneyStage.settingUp,
    );
  });

  /// A blocked profile outranks anything the customer could do with it.
  test('a rejected profile outranks waiting interests', () {
    expect(
      stageFor(
        profile: _profile(reviewStatus: ReviewStatus.rejected),
        pendingReceivedInterests: 5,
      ),
      JourneyStage.profileRejected,
    );
  });

  test('under review outranks an incomplete profile', () {
    expect(
      stageFor(
        profile: _profile(
          reviewStatus: ReviewStatus.pendingReview,
          completionPercentage: 40,
        ),
      ),
      JourneyStage.awaitingReview,
    );
  });

  /// Answering someone who already reached out beats going to find more people.
  test('replying to interests outranks completing the profile', () {
    expect(
      stageFor(
        profile: _profile(completionPercentage: 60),
        pendingReceivedInterests: 2,
      ),
      JourneyStage.replyToInterests,
    );
  });

  test('a match with no conversation outranks completing the profile', () {
    expect(
      stageFor(
        profile: _profile(completionPercentage: 60),
        mutualMatches: 1,
        conversations: 0,
      ),
      JourneyStage.startConversation,
    );
  });

  test('a match already being talked to is not surfaced again', () {
    expect(
      stageFor(profile: _profile(), mutualMatches: 1, conversations: 1),
      JourneyStage.browsing,
    );
  });

  test('an incomplete profile is next once nobody is waiting', () {
    expect(
      stageFor(profile: _profile(completionPercentage: 70)),
      JourneyStage.completeProfile,
    );
  });

  test('a complete profile that has sent nothing is pushed to search', () {
    expect(
      stageFor(profile: _profile(), sentInterests: 0),
      JourneyStage.sendFirstInterest,
    );
  });

  test('an active customer settles on browsing', () {
    expect(stageFor(profile: _profile()), JourneyStage.browsing);
  });

  /// Counts default to zero while their providers load, so the card must not
  /// announce that someone is waiting when it simply does not know yet.
  test('unknown counts never fabricate a waiting person', () {
    final stage = stageFor(profile: _profile(), sentInterests: 0);
    expect(stage, isNot(JourneyStage.replyToInterests));
    expect(stage, isNot(JourneyStage.startConversation));
  });

  test('every stage has copy and a route', () {
    for (final step in [
      resolveJourneyStep(
        profile: null,
        pendingReceivedInterests: 0,
        mutualMatches: 0,
        sentInterests: 0,
        conversations: 0,
        l10n: _l10n,
      ),
      resolveJourneyStep(
        profile: _profile(reviewStatus: ReviewStatus.rejected),
        pendingReceivedInterests: 0,
        mutualMatches: 0,
        sentInterests: 0,
        conversations: 0,
        l10n: _l10n,
      ),
      resolveJourneyStep(
        profile: _profile(),
        pendingReceivedInterests: 1,
        mutualMatches: 0,
        sentInterests: 0,
        conversations: 0,
        l10n: _l10n,
      ),
    ]) {
      expect(step.title, isNotEmpty);
      expect(step.message, isNotEmpty);
      expect(step.actionLabel, isNotEmpty);
      expect(step.route, startsWith('/'));
    }
  });

  test('one waiting person is phrased in the singular', () {
    final step = resolveJourneyStep(
      profile: _profile(),
      pendingReceivedInterests: 1,
      mutualMatches: 0,
      sentInterests: 1,
      conversations: 1,
      l10n: _l10n,
    );
    expect(step.title, 'Someone is waiting for your reply');
  });

  test('several waiting people are counted', () {
    final step = resolveJourneyStep(
      profile: _profile(),
      pendingReceivedInterests: 4,
      mutualMatches: 0,
      sentInterests: 1,
      conversations: 1,
      l10n: _l10n,
    );
    expect(step.title, '4 people are waiting for your reply');
  });

  _milestones();
}

void _milestones() {
  group('journey milestones', () {
    List<JourneyMilestone> resolve({
      MyProfile? profile,
      int sentInterests = 0,
      int mutualMatches = 0,
      int conversations = 0,
    }) => resolveJourneyMilestones(
      profile: profile,
      sentInterests: sentInterests,
      mutualMatches: mutualMatches,
      conversations: conversations,
      l10n: _l10n,
    );

    test('a brand new visitor is on the first step', () {
      final milestones = resolve();
      expect(milestones.first.current, isTrue);
      expect(milestones.every((m) => !m.done), isTrue);
    });

    test('a pending profile has Profile done and Approved current', () {
      final milestones = resolve(
        profile: _profile(reviewStatus: ReviewStatus.pendingReview),
      );
      expect(milestones[0].done, isTrue);
      expect(milestones[1].done, isFalse);
      expect(milestones[1].current, isTrue);
    });

    /// Later progress back-fills earlier steps - the strip must never show a
    /// gap, which would read as something having been skipped or undone.
    test('later progress back-fills every earlier step', () {
      final milestones = resolve(profile: _profile(), conversations: 1);
      expect(milestones.every((m) => m.done), isTrue);
      expect(milestones.where((m) => m.current), isEmpty);
    });

    test('exactly one step is current while the journey is unfinished', () {
      final milestones = resolve(profile: _profile(), sentInterests: 2);
      expect(milestones.where((m) => m.current).length, 1);
      expect(milestones[3].current, isTrue);
    });

    test('the strip always has the same five labels', () {
      expect(resolve().map((m) => m.label), [
        'Profile',
        'Approved',
        'Searching',
        'Matched',
        'Talking',
      ]);
    });
  });
}
