package com.fooddelivery.customer.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.kafka.DomainEventPublisher.DomainEvent;
import com.fooddelivery.customer.kafka.ProcessedEvent;
import com.fooddelivery.customer.kafka.ProcessedEventRepository;
import com.fooddelivery.customer.notification.model.Notification;
import com.fooddelivery.customer.notification.repository.NotificationRepository;
import java.time.Instant;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventConsumer {
  private final ObjectMapper json;
  private final NotificationRepository notifications;
  private final ProcessedEventRepository processedEvents;

  public NotificationEventConsumer(
      ObjectMapper json,
      NotificationRepository notifications,
      ProcessedEventRepository processedEvents) {
    this.json = json;
    this.notifications = notifications;
    this.processedEvents = processedEvents;
  }

  @KafkaListener(topics = "notification-events", groupId = "customer-notifications")
  public void consume(String payload) throws JsonProcessingException {
    DomainEvent event = json.readValue(payload, DomainEvent.class);
    if (processedEvents.existsById(event.eventId())) return;
    NotificationCopy copy = copyFor(event.type());
    Notification notification =
        notifications.save(
            Notification.builder()
                .customerId(event.customerId())
                .title(copy.title())
                .message(copy.message())
                .type(event.type())
                .referenceId(event.orderId())
                .build());
    processedEvents.save(
        ProcessedEvent.builder()
            .eventId(event.eventId())
            .consumer("customer-notifications")
            .processedAt(Instant.now())
            .build());
  }

  private NotificationCopy copyFor(String type) {
    return switch (type) {
      case "PAYMENT_SUCCESS" ->
          new NotificationCopy("Order placed", "Payment verified. Your order is now placed.");
      case "DELIVERY_ASSIGNED" ->
          new NotificationCopy(
              "Delivery partner assigned", "A delivery partner has been assigned to your order.");
      case "ORDER_STATUS_CHANGED" ->
          new NotificationCopy("Order status updated", "There is a new update on your order.");
      default -> new NotificationCopy("Order update", "There is a new update on your order.");
    };
  }

  private record NotificationCopy(String title, String message) {}
}
