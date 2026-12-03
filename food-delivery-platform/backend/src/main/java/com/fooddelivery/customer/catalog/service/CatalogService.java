package com.fooddelivery.customer.catalog.service;

import static com.fooddelivery.customer.catalog.dto.CatalogDtos.*;

import com.fooddelivery.customer.category.model.Category;
import com.fooddelivery.customer.category.repository.CategoryRepository;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.favorite.model.Favorite;
import com.fooddelivery.customer.favorite.repository.FavoriteRepository;
import com.fooddelivery.customer.food.model.FoodItem;
import com.fooddelivery.customer.food.repository.FoodItemRepository;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.restaurant.repository.RestaurantRepository;
import com.fooddelivery.customer.review.repository.ReviewRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.geo.Metrics;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.NearQuery;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CatalogService {
  private final CategoryRepository categories;
  private final RestaurantRepository restaurants;
  private final FoodItemRepository foods;
  private final MongoTemplate mongo;
  private final ReviewRepository reviews;
  private final FavoriteRepository favorites;
  private final OrderRepository orders;
  private final CouponRepository coupons;
  private final CurrentCustomer current;

  public CatalogService(
      CategoryRepository c,
      RestaurantRepository r,
      FoodItemRepository f,
      MongoTemplate m,
      ReviewRepository reviewRepository,
      FavoriteRepository favorites,
      OrderRepository orders,
      CouponRepository coupons,
      CurrentCustomer current) {
    categories = c;
    restaurants = r;
    foods = f;
    mongo = m;
    reviews = reviewRepository;
    this.favorites = favorites;
    this.orders = orders;
    this.coupons = coupons;
    this.current = current;
  }

  public List<CategoryView> categories() {
    return categories.findByActiveTrueOrderByDisplayOrderAsc().stream()
        .map(this::category)
        .toList();
  }

  public CategoryView category(String id) {
    return category(
        categories
            .findById(id)
            .orElseThrow(() -> notFound("CATEGORY_NOT_FOUND", "Category not found")));
  }

  public Page<RestaurantView> restaurants(Pageable p) {
    return restaurants.findByActiveTrue(p).map(this::restaurant);
  }

  public Page<RestaurantView> restaurants(
      int page,
      int size,
      Double minimumRating,
      Boolean pureVeg,
      Integer maximumDeliveryTime,
      String cuisine,
      String sort) {
    Criteria criteria = Criteria.where("active").is(true);
    if (minimumRating != null) criteria = criteria.and("rating").gte(minimumRating);
    if (pureVeg != null) criteria = criteria.and("pureVeg").is(pureVeg);
    if (maximumDeliveryTime != null)
      criteria = criteria.and("deliveryTime").lte(maximumDeliveryTime);
    if (cuisine != null && !cuisine.isBlank())
      criteria =
          criteria
              .and("cuisineTypes")
              .regex("^" + java.util.regex.Pattern.quote(cuisine) + "$", "i");
    Query countQuery = Query.query(criteria);
    long total = mongo.count(countQuery, Restaurant.class);
    Sort ordering = restaurantSort(sort);
    Pageable pageable =
        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), ordering);
    Query query = Query.query(criteria).with(pageable);
    List<RestaurantView> content =
        mongo.find(query, Restaurant.class).stream().map(this::restaurant).toList();
    return new PageImpl<>(content, pageable, total);
  }

  private Sort restaurantSort(String sort) {
    return switch (sort == null ? "rating" : sort.toLowerCase()) {
      case "delivery_time" -> Sort.by(Sort.Direction.ASC, "deliveryTime");
      case "price_asc" -> Sort.by(Sort.Direction.ASC, "minimumOrderAmount");
      case "price_desc" -> Sort.by(Sort.Direction.DESC, "minimumOrderAmount");
      case "popularity" -> Sort.by(Sort.Direction.DESC, "totalRatings");
      default -> Sort.by(Sort.Direction.DESC, "rating");
    };
  }

  public RestaurantDetail restaurant(String id) {
    Restaurant r = restaurantEntity(id);
    return new RestaurantDetail(
        restaurant(r),
        foods.findByRestaurantIdAndAvailableTrue(id).stream().map(this::food).toList());
  }

  public List<FoodView> menu(String id) {
    restaurantEntity(id);
    return foods.findByRestaurantIdAndAvailableTrue(id).stream().map(this::food).toList();
  }

  public FoodDetail foodDetail(String id) {
    FoodItem item = foodEntity(id);
    return new FoodDetail(
        food(item),
        restaurant(restaurantEntity(item.getRestaurantId())),
        reviews.findByFoodItemIdOrderByCreatedAtDesc(id).stream()
            .filter(review -> review.getStatus() == null || "VISIBLE".equals(review.getStatus()))
            .map(
                r ->
                    new FoodReviewView(
                        r.getReviewId(), r.getRating(), r.getComment(), r.getImages()))
            .toList());
  }

  public List<RestaurantView> categoryRestaurants(String id) {
    Set<String> ids =
        foods.findByCategoryIdAndAvailableTrue(id).stream()
            .map(FoodItem::getRestaurantId)
            .collect(java.util.stream.Collectors.toSet());
    return restaurants.findAllById(ids).stream()
        .filter(Restaurant::isActive)
        .map(this::restaurant)
        .toList();
  }

  public List<FoodView> categoryFoods(String id) {
    return foods.findByCategoryIdAndAvailableTrue(id).stream().map(this::food).toList();
  }

  public HomeView home(Double latitude, Double longitude) {
    List<RestaurantView> popular =
        restaurants.findTop10ByActiveTrueOrderByRatingDesc().stream()
            .map(this::restaurant)
            .toList();
    List<FoodView> previous =
        orders.findByCustomerIdOrderByCreatedAtDesc(current.id(), PageRequest.of(0, 10)).stream()
            .flatMap(order -> order.getItems().stream())
            .map(item -> item.foodItemId())
            .distinct()
            .map(foods::findById)
            .flatMap(Optional::stream)
            .filter(FoodItem::isAvailable)
            .map(this::food)
            .toList();
    List<RestaurantView> favoriteRestaurants =
        restaurants
            .findAllById(
                favorites
                    .findByCustomerIdAndType(current.id(), Favorite.FavoriteType.RESTAURANT)
                    .stream()
                    .map(Favorite::getTargetId)
                    .toList())
            .stream()
            .filter(Restaurant::isActive)
            .map(this::restaurant)
            .toList();
    List<NearbyRestaurantView> nearby =
        latitude == null || longitude == null
            ? List.of()
            : nearby(latitude, longitude, 5).stream()
                .map(
                    value ->
                        new NearbyRestaurantView(
                            value.restaurant(),
                            value.distanceKm(),
                            value.deliveryEstimateMinutes()))
                .toList();
    return new HomeView(
        categories(),
        restaurants.findTop10ByActiveTrueAndFeaturedTrueOrderByRatingDesc().stream()
            .map(this::restaurant)
            .toList(),
        popular,
        popular,
        nearby,
        coupons.findByActiveTrue().stream()
            .map(
                coupon ->
                    new OfferView(
                        coupon.getCode(),
                        coupon.getDescription(),
                        coupon.getDiscountType().name(),
                        coupon.getDiscountValue(),
                        coupon.getMinimumOrder(),
                        coupon.getMaximumDiscount(),
                        coupon.getRestaurantId()))
            .toList(),
        foods.findTop10ByAvailableTrueAndRecommendedTrueOrderByRatingDesc().stream()
            .map(this::food)
            .toList(),
        previous,
        favoriteRestaurants);
  }

  public SearchView search(String q) {
    Pageable top = PageRequest.of(0, 20);
    String query = q.trim();
    List<CategoryView> cs =
        categories().stream()
            .filter(c -> c.name().toLowerCase().contains(query.toLowerCase()))
            .toList();
    return new SearchView(
        restaurants
            .findByActiveTrueAndNameContainingIgnoreCase(query, top)
            .map(this::restaurant)
            .getContent(),
        foods
            .findByAvailableTrueAndNameContainingIgnoreCase(query, top)
            .map(this::food)
            .getContent(),
        cs);
  }

  public List<NearbyRestaurant> nearby(double lat, double lng, double radiusKm) {
    NearQuery q =
        NearQuery.near(lng, lat, Metrics.KILOMETERS)
            .maxDistance(radiusKm)
            .spherical(true)
            .query(
                org.springframework.data.mongodb.core.query.Query.query(
                    org.springframework.data.mongodb.core.query.Criteria.where("active").is(true)));
    return mongo.geoNear(q, Restaurant.class).getContent().stream()
        .map(
            g ->
                new NearbyRestaurant(
                    restaurant(g.getContent()),
                    g.getDistance().getValue(),
                    g.getContent().getDeliveryTime()))
        .toList();
  }

  public record NearbyRestaurant(
      RestaurantView restaurant, double distanceKm, int deliveryEstimateMinutes) {}

  public Restaurant restaurantEntity(String id) {
    return restaurants
        .findById(id)
        .filter(Restaurant::isActive)
        .orElseThrow(() -> notFound("RESTAURANT_NOT_FOUND", "Restaurant not found"));
  }

  public FoodItem foodEntity(String id) {
    return foods
        .findById(id)
        .filter(FoodItem::isAvailable)
        .orElseThrow(() -> notFound("FOOD_NOT_FOUND", "Food item not found"));
  }

  private CategoryView category(Category c) {
    return new CategoryView(c.getCategoryId(), c.getName(), c.getDescription(), c.getImageUrl());
  }

  public RestaurantView restaurant(Restaurant r) {
    return new RestaurantView(
        r.getRestaurantId(),
        r.getName(),
        r.getDescription(),
        r.getLogo(),
        r.getCoverImage(),
        r.getAddress(),
        r.getCity(),
        r.getCuisineTypes(),
        r.getRating(),
        r.getDeliveryTime(),
        r.getDeliveryFee(),
        r.isCurrentlyOpen(),
        r.isPureVeg(),
        r.isFeatured());
  }

  public FoodView food(FoodItem f) {
    return new FoodView(
        f.getFoodItemId(),
        f.getRestaurantId(),
        f.getCategoryId(),
        f.getName(),
        f.getDescription(),
        f.getImageUrl(),
        f.getFoodType(),
        f.getPrice(),
        f.getDiscountPrice(),
        f.getRating(),
        f.isAvailable(),
        f.isRecommended(),
        f.isBestseller(),
        f.isCustomizable(),
        f.getVariants(),
        f.getAddons());
  }

  private BusinessException notFound(String code, String message) {
    return new BusinessException(code, message, HttpStatus.NOT_FOUND);
  }
}
