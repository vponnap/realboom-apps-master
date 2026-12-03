package com.fooddelivery.customer.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

public interface PushNotificationGateway {
  void send(String customerId, String title, String message);

  @Component
  class FirebaseReadyGateway implements PushNotificationGateway {
    private static final Logger log = LoggerFactory.getLogger(FirebaseReadyGateway.class);
    private final boolean enabled;

    public FirebaseReadyGateway(@Value("${app.firebase.enabled:false}") boolean enabled) {
      this.enabled = enabled;
    }

    @Override
    public void send(String customerId, String title, String message) {
      if (!enabled) {
        log.debug("FCM disabled; notification retained for customerId={}", customerId);
        return;
      }
      // The durable Mongo notification and Kafka event are the delivery source. A Firebase Admin
      // adapter can replace this component once a service-account credential is configured.
      log.info("FCM adapter ready for customerId={}", customerId);
    }
  }
}
