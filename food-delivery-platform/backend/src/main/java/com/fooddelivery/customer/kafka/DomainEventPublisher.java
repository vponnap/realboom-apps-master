package com.fooddelivery.customer.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class DomainEventPublisher {
  private final KafkaTemplate<String, String> kafka;
  private final ObjectMapper json;

  public DomainEventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper json) {
    this.kafka = kafka;
    this.json = json;
  }

  public void paymentSucceeded(String customerId, String orderId, String paymentId) {
    DomainEvent event =
        new DomainEvent(
            UUID.randomUUID().toString(),
            "PAYMENT_SUCCESS",
            customerId,
            orderId,
            paymentId,
            Instant.now());
    publish("payment-success", orderId, event);
    publish("notification-events", customerId, event);
  }

  public void adminEvent(
      String type, String customerId, String orderId, String paymentId, String key) {
    DomainEvent event =
        new DomainEvent(
            UUID.randomUUID().toString(), type, customerId, orderId, paymentId, Instant.now());
    publish("admin-domain-events", key, event);
    // Admin broadcasts are already persisted and delivered directly by AdminService.
    if (customerId != null && !"NOTIFICATION".equals(type)) {
      publish("notification-events", customerId, event);
    }
  }

  private void publish(String topic, String key, DomainEvent event) {
    try {
      kafka.send(topic, key, json.writeValueAsString(event));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Unable to serialize domain event", exception);
    }
  }

  public record DomainEvent(
      String eventId,
      String type,
      String customerId,
      String orderId,
      String paymentId,
      Instant occurredAt) {}
}
