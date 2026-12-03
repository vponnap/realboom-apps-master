package com.fooddelivery.customer.checkout.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.address.model.Address;
import com.fooddelivery.customer.address.repository.AddressRepository;
import com.fooddelivery.customer.cart.dto.CartDtos.CartView;
import com.fooddelivery.customer.cart.service.CartService;
import com.fooddelivery.customer.catalog.dto.CatalogDtos.RestaurantView;
import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.redis.RedisKeyPolicy;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CheckoutService {
  private static final Duration CHECKOUT_TTL = Duration.ofMinutes(15);
  private final CartService carts;
  private final AddressRepository addresses;
  private final CatalogService catalog;
  private final CurrentCustomer current;
  private final StringRedisTemplate redis;
  private final RedisKeyPolicy keys;
  private final ObjectMapper json;

  public CheckoutService(
      CartService carts,
      AddressRepository addresses,
      CatalogService catalog,
      CurrentCustomer current,
      StringRedisTemplate redis,
      RedisKeyPolicy keys,
      ObjectMapper json) {
    this.carts = carts;
    this.addresses = addresses;
    this.catalog = catalog;
    this.current = current;
    this.redis = redis;
    this.keys = keys;
    this.json = json;
  }

  public CheckoutView create(CheckoutRequest request, String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new BusinessException(
          "IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required", HttpStatus.BAD_REQUEST);
    }
    String replayKey = "checkout-idempotency:" + current.id() + ":" + idempotencyKey;
    String replay = redis.opsForValue().get(replayKey);
    if (replay != null) return read(replay);

    Address address =
        addresses
            .findByAddressIdAndCustomerId(request.addressId(), current.id())
            .orElseThrow(
                () ->
                    new BusinessException(
                        "ADDRESS_NOT_FOUND", "Delivery address not found", HttpStatus.NOT_FOUND));
    CartView cart = carts.get();
    if (cart.items().isEmpty()) {
      throw new BusinessException("EMPTY_CART", "Cart is empty", HttpStatus.BAD_REQUEST);
    }
    var restaurantEntity = catalog.restaurantEntity(cart.restaurantId());
    if (!restaurantEntity.isCurrentlyOpen()) {
      throw new BusinessException(
          "RESTAURANT_CLOSED", "Restaurant is not accepting orders", HttpStatus.CONFLICT);
    }
    RestaurantView restaurant = catalog.restaurant(restaurantEntity);
    CheckoutView result =
        new CheckoutView(
            UUID.randomUUID().toString(),
            restaurant,
            cart,
            new AddressSnapshot(
                address.getAddressId(),
                address.getHouseNumber(),
                address.getStreet(),
                address.getArea(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getLatitude(),
                address.getLongitude()),
            restaurant.deliveryTime() + 15,
            Instant.now().plus(CHECKOUT_TTL));
    write(keys.checkout(current.id()), result);
    write(replayKey, result);
    return result;
  }

  public CheckoutView getActive() {
    String value = redis.opsForValue().get(keys.checkout(current.id()));
    if (value == null) {
      throw new BusinessException("CHECKOUT_EXPIRED", "Checkout session expired", HttpStatus.GONE);
    }
    return read(value);
  }

  public CheckoutView require(String sessionId, String addressId) {
    CheckoutView checkout = getActive();
    if (sessionId == null || !checkout.checkoutSessionId().equals(sessionId)) {
      throw new BusinessException(
          "CHECKOUT_SESSION_INVALID", "Checkout session is invalid", HttpStatus.CONFLICT);
    }
    if (checkout.expiresAt().isBefore(Instant.now())) {
      throw new BusinessException("CHECKOUT_EXPIRED", "Checkout session expired", HttpStatus.GONE);
    }
    if (!checkout.deliveryAddress().addressId().equals(addressId)) {
      throw new BusinessException(
          "CHECKOUT_ADDRESS_CHANGED", "Checkout address does not match", HttpStatus.CONFLICT);
    }
    CartView currentCart = carts.get();
    if (!checkout.cart().equals(currentCart)) {
      throw new BusinessException(
          "CART_CHANGED", "Cart changed after checkout; review totals again", HttpStatus.CONFLICT);
    }
    return checkout;
  }

  public void complete(String sessionId) {
    CheckoutView checkout = getActive();
    if (checkout.checkoutSessionId().equals(sessionId)) redis.delete(keys.checkout(current.id()));
  }

  private void write(String key, CheckoutView value) {
    try {
      redis.opsForValue().set(key, json.writeValueAsString(value), CHECKOUT_TTL);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Unable to persist checkout", exception);
    }
  }

  private CheckoutView read(String value) {
    try {
      return json.readValue(value, CheckoutView.class);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Unable to read checkout", exception);
    }
  }

  public record CheckoutRequest(String addressId) {}

  public record AddressSnapshot(
      String addressId,
      String houseNumber,
      String street,
      String area,
      String city,
      String state,
      String postalCode,
      double latitude,
      double longitude) {}

  public record CheckoutView(
      String checkoutSessionId,
      RestaurantView restaurant,
      CartView cart,
      AddressSnapshot deliveryAddress,
      int estimatedDeliveryMinutes,
      Instant expiresAt) {}
}
