package com.fooddelivery.customer.cart.service;

import static com.fooddelivery.customer.cart.dto.CartDtos.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.coupon.model.Coupon;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import com.fooddelivery.customer.coupon.service.CouponUsageService;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.food.model.FoodItem;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CartService {
  private static final BigDecimal TAX = new BigDecimal("0.05"), PLATFORM = new BigDecimal("5.00");
  private final StringRedisTemplate redis;
  private final ObjectMapper json;
  private final CatalogService catalog;
  private final CouponRepository coupons;
  private final CurrentCustomer current;
  private final CouponUsageService couponUsages;

  public CartService(
      StringRedisTemplate r,
      ObjectMapper j,
      CatalogService c,
      CouponRepository cp,
      CurrentCustomer cc,
      CouponUsageService couponUsages) {
    redis = r;
    json = j;
    catalog = c;
    coupons = cp;
    current = cc;
    this.couponUsages = couponUsages;
  }

  public CartView get() {
    return calculate(load());
  }

  public CartView add(AddItemRequest req) {
    if (req.quantity() < 1 || req.quantity() > 99)
      throw bad("INVALID_QUANTITY", "Quantity must be between 1 and 99");
    FoodItem food = catalog.foodEntity(req.foodItemId());
    RawCart cart = load();
    if (cart.restaurantId() != null && !cart.restaurantId().equals(food.getRestaurantId()))
      throw new BusinessException(
          "CART_RESTAURANT_CONFLICT",
          "Cart can contain items from only one restaurant",
          HttpStatus.CONFLICT);
    List<RawItem> items = new ArrayList<>(cart.items());
    RawItem previous =
        items.stream()
            .filter(i -> i.foodItemId().equals(food.getFoodItemId()))
            .findFirst()
            .orElse(null);
    int quantity = req.quantity();
    List<String> addons = req.addons() == null ? List.of() : req.addons();
    if (previous != null
        && Objects.equals(previous.variant(), req.variant())
        && previous.addons().equals(addons)) quantity += previous.quantity();
    if (quantity > 99) throw bad("INVALID_QUANTITY", "Maximum quantity is 99");
    items.removeIf(i -> i.foodItemId().equals(food.getFoodItemId()));
    items.add(
        new RawItem(
            food.getFoodItemId(),
            quantity,
            req.variant(),
            req.addons() == null ? List.of() : req.addons()));
    return save(new RawCart(current.id(), food.getRestaurantId(), items, cart.couponCode()));
  }

  public CartView update(String foodId, UpdateItemRequest req) {
    if (req.quantity() < 0 || req.quantity() > 99)
      throw bad("INVALID_QUANTITY", "Quantity must be between 0 and 99");
    RawCart c = load();
    RawItem existing =
        c.items().stream()
            .filter(i -> i.foodItemId().equals(foodId))
            .findFirst()
            .orElseThrow(() -> bad("CART_ITEM_NOT_FOUND", "Cart item not found"));
    List<RawItem> items = new ArrayList<>(c.items());
    items.removeIf(i -> i.foodItemId().equals(foodId));
    if (req.quantity() > 0)
      items.add(
          new RawItem(
              foodId,
              req.quantity(),
              req.variant() == null ? existing.variant() : req.variant(),
              req.addons() == null ? existing.addons() : req.addons()));
    return save(
        new RawCart(
            c.customerId(), items.isEmpty() ? null : c.restaurantId(), items, c.couponCode()));
  }

  public CartView remove(String id) {
    return update(id, new UpdateItemRequest(0, null, List.of()));
  }

  public void clear() {
    redis.delete(key());
  }

  public CartView applyCoupon(String code) {
    RawCart c = load();
    Coupon cp =
        coupons
            .findByCodeIgnoreCaseAndActiveTrue(code)
            .orElseThrow(() -> bad("INVALID_COUPON", "Coupon is invalid"));
    CartView before = calculate(new RawCart(c.customerId(), c.restaurantId(), c.items(), null));
    validate(cp, before);
    return save(
        new RawCart(c.customerId(), c.restaurantId(), c.items(), cp.getCode().toUpperCase()));
  }

  public CartView removeCoupon() {
    RawCart c = load();
    return save(new RawCart(c.customerId(), c.restaurantId(), c.items(), null));
  }

  private CartView calculate(RawCart cart) {
    if (cart.items().isEmpty()) return empty();
    Restaurant restaurant = catalog.restaurantEntity(cart.restaurantId());
    List<CartItemView> views = new ArrayList<>();
    BigDecimal subtotal = BigDecimal.ZERO;
    for (RawItem raw : cart.items()) {
      FoodItem f = catalog.foodEntity(raw.foodItemId());
      if (!f.getRestaurantId().equals(cart.restaurantId()))
        throw bad("INVALID_CART", "Cart item restaurant mismatch");
      BigDecimal unit = f.effectivePrice();
      if (raw.variant() != null)
        unit =
            f.getVariants() == null
                ? unit
                : f.getVariants().stream()
                    .filter(v -> v.name().equalsIgnoreCase(raw.variant()))
                    .findFirst()
                    .map(FoodItem.Variant::price)
                    .orElse(unit);
      if (f.getAddons() != null)
        for (String a : raw.addons())
          unit =
              unit.add(
                  f.getAddons().stream()
                      .filter(x -> x.name().equalsIgnoreCase(a))
                      .findFirst()
                      .map(FoodItem.Addon::price)
                      .orElse(BigDecimal.ZERO));
      BigDecimal total = unit.multiply(BigDecimal.valueOf(raw.quantity()));
      subtotal = subtotal.add(total);
      views.add(
          new CartItemView(
              f.getFoodItemId(),
              f.getName(),
              raw.quantity(),
              money(unit),
              raw.variant(),
              raw.addons(),
              money(total),
              f.getImageUrl()));
    }
    BigDecimal discount = BigDecimal.ZERO;
    if (cart.couponCode() != null) {
      Coupon cp = coupons.findByCodeIgnoreCaseAndActiveTrue(cart.couponCode()).orElse(null);
      if (cp != null) {
        CartView interim =
            new CartView(
                current.id(),
                cart.restaurantId(),
                views,
                money(subtotal),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                restaurant.getDeliveryFee(),
                restaurant.getPackingCharge(),
                PLATFORM,
                BigDecimal.ZERO,
                null);
        validate(cp, interim);
        discount =
            cp.getDiscountType() == Coupon.DiscountType.FLAT
                ? cp.getDiscountValue()
                : subtotal
                    .multiply(cp.getDiscountValue())
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        if (cp.getMaximumDiscount() != null) discount = discount.min(cp.getMaximumDiscount());
      }
    }
    BigDecimal tax = subtotal.subtract(discount).multiply(TAX);
    BigDecimal grand =
        subtotal
            .subtract(discount)
            .add(tax)
            .add(nvl(restaurant.getDeliveryFee()))
            .add(nvl(restaurant.getPackingCharge()))
            .add(PLATFORM);
    return new CartView(
        current.id(),
        cart.restaurantId(),
        views,
        money(subtotal),
        money(discount),
        money(tax),
        money(nvl(restaurant.getDeliveryFee())),
        money(nvl(restaurant.getPackingCharge())),
        PLATFORM,
        money(grand),
        cart.couponCode());
  }

  private void validate(Coupon c, CartView cart) {
    couponUsages.validate(c, current.id());
    Instant now = Instant.now();
    if ((c.getStartDate() != null && now.isBefore(c.getStartDate()))
        || (c.getExpiryDate() != null && now.isAfter(c.getExpiryDate())))
      throw bad("COUPON_EXPIRED", "Coupon is not active");
    if (c.getRestaurantId() != null && !c.getRestaurantId().equals(cart.restaurantId()))
      throw bad("COUPON_NOT_APPLICABLE", "Coupon is not valid for this restaurant");
    if (c.getMinimumOrder() != null && cart.subtotal().compareTo(c.getMinimumOrder()) < 0)
      throw bad("MINIMUM_ORDER_NOT_MET", "Minimum order amount not met");
  }

  private RawCart load() {
    String value = redis.opsForValue().get(key());
    if (value == null) return new RawCart(current.id(), null, List.of(), null);
    try {
      return json.readValue(value, new TypeReference<>() {});
    } catch (Exception e) {
      throw new IllegalStateException("Invalid cart data", e);
    }
  }

  private CartView save(RawCart c) {
    CartView calculated = calculate(c);
    try {
      redis.opsForValue().set(key(), json.writeValueAsString(c), 7, TimeUnit.DAYS);
      return calculated;
    } catch (Exception e) {
      throw new IllegalStateException("Unable to save cart", e);
    }
  }

  private String key() {
    return "cart:" + current.id();
  }

  private CartView empty() {
    return new CartView(
        current.id(),
        null,
        List.of(),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        PLATFORM,
        BigDecimal.ZERO,
        null);
  }

  private static BigDecimal money(BigDecimal v) {
    return nvl(v).setScale(2, RoundingMode.HALF_UP);
  }

  private static BigDecimal nvl(BigDecimal v) {
    return v == null ? BigDecimal.ZERO : v;
  }

  private BusinessException bad(String c, String m) {
    return new BusinessException(c, m, HttpStatus.BAD_REQUEST);
  }

  public record RawCart(
      String customerId, String restaurantId, List<RawItem> items, String couponCode) {
    public RawCart {
      items = items == null ? List.of() : items;
    }
  }

  public record RawItem(String foodItemId, int quantity, String variant, List<String> addons) {
    public RawItem {
      addons = addons == null ? List.of() : addons;
    }
  }
}
