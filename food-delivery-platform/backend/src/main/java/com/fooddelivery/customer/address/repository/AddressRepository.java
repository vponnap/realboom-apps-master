package com.fooddelivery.customer.address.repository;

import com.fooddelivery.customer.address.model.Address;
import java.util.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AddressRepository extends MongoRepository<Address, String> {
  List<Address> findByCustomerId(String id);

  Optional<Address> findByAddressIdAndCustomerId(String addressId, String customerId);
}
