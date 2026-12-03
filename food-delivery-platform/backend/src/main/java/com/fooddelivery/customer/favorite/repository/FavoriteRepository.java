package com.fooddelivery.customer.favorite.repository;

import com.fooddelivery.customer.favorite.model.Favorite;
import java.util.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface FavoriteRepository extends MongoRepository<Favorite, String> {
  List<Favorite> findByCustomerIdAndType(String id, Favorite.FavoriteType type);

  Optional<Favorite> findByCustomerIdAndTargetIdAndType(
      String customer, String target, Favorite.FavoriteType type);
}
