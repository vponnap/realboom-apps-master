package com.fooddelivery.customer.delivery.repository;

import com.fooddelivery.customer.delivery.model.DeliveryTracking;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeliveryTrackingRepository extends MongoRepository<DeliveryTracking, String> {
  Optional<DeliveryTracking> findByOrderId(String orderId);
}
