enum FcmMessageType {
  newRideRequest,
  rideAccepted,
  driverAssigned,
  driverArrived,
  rideStarted,
  rideCompleted,
  rideCancelledByCustomer,
  rideCancelledByDriver,
  chatMessage,
  callInvite,
  driverApproved,
  driverRejected,
  rideDisputeOpened,
  rideDisputeResolved,
  paymentCompleted,
  rideClosed,
  driverSubscriptionReminder,
  unknown;

  static FcmMessageType fromString(String? value) => switch (value) {
        'NEW_RIDE_REQUEST' => newRideRequest,
        'RIDE_ACCEPTED' => rideAccepted,
        'DRIVER_ASSIGNED' => driverAssigned,
        'DRIVER_ARRIVED' => driverArrived,
        'RIDE_STARTED' => rideStarted,
        'RIDE_COMPLETED' => rideCompleted,
        // BOOKING_CANCELLED / RIDE_CANCELLED are the contract's aliases of a cancelled ride.
        'RIDE_CANCELLED_BY_CUSTOMER' || 'RIDE_CANCELLED' || 'BOOKING_CANCELLED' => rideCancelledByCustomer,
        'RIDE_CANCELLED_BY_DRIVER' => rideCancelledByDriver,
        'CHAT_MESSAGE' => chatMessage,
        'CALL_INVITE' => callInvite,
        'DRIVER_APPROVED' || 'KYC_APPROVED' || 'ACCOUNT_ACTIVATED' =>
          driverApproved,
        'DRIVER_REJECTED' || 'KYC_REJECTED' || 'DOCS_REJECTED' =>
          driverRejected,
        'RIDE_DISPUTE_OPENED' => rideDisputeOpened,
        'RIDE_DISPUTE_RESOLVED' => rideDisputeResolved,
        'PAYMENT_COMPLETED' => paymentCompleted,
        'RIDE_CLOSED' => rideClosed,
        'DRIVER_SUBSCRIPTION_REMINDER' => driverSubscriptionReminder,
        // DRIVER_NEARBY and the waiting/early-drop pushes are customer-side: ignored here.
        _ => unknown,
      };
}
