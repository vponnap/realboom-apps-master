package com.fooddelivery.customer.payment.repository;

import com.fooddelivery.customer.payment.model.Payment;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PaymentRepository extends MongoRepository<Payment, String> {
  Optional<Payment> findByInternalOrderId(String id);

  Optional<Payment> findByRazorpayOrderId(String id);

  Page<Payment> findByCustomerIdOrderByCreatedAtDesc(String id, Pageable p);
}
