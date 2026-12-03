import 'package:dio/dio.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:rider_customerapp/core/constants/app_constants.dart';
import 'package:rider_customerapp/core/notifications/fcm_message_router.dart';
import 'package:rider_customerapp/core/notifications/fcm_message_type.dart';
import 'package:rider_customerapp/core/notifications/ride_lifecycle_alerts.dart';
import 'package:rider_customerapp/features/cab_booking/cab_booking_constants.dart';
import 'package:rider_customerapp/features/cab_booking/data/booking_repository.dart';
import 'package:rider_customerapp/features/cab_booking/domain/ride_waiting.dart';
import 'package:rider_customerapp/features/cab_booking/providers/booking_flow_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../features/wallet_credits/fake_http_adapter.dart';

void main() {
  group('FcmMessageType.fromString', () {
    test('maps the new ride events', () {
      expect(FcmMessageType.fromString('DRIVER_NEARBY'), FcmMessageType.driverNearby);
      expect(FcmMessageType.fromString('WAITING_CHARGE_STARTED'), FcmMessageType.waitingChargeStarted);
      expect(FcmMessageType.fromString('PAYMENT_PENDING'), FcmMessageType.paymentPending);
      expect(FcmMessageType.fromString('RIDE_CLOSED'), FcmMessageType.rideClosed);
      expect(FcmMessageType.fromString('RIDE_DISPUTE_OPENED'), FcmMessageType.rideDisputeOpened);
      expect(FcmMessageType.fromString('RIDE_DISPUTE_RESOLVED'), FcmMessageType.rideDisputeResolved);
    });

    test('aliases: DRIVER_ARRIVING = en route, BOOKING_CANCELLED = cancelled; case-insensitive; unknown stays unknown', () {
      expect(FcmMessageType.fromString('DRIVER_ARRIVING'), FcmMessageType.driverEnRoute);
      expect(FcmMessageType.fromString('BOOKING_CANCELLED'), FcmMessageType.rideCancelledByDriver);
      expect(FcmMessageType.fromString('driver_nearby'), FcmMessageType.driverNearby);
      expect(FcmMessageType.fromString('SOMETHING_NEW'), FcmMessageType.unknown);
      expect(FcmMessageType.fromString(null), FcmMessageType.unknown);
    });

    test('every lifecycle push named in the contract updates the booking flow', () {
      for (final type in [
        FcmMessageType.rideCompleted,
        FcmMessageType.paymentPending,
        FcmMessageType.paymentCompleted,
        FcmMessageType.rideClosed,
        FcmMessageType.earlyDropRequested,
        FcmMessageType.earlyDropAutoAccepted,
        FcmMessageType.rideDisputeOpened,
        FcmMessageType.rideDisputeResolved,
        FcmMessageType.driverNearby,
        FcmMessageType.waitingChargeStarted,
      ]) {
        expect(type.isRideLifecycleFrame, isTrue, reason: type.name);
      }
      expect(FcmMessageType.chatMessage.isRideLifecycleFrame, isFalse);
    });
  });

  group('rideLifecycleAlert', () {
    test('falls back to app copy built from the push data', () {
      final alert = rideLifecycleAlert(FcmMessageType.driverNearby, {'distanceMeters': '420'})!;
      expect(alert.title, RidePushStrings.driverNearbyTitle);
      expect(alert.body, contains('420 m'));
      expect(rideLifecycleAlert(FcmMessageType.paymentPending, {'finalFare': '250.00'})!.body, contains('₹250'));
      // The {code, value} amount, as a frame map or JSON-encoded in push data.
      expect(
          rideLifecycleAlert(FcmMessageType.paymentPending, {
            'finalFare': {'code': 'INR', 'value': 250.0}
          })!.body,
          contains('₹250'));
      expect(
          rideLifecycleAlert(FcmMessageType.paymentCompleted, {'finalFare': '{"code":"INR","value":180.0}'})!.body,
          contains('₹180'));
    });

    test("NMS's own text wins; types with their own notification get none", () {
      final alert = rideLifecycleAlert(FcmMessageType.rideClosed, {}, title: 'Closed!', body: 'Bye')!;
      expect((alert.title, alert.body), ('Closed!', 'Bye'));
      expect(rideLifecycleAlert(FcmMessageType.chatMessage, {}), isNull);
    });
  });

  group('FcmMessageRouter.handle', () {
    late ProviderContainer container;
    late Map<String, Object?> rideRead;
    late List<String> shown;
    late List<String?> opened;

    setUp(() {
      SharedPreferences.setMockInitialValues({});
      rideRead = {'id': 'r1', 'status': 'PAYMENT_PENDING', 'paymentMethod': 'CASH', 'finalFare': 250};
      final adapter = FakeHttpAdapter((o) {
        if (o.method == 'GET' && o.path.endsWith('/ride/rides/r1')) return FakeReply(200, rideRead);
        return const FakeReply(404, {});
      });
      final Dio dio = fakeDio(adapter);
      container = ProviderContainer(overrides: [
        bookingRepositoryProvider.overrideWithValue(
          BookingRepository(locationDio: dio, pricingDio: dio, rideDio: dio, customerServiceDio: dio),
        ),
      ]);
      shown = [];
      opened = [];
      FcmMessageRouter.container = container;
      FcmMessageRouter.showRideUpdate = ({required String title, required String body, String? rideId}) async {
        shown.add(title);
      };
      FcmMessageRouter.onRidePushOpened = opened.add;
    });

    tearDown(() {
      FcmMessageRouter.container = null;
      FcmMessageRouter.onRidePushOpened = null;
      container.dispose();
    });

    BookingFlowState flow() => container.read(bookingFlowProvider);

    RemoteMessage push(Map<String, String> data, {bool withNotification = false}) => RemoteMessage(
          data: {'entityType': 'RIDE', 'rideId': 'r1', ...data},
          notification: withNotification ? const RemoteNotification(title: 'From NMS', body: 'Body') : null,
        );

    test('PAYMENT_PENDING with the socket down moves a cold app to the payment state and notifies', () async {
      await FcmMessageRouter.handle(
        push({'type': 'PAYMENT_PENDING', 'finalFare': '250', 'paymentMethod': 'CASH'}),
        delivery: FcmDelivery.foreground,
      );
      expect(flow().rideId, 'r1');
      expect(flow().rideStatus, RideStatuses.paymentPending);
      expect(flow().finalAmount, 250);
      expect(flow().paymentMethod, 'Cash');
      expect(shown, [RidePushStrings.paymentPendingTitle]);
    });

    test('PAYMENT_COMPLETED then RIDE_CLOSED reach the closed state', () async {
      await FcmMessageRouter.handle(push({'type': 'PAYMENT_PENDING'}), delivery: FcmDelivery.foreground);
      rideRead = {...rideRead, 'status': 'PAYMENT_COMPLETED', 'paymentStatus': 'COMPLETED'};
      await FcmMessageRouter.handle(push({'type': 'PAYMENT_COMPLETED', 'finalFare': '250'}), delivery: FcmDelivery.foreground);
      expect(flow().rideStatus, RideStatuses.paymentCompleted);
      expect(flow().isRidePaid, isTrue);
      rideRead = {...rideRead, 'status': 'CLOSED'};
      await FcmMessageRouter.handle(push({'type': 'RIDE_CLOSED', 'finalFare': '250'}), delivery: FcmDelivery.foreground);
      expect(flow().rideStatus, RideStatuses.closed);
    });

    test('DRIVER_NEARBY sets the banner distance', () async {
      rideRead = {...rideRead, 'status': 'DRIVER_ARRIVING'};
      await FcmMessageRouter.handle(push({'type': 'DRIVER_NEARBY', 'distanceMeters': '420'}), delivery: FcmDelivery.foreground);
      expect(flow().driverNearbyMeters, 420);
      expect(shown, [RidePushStrings.driverNearbyTitle]);
    });

    test('dispute opened and resolved are kept with the outcome and final fare', () async {
      await FcmMessageRouter.handle(push({'type': 'PAYMENT_PENDING'}), delivery: FcmDelivery.foreground);
      await FcmMessageRouter.handle(
        push({'type': 'RIDE_DISPUTE_OPENED', 'reason': 'EARLY_DROP_TIMEOUT'}),
        delivery: FcmDelivery.foreground,
      );
      expect(flow().dispute!.isOpen, isTrue);
      expect(flow().dispute!.reason, 'EARLY_DROP_TIMEOUT');
      await FcmMessageRouter.handle(
        push({'type': 'RIDE_DISPUTE_RESOLVED', 'resolution': 'ADJUST', 'finalFare': '180'}),
        delivery: FcmDelivery.foreground,
      );
      expect(flow().dispute!.status, RideDisputeStatuses.resolvedAdjusted);
      expect(flow().dispute!.finalFare?.value, 180);
      expect(flow().finalAmount, 180);
    });

    test('background: the system shows a push with notification text; a data-only push gets a local one', () async {
      await FcmMessageRouter.handle(push({'type': 'RIDE_CLOSED'}, withNotification: true));
      expect(shown, isEmpty);
      await FcmMessageRouter.handle(push({'type': 'RIDE_CLOSED'}));
      expect(shown, [RidePushStrings.rideClosedTitle]);
    });

    test('a tapped ride push applies the state, shows nothing new and opens the ride', () async {
      rideRead = {...rideRead, 'status': 'EARLY_DROP_REQUESTED', 'earlyDropExpiresAt': '2026-11-08T10:03:00Z'};
      await FcmMessageRouter.handle(
        push({'type': 'EARLY_DROP_REQUESTED', 'earlyDropExpiresAt': '2026-11-08T10:03:00Z', 'finalFare': '250'},
            withNotification: true),
        delivery: FcmDelivery.opened,
      );
      expect(shown, isEmpty);
      expect(opened, ['r1']);
      expect(flow().earlyDrop?.expiresAt, DateTime.utc(2026, 11, 8, 10, 3));
    });
  });
}
