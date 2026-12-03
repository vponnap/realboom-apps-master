package com.fooddelivery.customer.order.repository;

import com.fooddelivery.customer.order.model.Order;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface OrderRepository extends MongoRepository<Order, String> {
  Page<Order> findByCustomerIdOrderByCreatedAtDesc(String id, Pageable p);

  Optional<Order> findByOrderIdAndCustomerId(String orderId, String customerId);

  Optional<Order> findByCustomerIdAndIdempotencyKey(String customerId, String key);
}
