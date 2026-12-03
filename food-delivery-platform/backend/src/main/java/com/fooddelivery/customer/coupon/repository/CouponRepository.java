package com.fooddelivery.customer.coupon.repository;

import com.fooddelivery.customer.coupon.model.Coupon;
import java.util.*;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

public interface CouponRepository extends MongoRepository<Coupon, String> {
  Optional<Coupon> findByCodeIgnoreCaseAndActiveTrue(String code);

  List<Coupon> findByActiveTrue();

  @Query("{'active': true, '$or': [{'restaurantId': ?0}, {'restaurantId': null}]}")
  List<Coupon> findOffersForRestaurant(String restaurantId);
}
