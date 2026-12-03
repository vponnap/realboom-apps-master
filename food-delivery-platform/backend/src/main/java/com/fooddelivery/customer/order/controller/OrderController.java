package com.fooddelivery.customer.order.controller;

import com.fooddelivery.customer.cart.dto.CartDtos.CartItemView;
import com.fooddelivery.customer.cart.dto.CartDtos.CartView;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.service.OrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
  private final OrderService service;

  public OrderController(OrderService s) {
    service = s;
  }

  @PostMapping
  ApiResponse<OrderView> create(
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody OrderService.CreateOrderRequest r) {
    return ApiResponse.success("Order created", OrderView.of(service.create(r, key)));
  }

  @GetMapping
  ApiResponse<Page<OrderView>> list(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return ApiResponse.success("Orders loaded", service.list(page, size).map(OrderView::of));
  }

  @GetMapping("/{id}")
  ApiResponse<OrderView> get(@PathVariable String id) {
    return ApiResponse.success("Order loaded", OrderView.of(service.get(id)));
  }

  @PostMapping("/{id}/cancel")
  ApiResponse<OrderView> cancel(@PathVariable String id) {
    return ApiResponse.success("Order cancelled", OrderView.of(service.cancel(id)));
  }

  @PostMapping("/{id}/reorder")
  ApiResponse<CartView> reorder(@PathVariable String id) {
    return ApiResponse.success("Items added to cart", service.reorder(id));
  }

  public record OrderView(
      String orderId,
      String orderNumber,
      String restaurantId,
      String addressId,
      List<CartItemView> items,
      BigDecimal subtotal,
      BigDecimal tax,
      BigDecimal deliveryFee,
      BigDecimal packingCharge,
      BigDecimal platformFee,
      BigDecimal discount,
      BigDecimal totalAmount,
      String couponCode,
      String paymentId,
      Order.PaymentStatus paymentStatus,
      Order.OrderStatus orderStatus,
      String specialInstructions,
      Instant createdAt,
      Instant updatedAt) {
    static OrderView of(Order order) {
      return new OrderView(
          order.getOrderId(),
          order.getOrderNumber(),
          order.getRestaurantId(),
          order.getAddressId(),
          order.getItems(),
          order.getSubtotal(),
          order.getTax(),
          order.getDeliveryFee(),
          order.getPackingCharge(),
          order.getPlatformFee(),
          order.getDiscount(),
          order.getTotalAmount(),
          order.getCouponCode(),
          order.getPaymentId(),
          order.getPaymentStatus(),
          order.getOrderStatus(),
          order.getSpecialInstructions(),
          order.getCreatedAt(),
          order.getUpdatedAt());
    }
  }
}
