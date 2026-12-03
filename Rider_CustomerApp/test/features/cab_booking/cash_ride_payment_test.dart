import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/theme/app_theme.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/booking_details.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/trip_status_helpers.dart';
import 'package:rider_customerapp/features/cab_booking/presentation/widgets/cash_payment_card.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';

import '../wallet_credits/fake_http_adapter.dart';

/// Ride service fake: GET /rides/{id} answers with the next queued RideResponse (bare, no envelope).
class _RideBackend {
  final List<Map<String, Object?>> rides = [];
  late final FakeHttpAdapter adapter = FakeHttpAdapter((o) {
    if (o.method == 'GET' && o.path.contains('/ride/rides/')) {
      return FakeReply(200, rides.length > 1 ? rides.removeAt(0) : rides.first);
    }
    return const FakeReply(404, {'status': false});
  });

  BookingRepository repository() {
    final Dio dio = fakeDio(adapter);
    return BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio);
  }
}

BookingDetails _ride(String status, {String? paymentStatus}) => BookingDetails.fromJson({
      'id': 'r1',
      'status': status,
      'paymentMethod': 'Cash',
      'finalFare': 250,
      if (paymentStatus != null) 'paymentStatus': paymentStatus,
    });

Widget _host(Widget child) => MaterialApp(
      theme: ThemeData(extensions: [AppTheme.paletteFor(AppThemeStyle.railConnect, Brightness.light)]),
      home: Scaffold(body: child),
    );

