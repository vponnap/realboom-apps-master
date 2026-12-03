import 'package:flutter_test/flutter_test.dart';
import 'package:pasupu_kunkuma_matrimony/core/notifications/notification_target.dart';

/// The payload shapes are matrimonial-api's own: `InterestService` and
/// `MessagingService` always send `type` plus the counterpart's `profileId`
/// and `fullName`, with `interestId` or `conversationId` alongside.
void main() {
  group('notificationTargetFor', () {
    test('a new message opens the chat with that person', () {
      final target = notificationTargetFor({
        'type': 'NEW_MESSAGE',
        'conversationId': 'conv-1',
        'profileId': 'profile-9',
        'fullName': 'Meera',
      });

      expect(target.location, '/chat/profile-9');
      expect((target.extra as Map)['otherProfileName'], 'Meera');
    });

    test('a new interest opens the interests list, where it can be answered', () {
      final target = notificationTargetFor({
        'type': 'NEW_INTEREST',
        'interestId': 'int-1',
        'profileId': 'profile-3',
      });

      expect(target.location, '/interests');
    });

    test('an accepted interest and a new match open the other profile', () {
      expect(
        notificationTargetFor({
          'type': 'INTEREST_ACCEPTED',
          'profileId': 'profile-4',
        }).location,
        '/profile/profile-4',
      );
      expect(
        notificationTargetFor({
          'type': 'NEW_MATCH',
          'profileId': 'profile-5',
        }).location,
        '/profile/profile-5',
      );
    });

    test('a payload missing its profileId still lands somewhere useful', () {
      expect(
        notificationTargetFor({'type': 'NEW_MESSAGE'}).location,
        '/messages',
      );
      expect(
        notificationTargetFor({'type': 'NEW_MATCH'}).location,
        '/matches',
      );
    });

    test('an unknown or empty payload falls back to the inbox', () {
      expect(notificationTargetFor({}).location, '/notifications');
      expect(
        notificationTargetFor({'type': 'SOMETHING_NEW'}).location,
        '/notifications',
      );
    });
  });
}
