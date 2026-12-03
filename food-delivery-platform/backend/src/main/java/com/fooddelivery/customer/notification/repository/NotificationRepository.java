package com.fooddelivery.customer.notification.repository;

import com.fooddelivery.customer.notification.model.Notification;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotificationRepository extends MongoRepository<Notification, String> {
  Page<Notification> findByCustomerIdOrderByCreatedAtDesc(String id, Pageable p);

  Optional<Notification> findByNotificationIdAndCustomerId(String id, String customer);

  List<Notification> findByCustomerIdAndReadFalse(String customer);
}
