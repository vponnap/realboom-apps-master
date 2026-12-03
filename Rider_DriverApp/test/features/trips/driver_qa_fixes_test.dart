import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/network/trip_action_outbox.dart';
import 'package:rider_driverapp/core/socket/ride_cancellation.dart';
import 'package:rider_driverapp/core/storage/bank_details_store.dart';
import 'package:rider_driverapp/features/auth/domain/auth_state.dart';
import 'package:rider_driverapp/features/notifications/data/notification_inbox_repository.dart';
import 'package:rider_driverapp/features/profile/data/payout_account_repository.dart';
import 'package:rider_driverapp/features/trips/data/customer_rating_repository.dart';
import 'package:rider_driverapp/features/trips/domain/booking_details.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../support/fake_http.dart';

void main() {
  group('Bookings newest first (item 9)', () {
    test('rides are ordered by createdAt descending, unknown dates last', () {
      final list = BookingList.fromRides([
        {'id': 'old', 'status': 'CLOSED', 'createdAt': '2026-11-01T10:00:00'},
        {'id': 'none', 'status': 'CLOSED'},
        {'id': 'new', 'status': 'CLOSED', 'createdAt': '2026-11-08T09:00:00'},
        {'id': 'mid', 'status': 'CLOSED', 'createdAt': '2026-11-05T12:30:00'},
      ]);
      expect(list.tripHistory.map((b) => b.rideId), ['new', 'mid', 'old', 'none']);
    });
  });

  group('Cash pending (item 11)', () {
    test('a PAYMENT_PENDING cash ride is cash-pending; card or settled rides are not', () {
      BookingDetails ride(String status, String method) =>
          BookingDetails.fromRideJson({'id': 'r', 'status': status, 'paymentMethod': method});
      expect(ride('PAYMENT_PENDING', 'Cash').isCashPaymentPending, isTrue);
      expect(ride('PAYMENT_PENDING', 'UPI').isCashPaymentPending, isTrue);
      expect(ride('PAYMENT_PENDING', 'CARD').isCashPaymentPending, isFalse);
      expect(ride('CLOSED', 'Cash').isCashPaymentPending, isFalse);
      expect(ride('PAYMENT_PENDING', 'Cash').isActive, isFalse);
    });
  });

  group('Customer cancellation (item 7)', () {
    test('cancellation event names, the driver own cancel excluded', () {
      expect(RideCancellationEvents.isCancellation('RIDE_CANCELLED'), isTrue);
      expect(RideCancellationEvents.isCancellation('BOOKING_CANCELLED'), isTrue);
      expect(RideCancellationEvents.isCancellation('RIDE_CANCELLED_BY_CUSTOMER'), isTrue);
      expect(RideCancellationEvents.isCancellation('ride_cancelled'), isTrue);
      expect(RideCancellationEvents.isCancellation('RIDE_CANCELLED_BY_DRIVER'), isFalse);
      expect(RideCancellationEvents.isCancellation('RIDE_STARTED'), isFalse);
      expect(RideCancellationEvents.isCancellation(null), isFalse);
    });

    test('self-cancelled rides are remembered', () {
      SelfCancelledRides.clear();
      SelfCancelledRides.mark('r1');
      expect(SelfCancelledRides.contains('r1'), isTrue);
      expect(SelfCancelledRides.contains('r2'), isFalse);
      SelfCancelledRides.clear();
    });

    test('the outbox drops only the cancelled ride actions', () async {
      SharedPreferences.setMockInitialValues({
        'trip_action_outbox_v1': jsonEncode([
          {'id': 'a', 'path': 'http://x/api/v1/ride/rides/r1/start', 'data': {}},
          {'id': 'b', 'path': 'http://x/api/v1/ride/rides/r2/complete', 'data': {}},
          {'id': 'c', 'path': 'http://x/api/v1/ride/rides/r1/complete', 'data': {}},
        ]),
      });
      final outbox = TripActionOutbox(fakeDio(FakeHttpAdapter((_) async => (200, null))));

      expect(await outbox.removeForRide('r1'), 2);

      final prefs = await SharedPreferences.getInstance();
      final left = jsonDecode(prefs.getString('trip_action_outbox_v1')!) as List;
      expect(left.map((e) => (e as Map)['id']), ['b']);
    });
  });

  group('Notifications inbox (item 4)', () {
    test('reads the NMS page; an empty or odd body is an empty inbox', () {
      final items = NotificationInboxRepository.parse({
        'success': true,
        'responseObject': {
          'content': [
            {'id': 'n1', 'title': 'Ride cancelled', 'message': 'The customer cancelled.', 'read': false, 'createdAt': '2026-11-08T10:00:00'},
          ],
        },
      });
      expect(items.single.title, 'Ride cancelled');
      expect(items.single.read, isFalse);
      expect(NotificationInboxRepository.parse({'success': true, 'responseObject': {'content': []}}), isEmpty);
      expect(NotificationInboxRepository.parse(null), isEmpty);
    });

    test('calls the caller own inbox path', () async {
      final adapter = FakeHttpAdapter((_) async => (200, {'success': true, 'responseObject': {'content': []}}));
      final items = await NotificationInboxRepository(fakeDio(adapter)).fetch();
      expect(items, isEmpty);
      expect(adapter.requests.single.path, '/in-app/notifications');
    });
  });

  group('Profile after an email sign-in (item 2)', () {
    test('mobile, email and date of birth come from the Dispatch profile', () {
      final user = DriverUser.fromJson({
        'id': 'd1',
        'name': 'Ravi',
        'phoneNumber': '+919876543210',
        'email': 'ravi@example.com',
        'dateOfBirth': '1990-04-07',
      });
      final state = AuthState(isAuthenticated: true, phone: '', user: user);
      expect(state.displayPhone, '+919876543210');
      expect(user.email, 'ravi@example.com');
      expect(user.dateOfBirth, '1990-04-07');
      expect(const AuthState(phone: '+911111111111').displayPhone, '+911111111111');
    });

    test('payout account: masked number shown, full number only sent on save', () async {
      late Map<String, dynamic> sent;
      final adapter = FakeHttpAdapter((o) async {
        if (o.method == 'PUT') sent = Map<String, dynamic>.from(o.data as Map);
        return (200, {
          'status': true,
          'object': {
            'accountHolderName': 'Ravi Kumar',
            'accountNumberMasked': 'XXXXXXXX9012',
            'accountNumberLast4': '9012',
            'ifscCode': 'HDFC0001234',
            'bankName': 'HDFC',
          },
        });
      });
      final repo = PayoutAccountRepository(fakeDio(adapter));

      final account = await repo.fetch('d1');
      expect(account!.toDisplayDetails().accountNumber, 'XXXXXXXX9012');
      expect(adapter.requests.single.path, '/v1/dispatch/drivers/d1/payout-account');

      await repo.save('d1', const BankDetails(
        accountHolderName: 'Ravi Kumar', accountNumber: '123456789012', ifscCode: 'hdfc0001234', bankName: ''));
      expect(sent, {'accountHolderName': 'Ravi Kumar', 'accountNumber': '123456789012', 'ifscCode': 'HDFC0001234'});
    });

    test('no account on the profile answers null', () async {
      final repo = PayoutAccountRepository(fakeDio(FakeHttpAdapter((_) async => (200, {'status': true, 'object': null}))));
      expect(await repo.fetch('d1'), isNull);
    });
  });

  group('Rate the rider (item 10)', () {
    test('saved, already rated, and a refusal with the server message', () async {
      var answer = (201, <String, Object>{'id': 'x'} as Object?);
      final adapter = FakeHttpAdapter((_) async => answer);
      final repo = CustomerRatingRepository(fakeDio(adapter));

      expect(await repo.submit(rideId: 'r1', rating: 5, comment: ' polite '), CustomerRatingOutcome.saved);
      expect(adapter.requests.last.path, '/v1/customer/rides/r1/customer-rating');
      expect(adapter.requests.last.data, {'rating': 5, 'comment': 'polite'});

      answer = (409, {'error': 'You have already rated this rider for this ride.'});
      expect(await repo.submit(rideId: 'r1', rating: 4), CustomerRatingOutcome.alreadyRated);

      answer = (409, {'error': 'You can rate the rider once the ride is completed.'});
      await expectLater(
        repo.submit(rideId: 'r1', rating: 4),
        throwsA(isA<CustomerRatingException>().having((e) => e.message, 'message', contains('once the ride is completed'))),
      );
    });
  });
}
