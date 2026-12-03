/// Ride lifecycle frames (`/topic/rides/{id}`) and pushes the driver is told about besides the trip flow itself
/// (docs/RIDE_FLOW_FIXES_2026-11.md, section 3). Event names are wire values: never translate or rename them.
class RideLifecycleNotices {
  RideLifecycleNotices._();

  static const String disputeOpened = 'RIDE_DISPUTE_OPENED';
  static const String disputeResolved = 'RIDE_DISPUTE_RESOLVED';
  static const String paymentCompleted = 'PAYMENT_COMPLETED';
  static const String rideClosed = 'RIDE_CLOSED';

  static const Set<String> _all = {disputeOpened, disputeResolved, paymentCompleted, rideClosed};

  static bool handles(String event) => _all.contains(event);

  /// The title and body to show for [event], or null when it is shown nowhere (closing frames).
  static ({String title, String body})? textFor(String event) => switch (event) {
        disputeOpened => (title: 'Fare under review', body: 'Trip completed. Support will review the fare.'),
        disputeResolved => (title: 'Fare reviewed', body: 'Support has reviewed the fare of this trip.'),
        paymentCompleted => (title: 'Payment received', body: 'The payment for this trip is complete.'),
        _ => null,
      };
}
