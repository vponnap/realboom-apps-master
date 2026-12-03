package com.fooddelivery.customer.delivery.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.delivery.model.DeliveryTracking;
import com.fooddelivery.customer.delivery.service.DeliveryTrackingService;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/delivery")
public class DeliveryTrackingController {
  private final DeliveryTrackingService service;

  public DeliveryTrackingController(DeliveryTrackingService service) {
    this.service = service;
  }

  @GetMapping("/orders/{orderId}")
  public ApiResponse<DeliveryView> get(@PathVariable String orderId) {
    return ApiResponse.success(
        "Delivery tracking loaded", DeliveryView.of(service.getForCustomer(orderId)));
  }

  @PostMapping("/orders/{orderId}/assign")
  @PreAuthorize("hasAnyRole('ADMIN','RESTAURANT_OWNER')")
  public ApiResponse<DeliveryView> assign(
      @PathVariable String orderId, @RequestBody DeliveryTrackingService.Assignment assignment) {
    return ApiResponse.success(
        "Delivery assigned", DeliveryView.of(service.assign(orderId, assignment)));
  }

  @PutMapping("/orders/{orderId}/location")
  @PreAuthorize("hasAnyRole('ADMIN','DELIVERY_PARTNER')")
  public ApiResponse<DeliveryView> location(
      @PathVariable String orderId, @RequestBody DeliveryTrackingService.LocationUpdate update) {
    return ApiResponse.success(
        "Delivery location updated", DeliveryView.of(service.updateLocation(orderId, update)));
  }

  public record DeliveryView(
      String trackingId,
      String orderId,
      String partnerId,
      String partnerName,
      String partnerMobile,
      double latitude,
      double longitude,
      DeliveryTracking.DeliveryState state,
      Instant assignedAt,
      Instant updatedAt) {
    static DeliveryView of(DeliveryTracking tracking) {
      return new DeliveryView(
          tracking.getTrackingId(),
          tracking.getOrderId(),
          tracking.getDeliveryPartnerId(),
          tracking.getDeliveryPartnerName(),
          tracking.getDeliveryPartnerMobile(),
          tracking.getLatitude(),
          tracking.getLongitude(),
          tracking.getState(),
          tracking.getAssignedAt(),
          tracking.getUpdatedAt());
    }
  }
}
