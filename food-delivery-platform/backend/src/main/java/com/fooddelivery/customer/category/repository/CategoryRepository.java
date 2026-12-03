package com.fooddelivery.customer.category.repository;

import com.fooddelivery.customer.category.model.Category;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CategoryRepository extends MongoRepository<Category, String> {
  List<Category> findByActiveTrueOrderByDisplayOrderAsc();
}
