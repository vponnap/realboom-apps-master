package com.fooddelivery.customer.search.service;

import static com.fooddelivery.customer.catalog.dto.CatalogDtos.FoodView;
import static com.fooddelivery.customer.catalog.dto.CatalogDtos.RestaurantView;
import static com.fooddelivery.customer.catalog.dto.CatalogDtos.SearchView;

import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.redis.RedisKeyPolicy;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class SearchService {
  private final CatalogService catalog;
  private final StringRedisTemplate redis;
  private final RedisKeyPolicy keys;

  public SearchService(CatalogService catalog, StringRedisTemplate redis, RedisKeyPolicy keys) {
    this.catalog = catalog;
    this.redis = redis;
    this.keys = keys;
  }

  public SearchView search(String query, String city) {
    String normalized = query.trim().toLowerCase();
    redis.opsForZSet().incrementScore(keys.popularSearches(city), normalized, 1);
    return catalog.search(normalized);
  }

  public List<String> suggestions(String query, String city) {
    SearchView result = search(query, city);
    return Stream.concat(
            result.restaurants().stream().map(RestaurantView::name),
            result.foods().stream().map(FoodView::name))
        .distinct()
        .limit(10)
        .toList();
  }

  public List<String> popular(String city) {
    var values = redis.opsForZSet().reverseRange(keys.popularSearches(city), 0, 9);
    return values == null ? List.of() : List.copyOf(values);
  }
}
