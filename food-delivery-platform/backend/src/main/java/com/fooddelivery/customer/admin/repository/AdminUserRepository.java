package com.fooddelivery.customer.admin.repository;

import com.fooddelivery.customer.admin.model.AdminUser;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AdminUserRepository extends MongoRepository<AdminUser, String> {
  Optional<AdminUser> findByEmailIgnoreCase(String email);

  Optional<AdminUser> findByMobile(String mobile);

  boolean existsByEmailIgnoreCase(String email);

  boolean existsByMobile(String mobile);
}
