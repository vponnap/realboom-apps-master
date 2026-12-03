package com.fooddelivery.customer.admin.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.admin.model.Refund;
import com.fooddelivery.customer.customer.model.AccountStatus;
import com.fooddelivery.customer.customer.model.Customer;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.redis.JsonRedisCache;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

@Service
public class AdminAnalyticsService {
  private static final String DASHBOARD_KEY = "admin:dashboard:summary";
  private final MongoTemplate mongo;
  private final JsonRedisCache cache;
  private final ObjectMapper mapper;
  private final FoodSalesJournalService salesJournal;

  public AdminAnalyticsService(
      MongoTemplate mongo,
      JsonRedisCache cache,
      ObjectMapper mapper,
      FoodSalesJournalService salesJournal) {
    this.mongo = mongo;
    this.cache = cache;
    this.mapper = mapper;
    this.salesJournal = salesJournal;
  }

  @SuppressWarnings("unchecked")
  public Map<String, Object> dashboard() {
    try {
      Optional<Map> cached = cache.get(DASHBOARD_KEY, Map.class);
      if (cached.isPresent()) return (Map<String, Object>) cached.get();
    } catch (RuntimeException ignored) {
      // MongoDB remains the source of truth when Redis is temporarily unavailable.
    }
    Map<String, Object> result = calculate();
    try {
      cache.put(DASHBOARD_KEY, result, Duration.ofMinutes(2));
    } catch (RuntimeException ignored) {
      // Dashboard remains available during a Redis outage.
    }
    return result;
  }

  public Map<String, Object> analytics(Instant start, Instant end) {
    List<Order> orders = orders(start, end);
    List<Payment> payments = payments(start, end);
    BigDecimal gmv = sumOrders(orders);
    long uniqueCustomers = orders.stream().map(Order::getCustomerId).distinct().count();
    long repeatCustomers =
        orders.stream()
            .collect(Collectors.groupingBy(Order::getCustomerId, Collectors.counting()))
            .values()
            .stream()
            .filter(count -> count > 1)
            .count();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("grossMerchandiseValue", gmv);
    BigDecimal platformFees =
        orders.stream()
            .map(Order::getPlatformFee)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    // The platform fee is a price line the customer pays (part of the order total, display only).
    result.put("platformFeeCollected", platformFees);
    // With the sales journal on, the platform's revenue is its share computed by the franchise
    // ledger, not a local figure; null tells the screen there is no local number to show.
    result.put("platformRevenue", salesJournal.enabled() ? null : platformFees);
    result.put("averageOrderValue", average(gmv, orders.size()));
    result.put("ordersPerDay", average(BigDecimal.valueOf(orders.size()), days(start, end)));
    result.put("ordersPerCustomer", average(BigDecimal.valueOf(orders.size()), uniqueCustomers));
    result.put("repeatCustomerRate", percentage(repeatCustomers, uniqueCustomers));
    result.put(
        "cancellationRate",
        percentage(
            orders.stream().filter(o -> o.getOrderStatus() == Order.OrderStatus.CANCELLED).count(),
            orders.size()));
    result.put(
        "paymentFailureRate",
        percentage(
            payments.stream()
                .filter(p -> p.getPaymentStatus() == Payment.PaymentStatus.FAILED)
                .count(),
            payments.size()));
    result.put("orderStatusBreakdown", counts(orders, o -> String.valueOf(o.getOrderStatus())));
    result.put(
        "paymentStatusBreakdown", counts(payments, p -> String.valueOf(p.getPaymentStatus())));
    result.put(
        "paymentMethodDistribution",
        counts(payments, p -> Objects.toString(p.getPaymentMethod(), "UNKNOWN")));
    result.put("dailyOrders", dailyOrders(orders));
    result.put("revenueTrend", revenueTrend(orders));
    result.put("topRestaurants", top(orders, Order::getRestaurantId));
    result.put("topFoodItems", topFoods(orders));
    return result;
  }

  public void evict() {
    try {
      cache.evict(DASHBOARD_KEY);
    } catch (RuntimeException ignored) {
      // Writes must not fail only because cache eviction failed.
    }
  }

