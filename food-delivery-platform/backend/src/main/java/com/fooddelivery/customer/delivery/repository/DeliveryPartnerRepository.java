package com.fooddelivery.customer.delivery.repository;

import com.fooddelivery.customer.admin.model.DeliveryPartner;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeliveryPartnerRepository extends MongoRepository<DeliveryPartner, String> {
  Optional<DeliveryPartner> findByMobile(String mobile);
}
