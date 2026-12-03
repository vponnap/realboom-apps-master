package com.fooddelivery.customer.notification.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.notification.model.Notification;
import com.fooddelivery.customer.notification.repository.NotificationRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.time.Instant;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
  private final NotificationRepository repo;
  private final CurrentCustomer current;

  public NotificationController(NotificationRepository r, CurrentCustomer c) {
    repo = r;
    current = c;
  }

  @GetMapping
  ApiResponse<Page<NotificationView>> all(@RequestParam(defaultValue = "0") int page) {
    return ApiResponse.success(
        "Notifications loaded",
        repo.findByCustomerIdOrderByCreatedAtDesc(current.id(), PageRequest.of(page, 20))
            .map(NotificationView::of));
  }

  @PutMapping("/{id}/read")
  ApiResponse<Void> read(@PathVariable String id) {
    Notification n =
        repo.findByNotificationIdAndCustomerId(id, current.id())
            .orElseThrow(
                () ->
                    new BusinessException(
                        "NOTIFICATION_NOT_FOUND", "Notification not found", HttpStatus.NOT_FOUND));
    n.setRead(true);
    repo.save(n);
    return ApiResponse.success("Notification read", null);
  }

  @PutMapping("/read-all")
  ApiResponse<Void> allRead() {
    var values = repo.findByCustomerIdAndReadFalse(current.id());
    values.forEach(n -> n.setRead(true));
    repo.saveAll(values);
    return ApiResponse.success("Notifications read", null);
  }

  public record NotificationView(
      String notificationId,
      String title,
      String message,
      String type,
      String referenceId,
      boolean read,
      Instant createdAt) {
    static NotificationView of(Notification notification) {
      return new NotificationView(
          notification.getNotificationId(),
          notification.getTitle(),
          notification.getMessage(),
          notification.getType(),
          notification.getReferenceId(),
          notification.isRead(),
          notification.getCreatedAt());
    }
  }
}
