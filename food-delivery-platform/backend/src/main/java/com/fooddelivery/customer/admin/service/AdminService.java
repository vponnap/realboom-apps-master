package com.fooddelivery.customer.admin.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.address.model.Address;
import com.fooddelivery.customer.admin.model.*;
import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.category.model.Category;
import com.fooddelivery.customer.coupon.model.Coupon;
import com.fooddelivery.customer.customer.model.*;
import com.fooddelivery.customer.delivery.model.DeliveryAssignment;
import com.fooddelivery.customer.delivery.model.DeliveryTracking;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.food.model.FoodItem;
import com.fooddelivery.customer.kafka.DomainEventPublisher;
import com.fooddelivery.customer.notification.model.Notification;
import com.fooddelivery.customer.notification.service.PushNotificationGateway;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.order.service.OrderStatusPublisher;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.payment.service.RazorpayClient;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.review.model.Review;
import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import com.fooddelivery.customer.security.CurrentCustomer;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminService {
  private static final Map<String, Class<?>> TYPES =
      Map.ofEntries(
          Map.entry("delivery-partners", DeliveryPartner.class),
          Map.entry("support-tickets", SupportTicket.class),
          Map.entry("notifications", Notification.class),
          Map.entry("settings", ApplicationSetting.class),
          Map.entry("offers", Offer.class),
          Map.entry("refunds", Refund.class),
          Map.entry("restaurants", Restaurant.class),
          Map.entry("categories", Category.class),
          Map.entry("foods", FoodItem.class),
          Map.entry("customers", Customer.class),
          Map.entry("orders", Order.class),
          Map.entry("payments", Payment.class),
          Map.entry("coupons", Coupon.class),
          Map.entry("reviews", Review.class),
          Map.entry("admin-users", AdminUser.class));

  private final MongoTemplate mongo;
  private final ObjectMapper mapper;
  private final CurrentCustomer current;
  private final OrderRepository orders;
  private final OrderStatusPublisher statusPublisher;
  private final RazorpayClient razorpay;
  private final DomainEventPublisher events;
  private final PasswordEncoder passwordEncoder;
  private final AdminAnalyticsService analytics;
  private final HttpServletRequest request;
  private final PushNotificationGateway push;
  private final AdminUserRepository admins;
  private final FoodSalesJournalService salesJournal;

  public AdminService(
      MongoTemplate mongo,
      ObjectMapper mapper,
      CurrentCustomer current,
      OrderRepository orders,
      OrderStatusPublisher statusPublisher,
      RazorpayClient razorpay,
      DomainEventPublisher events,
      PasswordEncoder passwordEncoder,
      AdminAnalyticsService analytics,
      HttpServletRequest request,
      PushNotificationGateway push,
      AdminUserRepository admins,
      FoodSalesJournalService salesJournal) {
    this.mongo = mongo;
    this.mapper = mapper;
    this.current = current;
    this.orders = orders;
    this.statusPublisher = statusPublisher;
    this.razorpay = razorpay;
    this.events = events;
    this.passwordEncoder = passwordEncoder;
    this.analytics = analytics;
    this.request = request;
    this.push = push;
    this.admins = admins;
    this.salesJournal = salesJournal;
  }

  public Map<String, Object> dashboard() {
    return analytics.dashboard();
  }

  public Page<Map<String, Object>> list(
      String resource,
      int page,
      int size,
      String search,
      String status,
      String sort,
      String direction,
      Map<String, String> filters) {
    Class<?> type = type(resource);
    Query query = new Query();
    if (search != null && !search.isBlank()) {
      String value = search.trim();
      query.addCriteria(
          new Criteria()
              .orOperator(
                  Criteria.where("name").regex(value, "i"),
                  Criteria.where("email").regex(value, "i"),
                  Criteria.where("mobile").regex(value, "i"),
                  Criteria.where("orderNumber").regex(value, "i"),
                  Criteria.where("code").regex(value, "i")));
    }
    if (status != null && !status.isBlank()) {
      String field =
          switch (resource) {
            case "orders" -> "orderStatus";
            case "payments" -> "paymentStatus";
            case "customers" -> "accountStatus";
            case "restaurants", "delivery-partners", "admin-users", "reviews" -> "status";
            case "foods" -> "available";
            default -> "active";
          };
      Object statusValue =
          switch (resource) {
            case "foods" ->
                "AVAILABLE".equalsIgnoreCase(status) || "ACTIVE".equalsIgnoreCase(status);
            case "categories", "coupons", "offers" ->
                "ACTIVE".equalsIgnoreCase(status) || "ENABLED".equalsIgnoreCase(status);
            default -> parseStatus(status);
          };
      query.addCriteria(Criteria.where(field).is(statusValue));
    }
    addExact(query, "restaurantId", filters.get("restaurantId"));
    addExact(query, "customerId", filters.get("customerId"));
    addExact(query, "categoryId", filters.get("categoryId"));
    addExact(query, "foodType", filters.get("foodType"));
    addExact(query, "paymentMethod", filters.get("paymentMethod"));
    addExact(query, "paymentStatus", filters.get("paymentStatus"));
    addExact(query, "orderStatus", filters.get("orderStatus"));
    addExact(query, "city", filters.get("city"));
    addBoolean(query, "available", filters.get("available"));
    addBoolean(query, "active", filters.get("active"));
    addNumberRange(
        query,
        resource.equals("payments") ? "amount" : "totalAmount",
        filters.get("minimumAmount"),
        filters.get("maximumAmount"));
    addDateRange(query, filters.get("startDate"), filters.get("endDate"));
    int safeSize = Math.min(Math.max(size, 1), 100);
    Sort.Direction dir =
        "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
    Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(dir, safeSort(sort)));
    long total = mongo.count(Query.of(query).limit(-1).skip(-1), type);
    query.with(pageable);
    List<Map<String, Object>> content = mongo.find(query, type).stream().map(this::view).toList();
    return new PageImpl<>(content, pageable, total);
  }

  public Map<String, Object> get(String resource, String id) {
    Object entity = mongo.findById(id, type(resource));
    if (entity == null) throw notFound();
    return view(entity);
  }

  public Map<String, Object> save(String resource, String id, Map<String, Object> body) {
    Class<?> type = type(resource);
    Object entity = id == null ? mapper.convertValue(body, type) : mongo.findById(id, type);
    if (entity == null) throw notFound();
    Map<String, Object> oldValue = id == null ? Map.of() : view(entity);
    if (id != null) {
      try {
        mapper.updateValue(entity, body);
      } catch (com.fasterxml.jackson.databind.JsonMappingException exception) {
        throw new BusinessException(
            "ADMIN_PAYLOAD_INVALID", "Request body is invalid", HttpStatus.BAD_REQUEST);
      }
    }
    Object saved = mongo.save(entity);
    analytics.evict();
    audit(id == null ? "CREATE" : "UPDATE", resource, identifier(saved), oldValue, view(saved));
    return view(saved);
  }

  public void delete(String resource, String id) {
    Object entity = mongo.findById(id, type(resource));
    if (entity == null) throw notFound();
    mongo.remove(entity);
    analytics.evict();
    audit("DELETE", resource, id, view(entity), Map.of());
  }

  public Map<String, Object> updateOrderStatus(String id, String requestedStatus) {
    Order order = orders.findById(id).orElseThrow(this::notFound);
    Order.OrderStatus next;
    try {
      next = Order.OrderStatus.valueOf(requestedStatus.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new BusinessException(
          "INVALID_ORDER_STATUS", "Unknown order status", HttpStatus.BAD_REQUEST);
    }
    if (!allowed(order.getOrderStatus(), next))
      throw new BusinessException(
          "INVALID_STATUS_TRANSITION",
          "Order status transition is not allowed",
          HttpStatus.CONFLICT);
    Order.OrderStatus previous = order.getOrderStatus();
    if (next == Order.OrderStatus.DELIVERED) {
      // Outbox first: a crash after this leaves a sale that waits for delivery, never a lost one.
      salesJournal.recordDelivery(id);
    }
    order.setOrderStatus(next);
    Order saved = orders.save(order);
    analytics.evict();
    mongo.save(
        Notification.builder()
            .customerId(saved.getCustomerId())
            .title("Order updated")
            .message("Your order is now " + next.name().replace('_', ' '))
            .type("ORDER_STATUS")
            .referenceId(id)
            .build());
    statusPublisher.publish(saved);
    events.adminEvent("ORDER_STATUS_CHANGED", saved.getCustomerId(), id, saved.getPaymentId(), id);
    audit(
        "STATUS_CHANGE",
        "orders",
        id,
        Map.of("status", String.valueOf(previous)),
        Map.of("status", next.name()));
    return view(saved);
  }

  public Page<Map<String, Object>> auditLogs(int page, int size) {
    int safeSize = Math.min(Math.max(size, 1), 100);
    Pageable pageable =
        PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
    Query query = new Query().with(pageable);
    long total = mongo.count(new Query(), AdminAuditLog.class);
    List<Map<String, Object>> content =
        mongo.find(query, AdminAuditLog.class).stream().map(this::view).toList();
    return new PageImpl<>(content, pageable, total);
  }

  public Map<String, Object> refund(String paymentId, BigDecimal requestedAmount, String reason) {
    Payment payment = mongo.findById(paymentId, Payment.class);
    if (payment == null) throw notFound();
    Refund existing =
        mongo.findOne(Query.query(Criteria.where("paymentId").is(paymentId)), Refund.class);
    if (existing != null) return view(existing);
    if (payment.getPaymentStatus() != Payment.PaymentStatus.SUCCESS)
      throw new BusinessException(
          "PAYMENT_NOT_REFUNDABLE",
          "Only successful payments can be refunded",
          HttpStatus.CONFLICT);
    BigDecimal amount = requestedAmount == null ? payment.getAmount() : requestedAmount;
    if (amount.signum() <= 0 || amount.compareTo(payment.getAmount()) > 0)
      throw new BusinessException(
          "REFUND_AMOUNT_INVALID",
          "Refund amount is outside the allowed range",
          HttpStatus.BAD_REQUEST);
    String providerId = razorpay.refund(payment.getRazorpayPaymentId(), amount);
    Refund refund =
        mongo.save(
            Refund.builder()
                .paymentId(paymentId)
                .orderId(payment.getInternalOrderId())
                .customerId(payment.getCustomerId())
                .razorpayRefundId(providerId)
                .amount(amount)
                .reason(reason)
                .build());
    payment.setRazorpayRefundId(providerId);
    payment.setPaymentStatus(Payment.PaymentStatus.REFUNDED);
    mongo.save(payment);
    orders
        .findById(payment.getInternalOrderId())
        .ifPresent(
            order -> {
              order.setPaymentStatus(Order.PaymentStatus.REFUNDED);
              order.setOrderStatus(Order.OrderStatus.REFUNDED);
              orders.save(order);
              statusPublisher.publish(order);
            });
    mongo.save(
        Notification.builder()
            .customerId(payment.getCustomerId())
            .title("Refund completed")
            .message("Your refund of INR " + amount + " has been initiated")
            .type("REFUND")
            .referenceId(refund.getRefundId())
            .build());
    events.adminEvent(
        "REFUND_COMPLETED",
        payment.getCustomerId(),
        payment.getInternalOrderId(),
        paymentId,
        refund.getRefundId());
    analytics.evict();
    audit(
        "REFUND",
        "payments",
        paymentId,
        Map.of("status", "SUCCESS"),
        Map.of(
            "refundId",
            refund.getRefundId(),
            "amount",
            amount,
            "reason",
            reason == null ? "" : reason));
    return view(refund);
  }

  public Map<String, Object> assignDelivery(String orderId, String partnerId) {
    Order order = orders.findById(orderId).orElseThrow(this::notFound);
    DeliveryPartner partner = mongo.findById(partnerId, DeliveryPartner.class);
    if (partner == null
        || !"ACTIVE".equals(partner.getStatus())
        || !"AVAILABLE".equals(partner.getAvailability()))
      throw new BusinessException(
          "DELIVERY_PARTNER_UNAVAILABLE", "Delivery partner is not available", HttpStatus.CONFLICT);
    DeliveryAssignment assignment =
        mongo.findOne(Query.query(Criteria.where("orderId").is(orderId)), DeliveryAssignment.class);
    if (assignment == null) {
      Restaurant restaurant = mongo.findById(order.getRestaurantId(), Restaurant.class);
      Address address = mongo.findById(order.getAddressId(), Address.class);
      assignment =
          DeliveryAssignment.builder()
              .orderId(orderId)
              .driverId(partnerId)
              .restaurantId(order.getRestaurantId())
              .customerId(order.getCustomerId())
              .orderNumber(order.getOrderNumber())
              .restaurantName(restaurant == null ? "Restaurant" : restaurant.getName())
              .pickupAddress(restaurant == null ? "" : restaurant.getAddress())
              .pickupLatitude(
                  restaurant == null || restaurant.getLocation() == null
                      ? 0
                      : restaurant.getLocation().getY())
              .pickupLongitude(
                  restaurant == null || restaurant.getLocation() == null
                      ? 0
                      : restaurant.getLocation().getX())
              .deliveryAddress(formatAddress(address))
              .deliveryLatitude(address == null ? 0 : address.getLatitude())
              .deliveryLongitude(address == null ? 0 : address.getLongitude())
              .itemCount(order.getItems() == null ? 0 : order.getItems().size())
              .paymentType(
                  order.getPaymentStatus() == Order.PaymentStatus.SUCCESS
                      ? "PREPAID"
                      : "CASH_ON_DELIVERY")
              .codAmount(
                  order.getPaymentStatus() == Order.PaymentStatus.SUCCESS
                      ? BigDecimal.ZERO
                      : order.getTotalAmount())
              .deliveryFee(order.getDeliveryFee())
              .driverEarning(order.getDeliveryFee())
              .status(DeliveryAssignment.Status.ASSIGNED)
              .assignedAt(Instant.now())
              .build();
      mongo.save(assignment);
    } else if (assignment.getStatus() == DeliveryAssignment.Status.ASSIGNED) {
      assignment.setDriverId(partnerId);
      mongo.save(assignment);
    } else {
      throw new BusinessException(
          "DELIVERY_ALREADY_ASSIGNED", "Delivery is already in progress", HttpStatus.CONFLICT);
    }
    partner.setCurrentOrderId(orderId);
    partner.setAvailability("BUSY");
    mongo.save(partner);
    DeliveryTracking tracking =
        mongo.findOne(Query.query(Criteria.where("orderId").is(orderId)), DeliveryTracking.class);
    if (tracking == null) tracking = new DeliveryTracking();
    tracking.setOrderId(orderId);
    tracking.setCustomerId(order.getCustomerId());
    tracking.setDeliveryPartnerId(partnerId);
    tracking.setDeliveryPartnerName(partner.getName());
    tracking.setDeliveryPartnerMobile(partner.getMobile());
    tracking.setVehicleNumber(partner.getVehicleNumber());
    tracking.setDeliveryPartnerRating(partner.getRating());
    tracking.setLatitude(partner.getCurrentLatitude());
    tracking.setLongitude(partner.getCurrentLongitude());
    tracking.setState(DeliveryTracking.DeliveryState.ASSIGNED);
    tracking.setAssignedAt(Instant.now());
    mongo.save(tracking);
    events.adminEvent(
        "DELIVERY_ASSIGNED", order.getCustomerId(), orderId, order.getPaymentId(), orderId);
    audit("ASSIGN_DELIVERY", "orders", orderId, Map.of(), Map.of("deliveryPartnerId", partnerId));
    return view(partner);
  }

  private String formatAddress(Address address) {
    if (address == null) return "";
    return java.util.stream.Stream.of(
            address.getHouseNumber(),
            address.getBuilding(),
            address.getStreet(),
            address.getArea(),
            address.getCity(),
            address.getPostalCode())
        .filter(value -> value != null && !value.isBlank())
        .collect(java.util.stream.Collectors.joining(", "));
  }

  public Map<String, Object> sendNotification(
      String targetType,
      List<String> customerIds,
      String city,
      String title,
      String message,
      String type,
      String referenceId) {
    List<String> targets;
    if ("ALL".equalsIgnoreCase(targetType))
      targets = mongo.findAll(Customer.class).stream().map(Customer::getCustomerId).toList();
    else if ("CITY".equalsIgnoreCase(targetType))
      targets =
          mongo
              .find(
                  Query.query(
                      Criteria.where("city")
                          .regex(
                              "^" + java.util.regex.Pattern.quote(city == null ? "" : city) + "$",
                              "i")),
                  Address.class)
              .stream()
              .map(Address::getCustomerId)
              .distinct()
              .toList();
    else targets = customerIds == null ? List.of() : customerIds;
    for (String customerId : targets) {
      mongo.save(
          Notification.builder()
              .customerId(customerId)
              .title(title)
              .message(message)
              .type(type)
              .referenceId(referenceId)
              .build());
      events.adminEvent("NOTIFICATION", customerId, referenceId, null, customerId);
      push.send(customerId, title, message);
    }
    audit(
        "SEND_NOTIFICATION",
        "notifications",
        referenceId == null ? "broadcast" : referenceId,
        Map.of(),
        Map.of("targetType", targetType, "recipientCount", targets.size()));
    return Map.of("recipientCount", targets.size());
  }

  public Map<String, Object> updateResourceStatus(String resource, String id, String status) {
    Object entity = mongo.findById(id, type(resource));
    if (entity == null) throw notFound();
    Map<String, Object> old = view(entity);
    switch (resource) {
      case "restaurants" -> {
        Restaurant value = (Restaurant) entity;
        value.setStatus(status.toUpperCase(Locale.ROOT));
        value.setActive("ACTIVE".equalsIgnoreCase(status));
      }
      case "categories" ->
          ((Category) entity)
              .setActive("ACTIVE".equalsIgnoreCase(status) || "ENABLED".equalsIgnoreCase(status));
      case "foods" ->
          ((FoodItem) entity)
              .setAvailable(
                  "AVAILABLE".equalsIgnoreCase(status) || "ACTIVE".equalsIgnoreCase(status));
      case "customers" ->
          ((Customer) entity)
              .setAccountStatus(AccountStatus.valueOf(status.toUpperCase(Locale.ROOT)));
      case "delivery-partners" ->
          ((DeliveryPartner) entity).setStatus(status.toUpperCase(Locale.ROOT));
      case "admin-users" -> ((AdminUser) entity).setStatus(status.toUpperCase(Locale.ROOT));
      default ->
          throw new BusinessException(
              "STATUS_NOT_SUPPORTED", "Status update is not supported", HttpStatus.BAD_REQUEST);
    }
    Object saved = mongo.save(entity);
    analytics.evict();
    events.adminEvent(
        resource.toUpperCase(Locale.ROOT).replace('-', '_') + "_STATUS_CHANGED",
        resource.equals("customers") ? id : null,
        null,
        null,
        id);
    audit("STATUS_CHANGE", resource, id, old, view(saved));
    return view(saved);
  }

  public Map<String, Object> moderateReview(String id, String status) {
    Review review = mongo.findById(id, Review.class);
    if (review == null) throw notFound();
    String old = review.getStatus();
    if (!Set.of("VISIBLE", "HIDDEN").contains(status.toUpperCase(Locale.ROOT)))
      throw new BusinessException(
          "REVIEW_STATUS_INVALID",
          "Review status must be VISIBLE or HIDDEN",
          HttpStatus.BAD_REQUEST);
    review.setStatus(status.toUpperCase(Locale.ROOT));
    Review saved = mongo.save(review);
    audit(
        "REVIEW_MODERATION",
        "reviews",
        id,
        Map.of("status", old),
        Map.of("status", saved.getStatus()));
    return view(saved);
  }

  public Map<String, Object> replyTicket(String id, String reply, String status, String priority) {
    SupportTicket ticket = mongo.findById(id, SupportTicket.class);
    if (ticket == null) throw notFound();
    Map<String, Object> old = view(ticket);
    List<String> replies =
        new ArrayList<>(ticket.getReplies() == null ? List.of() : ticket.getReplies());
    if (reply != null && !reply.isBlank())
      replies.add(Instant.now() + " | " + current.id() + " | " + reply);
    ticket.setReplies(replies);
    ticket.setAssignedAdminId(current.id());
    if (status != null) ticket.setStatus(status.toUpperCase(Locale.ROOT));
    if (priority != null) ticket.setPriority(priority.toUpperCase(Locale.ROOT));
    SupportTicket saved = mongo.save(ticket);
    if (ticket.getCustomerId() != null)
      mongo.save(
          Notification.builder()
              .customerId(ticket.getCustomerId())
              .title("Support ticket updated")
              .message(reply == null ? "Your ticket status changed" : reply)
              .type("SUPPORT")
              .referenceId(id)
              .build());
    audit("TICKET_UPDATE", "support-tickets", id, old, view(saved));
    return view(saved);
  }

  public Map<String, Object> profile() {
    return view(admins.findById(current.id()).orElseThrow(this::notFound));
  }

  public Map<String, Object> updateProfile(Map<String, Object> body) {
    AdminUser admin = admins.findById(current.id()).orElseThrow(this::notFound);
    if (body.get("firstName") != null) admin.setFirstName(String.valueOf(body.get("firstName")));
    if (body.get("lastName") != null) admin.setLastName(String.valueOf(body.get("lastName")));
    if (body.get("mobile") != null) admin.setMobile(String.valueOf(body.get("mobile")));
    if (body.get("profileImage") != null)
      admin.setProfileImage(String.valueOf(body.get("profileImage")));
    AdminUser saved = admins.save(admin);
    audit("UPDATE_PROFILE", "profile", admin.getAdminId(), Map.of(), view(saved));
    return view(saved);
  }

  public void changePassword(String currentPassword, String newPassword) {
    AdminUser admin = admins.findById(current.id()).orElseThrow(this::notFound);
    if (!passwordEncoder.matches(currentPassword, admin.getPassword()))
      throw new BusinessException(
          "CURRENT_PASSWORD_INVALID", "Current password is incorrect", HttpStatus.BAD_REQUEST);
    if (newPassword == null || newPassword.length() < 8)
      throw new BusinessException(
          "PASSWORD_WEAK",
          "New password must contain at least 8 characters",
          HttpStatus.BAD_REQUEST);
    admin.setPassword(passwordEncoder.encode(newPassword));
    admins.save(admin);
    audit("CHANGE_PASSWORD", "profile", admin.getAdminId(), Map.of(), Map.of());
  }

  private boolean allowed(Order.OrderStatus currentStatus, Order.OrderStatus next) {
    if (currentStatus == next) return true;
    return switch (currentStatus) {
      case PAYMENT_PENDING ->
          next == Order.OrderStatus.PLACED || next == Order.OrderStatus.CANCELLED;
      case PLACED -> next == Order.OrderStatus.CONFIRMED || next == Order.OrderStatus.CANCELLED;
      case CONFIRMED -> next == Order.OrderStatus.PREPARING || next == Order.OrderStatus.CANCELLED;
      case PREPARING ->
          next == Order.OrderStatus.READY_FOR_PICKUP || next == Order.OrderStatus.CANCELLED;
      case READY_FOR_PICKUP -> next == Order.OrderStatus.PICKED_UP;
      case PICKED_UP -> next == Order.OrderStatus.OUT_FOR_DELIVERY;
      case OUT_FOR_DELIVERY -> next == Order.OrderStatus.DELIVERED;
      case CANCELLED -> next == Order.OrderStatus.REFUND_PENDING;
      case REFUND_PENDING -> next == Order.OrderStatus.REFUNDED;
      default -> false;
    };
  }

  private Class<?> type(String resource) {
    Class<?> type = TYPES.get(resource);
    if (type == null)
      throw new BusinessException(
          "ADMIN_RESOURCE_INVALID", "Unsupported admin resource", HttpStatus.BAD_REQUEST);
    return type;
  }

  private Object parseStatus(String value) {
    if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))
      return Boolean.valueOf(value);
    return value.toUpperCase(Locale.ROOT);
  }

  private String safeSort(String value) {
    return value == null || !value.matches("[A-Za-z][A-Za-z0-9]*") ? "createdAt" : value;
  }

  private Map<String, Object> view(Object value) {
    Map<String, Object> result = mapper.convertValue(value, new TypeReference<>() {});
    result.remove("password");
    enrich(value, result);
    return result;
  }

  private void enrich(Object entity, Map<String, Object> result) {
    if (entity instanceof FoodItem food) {
      putName(result, "restaurantName", food.getRestaurantId(), Restaurant.class, "name");
      putName(result, "categoryName", food.getCategoryId(), Category.class, "name");
    }
    if (entity instanceof Order order) {
      putCustomer(result, order.getCustomerId());
      putName(result, "restaurantName", order.getRestaurantId(), Restaurant.class, "name");
      putName(result, "deliveryAddress", order.getAddressId(), Address.class, "addressLine");
    }
    if (entity instanceof Payment payment) {
      putCustomer(result, payment.getCustomerId());
      putName(result, "orderNumber", payment.getInternalOrderId(), Order.class, "orderNumber");
    }
    if (entity instanceof Refund refund) {
      putCustomer(result, refund.getCustomerId());
      putName(result, "orderNumber", refund.getOrderId(), Order.class, "orderNumber");
    }
    if (entity instanceof Coupon coupon)
      putName(result, "restaurantName", coupon.getRestaurantId(), Restaurant.class, "name");
    if (entity instanceof Review review) {
      putCustomer(result, review.getCustomerId());
      putName(result, "restaurantName", review.getRestaurantId(), Restaurant.class, "name");
      putName(result, "foodItemName", review.getFoodItemId(), FoodItem.class, "name");
      putName(result, "orderNumber", review.getOrderId(), Order.class, "orderNumber");
    }
    if (entity instanceof SupportTicket ticket) {
      putCustomer(result, ticket.getCustomerId());
      putName(result, "orderNumber", ticket.getOrderId(), Order.class, "orderNumber");
      putName(
          result, "assignedAdminName", ticket.getAssignedAdminId(), AdminUser.class, "fullName");
    }
    if (entity instanceof Notification notification)
      putCustomer(result, notification.getCustomerId());
    if (entity instanceof DeliveryPartner partner)
      putName(
          result, "currentOrderNumber", partner.getCurrentOrderId(), Order.class, "orderNumber");
    if (entity instanceof AdminAuditLog audit)
      putName(result, "adminName", audit.getAdminId(), AdminUser.class, "fullName");
    if (entity instanceof Restaurant restaurant && restaurant.getLocation() != null) {
      result.put("latitude", restaurant.getLocation().getY());
      result.put("longitude", restaurant.getLocation().getX());
      result.put(
          "locationLabel",
          String.format(
              Locale.ROOT,
              "%.5f, %.5f",
              restaurant.getLocation().getY(),
              restaurant.getLocation().getX()));
    }
  }

  private void putCustomer(Map<String, Object> result, String id) {
    if (id == null) return;
    Customer customer = mongo.findById(id, Customer.class);
    if (customer != null) {
      result.put("customerName", fullName(customer.getFirstName(), customer.getLastName()));
      result.put("customerEmail", customer.getEmail());
    }
  }

  private void putName(
      Map<String, Object> result, String output, String id, Class<?> type, String field) {
    if (id == null) return;
    Object related = mongo.findById(id, type);
    if (related == null) return;
    Map<String, Object> relatedView = mapper.convertValue(related, new TypeReference<>() {});
    Object display = relatedView.get(field);
    if ("fullName".equals(field))
      display =
          fullName(
              String.valueOf(relatedView.getOrDefault("firstName", "")),
              String.valueOf(relatedView.getOrDefault("lastName", "")));
    if ("addressLine".equals(field) && related instanceof Address address)
      display =
          String.join(
              ", ",
              java.util.stream.Stream.of(
                      address.getHouseNumber(),
                      address.getBuilding(),
                      address.getStreet(),
                      address.getArea(),
                      address.getCity())
                  .filter(part -> part != null && !part.isBlank())
                  .toList());
    if (display != null && !String.valueOf(display).isBlank()) result.put(output, display);
  }

  private String fullName(String firstName, String lastName) {
    return (Objects.toString(firstName, "") + " " + Objects.toString(lastName, "")).trim();
  }

  private String identifier(Object entity) {
    Map<String, Object> value = view(entity);
    return value.entrySet().stream()
        .filter(e -> e.getKey().endsWith("Id"))
        .map(e -> String.valueOf(e.getValue()))
        .findFirst()
        .orElse("unknown");
  }

  private void audit(
      String action,
      String type,
      String id,
      Map<String, Object> oldValue,
      Map<String, Object> newValue) {
    mongo.save(
        AdminAuditLog.builder()
            .adminId(current.id())
            .action(action)
            .module(type)
            .entityId(id)
            .oldValue(sanitize(oldValue))
            .newValue(sanitize(newValue))
            .ipAddress(request.getRemoteAddr())
            .build());
  }

  private Map<String, Object> sanitize(Map<String, Object> value) {
    Map<String, Object> clean = new LinkedHashMap<>(value);
    List.of("password", "accessToken", "refreshToken", "keySecret", "razorpaySecret")
        .forEach(clean::remove);
    return clean;
  }

  private void addExact(Query query, String field, String value) {
    if (value != null && !value.isBlank()) query.addCriteria(Criteria.where(field).is(value));
  }

  private void addBoolean(Query query, String field, String value) {
    if (value != null && !value.isBlank())
      query.addCriteria(Criteria.where(field).is(Boolean.parseBoolean(value)));
  }

  private void addNumberRange(Query query, String field, String minimum, String maximum) {
    if ((minimum == null || minimum.isBlank()) && (maximum == null || maximum.isBlank())) return;
    Criteria c = Criteria.where(field);
    if (minimum != null && !minimum.isBlank()) c = c.gte(new BigDecimal(minimum));
    if (maximum != null && !maximum.isBlank()) c = c.lte(new BigDecimal(maximum));
    query.addCriteria(c);
  }

  private void addDateRange(Query query, String start, String end) {
    if ((start == null || start.isBlank()) && (end == null || end.isBlank())) return;
    Criteria c = Criteria.where("createdAt");
    if (start != null && !start.isBlank()) c = c.gte(Instant.parse(start));
    if (end != null && !end.isBlank()) c = c.lte(Instant.parse(end));
    query.addCriteria(c);
  }

  private BusinessException notFound() {
    return new BusinessException(
        "ADMIN_ENTITY_NOT_FOUND", "Admin resource was not found", HttpStatus.NOT_FOUND);
  }
}
