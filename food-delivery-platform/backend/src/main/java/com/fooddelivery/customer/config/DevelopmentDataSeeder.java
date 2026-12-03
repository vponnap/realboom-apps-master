package com.fooddelivery.customer.config;

import com.fooddelivery.customer.admin.model.*;
import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.category.model.Category;
import com.fooddelivery.customer.category.repository.CategoryRepository;
import com.fooddelivery.customer.coupon.model.Coupon;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import com.fooddelivery.customer.customer.model.Customer;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.food.model.*;
import com.fooddelivery.customer.food.repository.FoodItemRepository;
import com.fooddelivery.customer.notification.model.Notification;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.restaurant.repository.RestaurantRepository;
import com.fooddelivery.customer.review.model.Review;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.*;
import org.springframework.boot.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile({"dev", "local"})
public class DevelopmentDataSeeder {
  @Bean
  ApplicationRunner seed(
      CategoryRepository categories,
      RestaurantRepository restaurants,
      FoodItemRepository foods,
      CouponRepository coupons,
      CustomerRepository customers,
      AdminUserRepository admins,
      PasswordEncoder encoder,
      Environment env,
      MongoTemplate mongo) {
    return args -> {
      if (categories.count() == 0) {
        List<String> names =
            List.of(
                "Biryani",
                "Pizza",
                "Burger",
                "South Indian",
                "North Indian",
                "Chinese",
                "Desserts",
                "Healthy Food");
        for (int i = 0; i < names.size(); i++)
          categories.save(
              Category.builder()
                  .name(names.get(i))
                  .description("Explore fresh " + names.get(i) + " choices")
                  .imageUrl("https://placehold.co/400x300?text=" + names.get(i).replace(" ", "+"))
                  .displayOrder(i)
                  .build());
      }
      List<Category> cs = categories.findAll();
      if (restaurants.count() == 0)
        for (int i = 1; i <= 10; i++)
          restaurants.save(
              Restaurant.builder()
                  .name("Neighbourhood Kitchen " + i)
                  .description("Freshly prepared local favourites")
                  .logo("https://placehold.co/200x200?text=NK" + i)
                  .coverImage("https://placehold.co/800x400?text=Kitchen+" + i)
                  .address(i + " Market Street")
                  .city("Bengaluru")
                  .location(new GeoJsonPoint(77.59 + i * .002, 12.97 + i * .002))
                  .cuisineTypes(List.of(cs.get(i % cs.size()).getName(), "Indian"))
                  .rating(3.8 + (i % 6) * .2)
                  .totalRatings(100L * i)
                  .deliveryTime(20 + i * 2)
                  .minimumOrderAmount(new BigDecimal("99"))
                  .deliveryFee(new BigDecimal("30"))
                  .packingCharge(new BigDecimal("10"))
                  .openTime(LocalTime.of(8, 0))
                  .closeTime(LocalTime.of(23, 0))
                  .ownerName("Restaurant Partner " + i)
                  .ownerMobile("9198000000" + String.format("%02d", i))
                  .ownerEmail("partner" + i + "@foodops.local")
                  .currentlyOpen(true)
                  .pureVeg(i % 3 == 0)
                  .active(true)
                  .featured(i < 5)
                  .build());
      List<Restaurant> rs = restaurants.findAll();
      if (foods.count() == 0)
        for (int i = 0; i < 50; i++) {
          Restaurant r = rs.get(i % rs.size());
          Category c = cs.get(i % cs.size());
          BigDecimal price = BigDecimal.valueOf(120 + (i % 12) * 20);
          foods.save(
              FoodItem.builder()
                  .restaurantId(r.getRestaurantId())
                  .categoryId(c.getCategoryId())
                  .name(c.getName() + " Special " + (i + 1))
                  .description("Made to order with carefully selected ingredients")
                  .imageUrl("https://placehold.co/500x350?text=Food+" + (i + 1))
                  .foodType(i % 4 == 0 ? FoodType.NON_VEG : FoodType.VEG)
                  .price(price)
                  .discountPrice(i % 3 == 0 ? price.subtract(BigDecimal.TEN) : null)
                  .rating(3.7 + (i % 7) * .2)
                  .totalRatings(30L * i)
                  .available(true)
                  .recommended(i % 3 == 0)
                  .bestseller(i % 5 == 0)
                  .customizable(true)
                  .preparationTime(15)
                  .variants(
                      List.of(
                          new FoodItem.Variant("Regular", price),
                          new FoodItem.Variant("Large", price.add(BigDecimal.valueOf(60)))))
                  .addons(
                      List.of(
                          new FoodItem.Addon("Extra Cheese", BigDecimal.valueOf(30)),
                          new FoodItem.Addon("Extra Sauce", BigDecimal.valueOf(15))))
                  .build());
        }
      if (coupons.count() == 0)
        for (int i = 1; i <= 5; i++)
          coupons.save(
              Coupon.builder()
                  .code("WELCOME" + i)
                  .description("Welcome saving")
                  .discountType(Coupon.DiscountType.PERCENTAGE)
                  .discountValue(BigDecimal.valueOf(5L * i))
                  .minimumOrder(BigDecimal.valueOf(199))
                  .maximumDiscount(BigDecimal.valueOf(100))
                  .startDate(Instant.now().minusSeconds(86400))
                  .expiryDate(Instant.now().plusSeconds(86400L * 365))
                  .usageLimit(10000)
                  .perCustomerLimit(1)
                  .active(true)
                  .build());
      if (!customers.existsByEmailIgnoreCase("customer@example.com"))
        customers.save(
            Customer.builder()
                .firstName("Sample")
                .lastName("Customer")
                .email("customer@example.com")
                .mobile("919999999999")
                .password(encoder.encode("Password1!"))
                .build());
      if (!admins.existsByEmailIgnoreCase("admin@fooddelivery.com"))
        admins.save(
            AdminUser.builder()
                .firstName("Platform")
                .lastName("Administrator")
                .email("admin@fooddelivery.com")
                .mobile("919999999998")
                .password(encoder.encode("Admin@123"))
                .build());

      Customer customer = customers.findByEmailIgnoreCase("customer@example.com").orElseThrow();
      AdminUser admin = admins.findByEmailIgnoreCase("admin@fooddelivery.com").orElseThrow();
      if (mongo.findAll(DeliveryPartner.class).isEmpty()) {
        for (int i = 1; i <= 6; i++)
          mongo.save(
              DeliveryPartner.builder()
                  .name(
                      List.of(
                              "Arjun Rao",
                              "Meera Singh",
                              "Vikram Das",
                              "Priya Nair",
                              "Rohit Kumar",
                              "Sara Ali")
                          .get(i - 1))
                  .mobile("9197000000" + String.format("%02d", i))
                  .email("rider" + i + "@foodops.local")
                  .password(encoder.encode("Driver@123"))
                  .vehicleType(i % 3 == 0 ? "BICYCLE" : "BIKE")
                  .vehicleNumber("KA01FD" + String.format("%04d", i))
                  .rating(4.2 + i * .1)
                  .currentLatitude(12.9716 + i * .003)
                  .currentLongitude(77.5946 + i * .003)
                  .build());
      }
      // Backfill the development-only login credential for databases seeded before driver auth
      // existed.
      for (DeliveryPartner partner : mongo.findAll(DeliveryPartner.class)) {
        if (partner.getPassword() == null || partner.getPassword().isBlank()) {
          partner.setPassword(encoder.encode("Driver@123"));
          mongo.save(partner);
        }
      }
      if (mongo.findAll(Offer.class).isEmpty())
        mongo.save(
            Offer.builder()
                .title("Weekend dining festival")
                .description("Extra savings across featured restaurants")
                .offerType("PLATFORM")
                .discountType("PERCENTAGE")
                .discountValue(new BigDecimal("20"))
                .minimumOrder(new BigDecimal("399"))
                .maximumDiscount(new BigDecimal("150"))
                .startDate(Instant.now().minusSeconds(86400))
                .endDate(Instant.now().plusSeconds(86400L * 30))
                .build());
      if (mongo.findAll(Order.class).isEmpty()) {
        for (int i = 1; i <= 12; i++) {
          Restaurant restaurant = rs.get(i % rs.size());
          BigDecimal total = BigDecimal.valueOf(249 + i * 25L);
          Order order =
              mongo.save(
                  Order.builder()
                      .orderNumber("FD-2026-" + String.format("%05d", i))
                      .customerId(customer.getCustomerId())
                      .restaurantId(restaurant.getRestaurantId())
                      .items(List.of())
                      .subtotal(total.subtract(new BigDecimal("35")))
                      .tax(new BigDecimal("15"))
                      .deliveryFee(new BigDecimal("20"))
                      .packingCharge(BigDecimal.ZERO)
                      .platformFee(BigDecimal.ZERO)
                      .discount(BigDecimal.ZERO)
                      .totalAmount(total)
                      .paymentStatus(Order.PaymentStatus.SUCCESS)
                      .orderStatus(
                          i < 4
                              ? Order.OrderStatus.DELIVERED
                              : i < 8 ? Order.OrderStatus.PREPARING : Order.OrderStatus.CONFIRMED)
                      .specialInstructions(i % 2 == 0 ? "Less spicy, please" : null)
                      .build());
          Payment payment =
              mongo.save(
                  Payment.builder()
                      .customerId(customer.getCustomerId())
                      .internalOrderId(order.getOrderId())
                      .razorpayOrderId("order_demo_" + i)
                      .razorpayPaymentId("pay_demo_" + i)
                      .amount(total)
                      .currency("INR")
                      .paymentStatus(Payment.PaymentStatus.SUCCESS)
                      .paymentMethod(i % 2 == 0 ? "UPI" : "CARD")
                      .build());
          order.setPaymentId(payment.getPaymentId());
          mongo.save(order);
        }
      }
      List<Order> seededOrders = mongo.findAll(Order.class);
      if (mongo.findAll(Review.class).isEmpty() && !seededOrders.isEmpty())
        for (int i = 0; i < Math.min(6, seededOrders.size()); i++)
          mongo.save(
              Review.builder()
                  .customerId(customer.getCustomerId())
                  .orderId(seededOrders.get(i).getOrderId())
                  .restaurantId(seededOrders.get(i).getRestaurantId())
                  .foodItemId(foods.findAll().get(i).getFoodItemId())
                  .rating(4 + i % 2)
                  .comment(
                      i % 2 == 0
                          ? "Fresh food and careful packaging."
                          : "Quick delivery and great taste.")
                  .images(List.of())
                  .build());
      if (mongo.findAll(SupportTicket.class).isEmpty() && !seededOrders.isEmpty())
        mongo.save(
            SupportTicket.builder()
                .customerId(customer.getCustomerId())
                .orderId(seededOrders.get(0).getOrderId())
                .subject("Need help with an order")
                .description("Please confirm the delivery charge applied to my recent order.")
                .priority("MEDIUM")
                .assignedAdminId(admin.getAdminId())
                .replies(new ArrayList<>())
                .build());
      if (mongo.findAll(Notification.class).isEmpty())
        mongo.save(
            Notification.builder()
                .customerId(customer.getCustomerId())
                .title("Welcome to FoodOps")
                .message("Your account is ready. Discover restaurants near you.")
                .type("ACCOUNT")
                .build());
      if (mongo.findAll(ApplicationSetting.class).isEmpty())
        mongo.save(
            ApplicationSetting.builder()
                .key("order.minimum-value")
                .description("Default minimum customer order value")
                .value(Map.of("amount", 99, "currency", "INR"))
                .build());
    };
  }
}
