package com.fooddelivery.customer.customer.repository;

import com.fooddelivery.customer.customer.model.Customer;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CustomerRepository extends MongoRepository<Customer, String> {
  Optional<Customer> findByEmailIgnoreCase(String email);

  Optional<Customer> findByMobile(String mobile);

  boolean existsByEmailIgnoreCase(String email);

  boolean existsByMobile(String mobile);
}
