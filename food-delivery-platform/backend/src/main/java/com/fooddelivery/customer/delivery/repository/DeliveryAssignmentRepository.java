package com.fooddelivery.customer.delivery.repository;

import com.fooddelivery.customer.delivery.model.DeliveryAssignment;
import java.util.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeliveryAssignmentRepository extends MongoRepository<DeliveryAssignment, String> {
  List<DeliveryAssignment> findByStatusAndDriverIdIsNull(DeliveryAssignment.Status status);

  List<DeliveryAssignment> findByStatusAndDriverId(
      DeliveryAssignment.Status status, String driverId);

  List<DeliveryAssignment> findByDriverIdOrderByAssignedAtDesc(String driverId);

  Optional<DeliveryAssignment> findFirstByOrderId(String orderId);

  Optional<DeliveryAssignment> findFirstByDriverIdAndStatusIn(
      String driverId, Collection<DeliveryAssignment.Status> statuses);
}