  private Map<String, Object> calculate() {
    Instant now = Instant.now();
    ZoneId zone = ZoneId.systemDefault();
    Instant today = LocalDate.now(zone).atStartOfDay(zone).toInstant();
    Instant month = LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant();
    List<Order> allOrders = mongo.findAll(Order.class);
    List<Payment> allPayments = mongo.findAll(Payment.class);
    List<Refund> refunds = mongo.findAll(Refund.class);
    List<Order> todayOrders =
        allOrders.stream().filter(o -> created(o).compareTo(today) >= 0).toList();
    List<Order> monthOrders =
        allOrders.stream().filter(o -> created(o).compareTo(month) >= 0).toList();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("totalCustomers", mongo.count(new Query(), Customer.class));
    result.put(
        "activeCustomers",
        mongo.count(
            Query.query(Criteria.where("accountStatus").is(AccountStatus.ACTIVE)), Customer.class));
    result.put("totalRestaurants", mongo.count(new Query(), Restaurant.class));
    result.put(
        "activeRestaurants",
        mongo.count(Query.query(Criteria.where("active").is(true)), Restaurant.class));
    result.put("totalOrders", allOrders.size());
    result.put("ordersToday", todayOrders.size());
    result.put("completedOrders", countStatus(allOrders, Order.OrderStatus.DELIVERED));
    result.put("cancelledOrders", countStatus(allOrders, Order.OrderStatus.CANCELLED));
    result.put(
        "pendingOrders",
        allOrders.stream()
            .filter(
                o ->
                    !Set.of(
                            Order.OrderStatus.DELIVERED,
                            Order.OrderStatus.CANCELLED,
                            Order.OrderStatus.REFUNDED)
                        .contains(o.getOrderStatus()))
            .count());
    result.put("revenueToday", sumOrders(todayOrders));
    result.put("revenueThisMonth", sumOrders(monthOrders));
    result.put(
        "successfulPayments",
        allPayments.stream()
            .filter(p -> p.getPaymentStatus() == Payment.PaymentStatus.SUCCESS)
            .count());
    result.put(
        "failedPayments",
        allPayments.stream()
            .filter(p -> p.getPaymentStatus() == Payment.PaymentStatus.FAILED)
            .count());
    result.put(
        "refundAmount",
        refunds.stream()
            .map(Refund::getAmount)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add));
    result.put("averageOrderValue", average(sumOrders(allOrders), allOrders.size()));
    result.putAll(analytics(now.minus(30, ChronoUnit.DAYS), now));
    result.put("recentOrders", recent(Order.class, 8));
    result.put("recentCustomers", recent(Customer.class, 8));
    result.put("recentPayments", recent(Payment.class, 8));
    result.put("generatedAt", now);
    return result;
  }

  private List<Order> orders(Instant start, Instant end) {
    return mongo.find(range(start, end), Order.class);
  }

  private List<Payment> payments(Instant start, Instant end) {
    return mongo.find(range(start, end), Payment.class);
  }

  private Query range(Instant start, Instant end) {
    Criteria c = Criteria.where("createdAt");
    if (start != null) c = c.gte(start);
    if (end != null) c = c.lte(end);
    return new Query(c);
  }

  private List<Map<String, Object>> recent(Class<?> type, int limit) {
    return mongo
        .find(new Query().with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(limit), type)
        .stream()
        .map(this::view)
        .toList();
  }

  private Map<String, Object> view(Object value) {
    Map<String, Object> result = mapper.convertValue(value, new TypeReference<>() {});
    result.remove("password");
    if (value instanceof Order order) {
      Customer customer = mongo.findById(order.getCustomerId(), Customer.class);
      Restaurant restaurant = mongo.findById(order.getRestaurantId(), Restaurant.class);
      if (customer != null) {
        result.put("customerName", (customer.getFirstName() + " " + customer.getLastName()).trim());
        result.put("customerEmail", customer.getEmail());
      }
      if (restaurant != null) result.put("restaurantName", restaurant.getName());
    }
    return result;
  }

  private long countStatus(List<Order> values, Order.OrderStatus status) {
    return values.stream().filter(o -> o.getOrderStatus() == status).count();
  }

  private BigDecimal sumOrders(List<Order> values) {
    return values.stream()
        .map(Order::getTotalAmount)
        .filter(Objects::nonNull)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private BigDecimal average(BigDecimal total, long count) {
    return count == 0
        ? BigDecimal.ZERO
        : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
  }

  private BigDecimal percentage(long value, long total) {
    return total == 0
        ? BigDecimal.ZERO
        : BigDecimal.valueOf(value * 100.0 / total).setScale(2, RoundingMode.HALF_UP);
  }

  private long days(Instant start, Instant end) {
    return start == null || end == null ? 30 : Math.max(1, ChronoUnit.DAYS.between(start, end) + 1);
  }

  private Instant created(Order order) {
    return order.getCreatedAt() == null ? Instant.EPOCH : order.getCreatedAt();
  }

  private <T> Map<String, Long> counts(List<T> values, Function<T, String> key) {
    return values.stream()
        .collect(Collectors.groupingBy(key, LinkedHashMap::new, Collectors.counting()));
  }

  private List<Map<String, Object>> top(List<Order> values, Function<Order, String> key) {
    return counts(values, key::apply).entrySet().stream()
        .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
        .limit(10)
        .map(e -> Map.<String, Object>of("id", e.getKey(), "orders", e.getValue()))
        .toList();
  }

  private List<Map<String, Object>> topFoods(List<Order> values) {
    Map<String, Long> counts = new HashMap<>();
    values.stream()
        .filter(o -> o.getItems() != null)
        .flatMap(o -> o.getItems().stream())
        .forEach(item -> counts.merge(item.foodItemId(), (long) item.quantity(), Long::sum));
    return counts.entrySet().stream()
        .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
        .limit(10)
        .map(e -> Map.<String, Object>of("id", e.getKey(), "quantity", e.getValue()))
        .toList();
  }

  private Map<String, Long> dailyOrders(List<Order> values) {
    return values.stream()
        .filter(o -> o.getCreatedAt() != null)
        .collect(
            Collectors.groupingBy(
                o -> o.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate().toString(),
                TreeMap::new,
                Collectors.counting()));
  }

  private Map<String, BigDecimal> revenueTrend(List<Order> values) {
    return values.stream()
        .filter(o -> o.getCreatedAt() != null && o.getTotalAmount() != null)
        .collect(
            Collectors.groupingBy(
                o -> o.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate().toString(),
                TreeMap::new,
                Collectors.reducing(BigDecimal.ZERO, Order::getTotalAmount, BigDecimal::add)));
  }
}