void main() {
  group('BookingDetails payment fields', () {
    test('parses paymentStatus and derives paid / payment due', () {
      final pending = _ride('PAYMENT_PENDING', paymentStatus: 'PENDING');
      expect(pending.paymentStatus, 'PENDING');
      expect(pending.isPaid, isFalse);
      expect(pending.isPaymentDue, isTrue);
      expect(pending.isActive, isFalse, reason: 'a finished trip waiting for payment is not an upcoming trip');

      expect(_ride('CLOSED').isPaid, isTrue);
      expect(_ride('PAYMENT_COMPLETED').isPaid, isTrue);
      expect(_ride('PAYMENT_PENDING', paymentStatus: 'completed').isPaid, isTrue);
      expect(_ride('PAYMENT_PENDING', paymentStatus: 'COMPLETED').isPaymentDue, isFalse);
    });
  });

  group('ride status ranks after the trip', () {
    test('PAYMENT_PENDING then CLOSED ends CLOSED and paid', () {
      final flow = BookingFlowNotifier(_RideBackend().repository());
      flow.restoreBooking(_ride('PAYMENT_PENDING', paymentStatus: 'PENDING'));
      expect(flow.state.isRidePaid, isFalse);

      flow.reconcileRideStatus(_ride('CLOSED', paymentStatus: 'COMPLETED'));
      expect(flow.state.rideStatus, RideStatuses.closed);
      expect(flow.state.paymentStatus, 'COMPLETED');
      expect(flow.state.isRidePaid, isTrue);
    });

    test('a late PAYMENT_PENDING or ride_completed push never moves a CLOSED ride back', () {
      final flow = BookingFlowNotifier(_RideBackend().repository());
      flow.restoreBooking(_ride('CLOSED', paymentStatus: 'COMPLETED'));

      flow.reconcileRideStatus(_ride('PAYMENT_PENDING'));
      expect(flow.state.rideStatus, RideStatuses.closed);

      flow.handleRideEvent({'event': 'ride_completed', 'rideId': 'r1'});
      expect(flow.state.rideStatus, RideStatuses.closed);
      expect(flow.state.isRidePaid, isTrue);
    });

    test('PAYMENT_FAILED can still progress to PAYMENT_COMPLETED and CLOSED', () {
      final flow = BookingFlowNotifier(_RideBackend().repository());
      flow.restoreBooking(_ride('PAYMENT_PENDING'));
      flow.reconcileRideStatus(_ride('PAYMENT_FAILED', paymentStatus: 'FAILED'));
      expect(flow.state.rideStatus, RideStatuses.paymentFailed);
      expect(flow.state.isRidePaid, isFalse);

      flow.reconcileRideStatus(_ride('PAYMENT_COMPLETED', paymentStatus: 'COMPLETED'));
      expect(flow.state.rideStatus, RideStatuses.paymentCompleted);
      expect(flow.state.isRidePaid, isTrue);

      flow.reconcileRideStatus(_ride('CLOSED', paymentStatus: 'COMPLETED'));
      expect(flow.state.rideStatus, RideStatuses.closed);
    });

    test('same status with newer payment facts updates paymentStatus only', () {
      final flow = BookingFlowNotifier(_RideBackend().repository());
      flow.restoreBooking(_ride('PAYMENT_PENDING', paymentStatus: 'PENDING'));
      flow.reconcileRideStatus(_ride('PAYMENT_PENDING', paymentStatus: 'COMPLETED'));
      expect(flow.state.rideStatus, RideStatuses.paymentPending);
      expect(flow.state.isRidePaid, isTrue);
    });

    test('refreshRideStatus re-reads the ride (bare RideResponse) and reconciles it', () async {
      final backend = _RideBackend()
        ..rides.add({'id': 'r1', 'status': 'CLOSED', 'paymentStatus': 'COMPLETED', 'paymentMethod': 'Cash'});
      final flow = BookingFlowNotifier(backend.repository());
      flow.restoreBooking(_ride('PAYMENT_PENDING'));

      await flow.refreshRideStatus();

      expect(backend.adapter.requests.single.path, endsWith('/ride/rides/r1'));
      expect(flow.state.rideStatus, RideStatuses.closed);
      expect(flow.state.isRidePaid, isTrue);
    });
  });

  group('RideStatuses sets', () {
    test('only CLOSED and the failure endings stop polling and socket listening', () {
      expect(RideStatuses.ended, isNot(contains(RideStatuses.paymentPending)));
      expect(RideStatuses.ended, isNot(contains(RideStatuses.rideCompleted)));
      expect(RideStatuses.ended, isNot(contains(RideStatuses.paymentCompleted)));
      expect(RideStatuses.ended, containsAll([RideStatuses.closed, RideStatuses.cancelled]));
      expect(RideStatuses.tripFinished, contains(RideStatuses.paymentFailed));
    });
  });

  group('CashPaymentCard', () {
    testWidgets('asks the customer to pay while the cash is not confirmed', (tester) async {
      await tester.pumpWidget(_host(const CashPaymentCard(amount: 250, paid: false)));
      expect(find.text(CashPaymentStrings.payInCashTitle('₹250')), findsOneWidget);
      expect(find.text(CashPaymentStrings.paidInCashTitle), findsNothing);
    });

    testWidgets('shows Paid in cash once the driver confirmed', (tester) async {
      await tester.pumpWidget(_host(const CashPaymentCard(amount: 250, paid: true)));
      expect(find.text(CashPaymentStrings.paidInCashTitle), findsOneWidget);
      expect(find.text(CashPaymentStrings.paidInCashBody('₹250')), findsOneWidget);
      expect(find.byIcon(Icons.check_circle_rounded), findsOneWidget);
    });
  });

  group('My Trips filters', () {
    final trips = [
      _ride('DRIVER_ASSIGNED'),
      _ride('RIDE_STARTED'),
      _ride('RIDE_COMPLETED'),
      _ride('PAYMENT_PENDING'),
      _ride('PAYMENT_FAILED'),
      _ride('PAYMENT_COMPLETED'),
      _ride('CLOSED'),
      _ride('CANCELLED'),
    ];

    List<String> statuses(String filter) => tripsForFilter(trips, filter).map((t) => t.status).toList();

    test('Upcoming holds only rides still ahead or in progress', () {
      expect(statuses(TripFilters.upcoming), ['DRIVER_ASSIGNED', 'RIDE_STARTED']);
    });

    test('Completed holds every finished trip, payment pending included', () {
      expect(statuses(TripFilters.completed),
          ['RIDE_COMPLETED', 'PAYMENT_PENDING', 'PAYMENT_FAILED', 'PAYMENT_COMPLETED', 'CLOSED']);
    });

    test('Cancelled and All', () {
      expect(statuses(TripFilters.cancelled), ['CANCELLED']);
      expect(statuses(TripFilters.all), hasLength(trips.length));
    });

    test('labels and colours', () {
      expect(tripStatusLabel('CLOSED'), TripStatusStrings.completed);
      expect(tripStatusLabel('PAYMENT_COMPLETED'), TripStatusStrings.completed);
      expect(tripStatusLabel('PAYMENT_PENDING'), TripStatusStrings.paymentPending);
      expect(tripStatusLabel('PAYMENT_FAILED'), TripStatusStrings.paymentFailed);
      expect(tripStatusLabel('DRIVER_AT_PICKUP'), 'Driver At Pickup');
      expect(tripStatusColor('CLOSED'), tripStatusColor('RIDE_COMPLETED'));
      expect(tripStatusColor('PAYMENT_PENDING'), isNot(tripStatusColor('CLOSED')));
      expect(tripStatusColor('CANCELLED'), isNot(tripStatusColor('CLOSED')));
    });
  });
}
