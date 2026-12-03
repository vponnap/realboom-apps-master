package com.railcab.franchise.domain.subscription;

/** Port: tells a driver their paid period ends tomorrow (through NMS). Best effort: a message that cannot be sent is logged and dropped. */
public interface SubscriptionReminderNotifier {

    void periodEnding(DriverSubscription subscription, DriverSubscriptionPlan renewalPlan);
}
