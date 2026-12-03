package com.fooddelivery.customer.order.service;

import com.fooddelivery.customer.address.repository.AddressRepository;
import com.fooddelivery.customer.cart.dto.CartDtos.AddItemRequest;
import com.fooddelivery.customer.cart.dto.CartDtos.CartView;
import com.fooddelivery.customer.cart.service.CartService;
import com.fooddelivery.customer.checkout.service.CheckoutService;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.time.Instant;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OrderService {
  private final OrderRepository orders;
  private final AddressRepository addresses;
  private final CartService cart;
  private final CurrentCustomer current;
  private final CheckoutService checkout;

  public OrderService(
      OrderRepository o,
      AddressRepository a,
      CartService c,
      CurrentCustomer u,
      CheckoutService checkout) {
    orders = o;
    addresses = a;
    cart = c;
    current = u;
    this.checkout = checkout;
  }

  public Order create(CreateOrderRequest r, String key) {
    if (key == null || key.isBlank())
      throw new BusinessException(
          "IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required", HttpStatus.BAD_REQUEST);
    var existing = orders.findByCustomerIdAndIdempotencyKey(current.id(), key);
    if (existing.isPresent()) return existing.get();
    addresses
        .findByAddressIdAndCustomerId(r.addressId(), current.id())
        .orElseThrow(
            () ->
                new BusinessException(
                    "ADDRESS_NOT_FOUND", "Address not found", HttpStatus.NOT_FOUND));
    var snapshot = checkout.require(r.checkoutSessionId(), r.addressId());
    CartView c = snapshot.cart();
    if (c.items().isEmpty())
      throw new BusinessException("EMPTY_CART", "Cart is empty", HttpStatus.BAD_REQUEST);
    Order order =
        Order.builder()
            .orderNumber("FD" + Instant.now().toEpochMilli())
            .customerId(current.id())
            .restaurantId(c.restaurantId())
            .addressId(r.addressId())
            .items(c.items())
            .subtotal(c.subtotal())
            .tax(c.tax())
            .deliveryFee(c.deliveryFee())
            .packingCharge(c.packingCharge())
            .platformFee(c.platformFee())
            .discount(c.discount())
            .totalAmount(c.grandTotal())
            .couponCode(c.couponCode())
            .paymentStatus(Order.PaymentStatus.PENDING)
            .orderStatus(Order.OrderStatus.PAYMENT_PENDING)
            .specialInstructions(r.specialInstructions())
            .idempotencyKey(key)
            .checkoutSessionId(r.checkoutSessionId())
            .build();
    Order saved = orders.save(order);
    checkout.complete(r.checkoutSessionId());
    return saved;
  }

  public Page<Order> list(int page, int size) {
    return orders.findByCustomerIdOrderByCreatedAtDesc(
        current.id(), PageRequest.of(page, Math.min(size, 50)));
  }

  public Order get(String id) {
    return orders
        .findByOrderIdAndCustomerId(id, current.id())
        .orElseThrow(
            () ->
                new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND));
  }

  public Order findAny(String id) {
    return orders
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException("ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND));
  }

  public Order updateStatus(String id, Order.OrderStatus status) {
    Order order = findAny(id);
    order.setOrderStatus(status);
    return orders.save(order);
  }

  public Order cancel(String id) {
    Order o = get(id);
    if (o.getOrderStatus() == Order.OrderStatus.DELIVERED
        || o.getOrderStatus() == Order.OrderStatus.CANCELLED)
      throw new BusinessException(
          "ORDER_CANNOT_BE_CANCELLED", "Order cannot be cancelled", HttpStatus.CONFLICT);
    o.setOrderStatus(
        o.getPaymentStatus() == Order.PaymentStatus.SUCCESS
            ? Order.OrderStatus.REFUND_PENDING
            : Order.OrderStatus.CANCELLED);
    return orders.save(o);
  }

  public CartView reorder(String id) {
    Order previous = get(id);
    cart.clear();
    CartView result = null;
    for (var item : previous.getItems()) {
      result =
          cart.add(
              new AddItemRequest(
                  item.foodItemId(), item.quantity(), item.variant(), item.addons()));
    }
    if (result == null) {
      throw new BusinessException("ORDER_HAS_NO_ITEMS", "Order has no items", HttpStatus.CONFLICT);
    }
    return result;
  }

  public record CreateOrderRequest(
      String checkoutSessionId, String addressId, String specialInstructions) {}
}
