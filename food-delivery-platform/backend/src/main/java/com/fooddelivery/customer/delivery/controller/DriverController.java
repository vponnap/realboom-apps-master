package com.fooddelivery.customer.delivery.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.delivery.model.DeliveryAssignment;
import com.fooddelivery.customer.delivery.service.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/driver")
public class DriverController {
  private final DriverDeliveryService service;

  public DriverController(DriverDeliveryService s) {
    service = s;
  }

  @GetMapping("/profile")
  ApiResponse<?> profile() {
    return ApiResponse.success("Driver profile", service.profile());
  }

  @PutMapping("/status")
  ApiResponse<?> status(@RequestBody Status r) {
    return ApiResponse.success("Driver status updated", service.status(r.availability()));
  }

  @GetMapping("/deliveries/available")
  ApiResponse<?> available() {
    return ApiResponse.success("Available deliveries", service.available());
  }

  @GetMapping("/deliveries/current")
  ApiResponse<?> current() {
    return ApiResponse.success("Current delivery", service.current().orElse(null));
  }

  @GetMapping("/deliveries/history")
  ApiResponse<?> history() {
    return ApiResponse.success("Delivery history", service.history());
  }

  @GetMapping("/earnings")
  ApiResponse<?> earnings() {
    BigDecimal total =
        service.history().stream()
            .filter(a -> a.getStatus() == DeliveryAssignment.Status.DELIVERED)
            .map(DeliveryAssignment::getDriverEarning)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return ApiResponse.success(
        "Driver earnings", Map.of("totalEarnings", total, "deliveries", service.history().size()));
  }

  @PostMapping("/location")
  ApiResponse<Void> location(@RequestBody DriverRealtimeService.Location r) {
    service.location(r);
    return ApiResponse.success("Location updated", null);
  }

  @PostMapping("/deliveries/{id}/accept")
  ApiResponse<?> accept(@PathVariable String id) {
    return ApiResponse.success("Delivery accepted", service.accept(id));
  }

  @PostMapping("/deliveries/{id}/reject")
  ApiResponse<?> reject(@PathVariable String id) {
    return ApiResponse.success("Delivery rejected", service.reject(id));
  }

  @PostMapping("/deliveries/{id}/arrived-restaurant")
  ApiResponse<?> arrivedRestaurant(@PathVariable String id) {
    return ApiResponse.success(
        "Arrived at restaurant",
        service.transition(
            id,
            DeliveryAssignment.Status.ACCEPTED,
            DeliveryAssignment.Status.ARRIVED_AT_RESTAURANT));
  }

  @PostMapping("/deliveries/{id}/pickup")
  ApiResponse<?> pickup(@PathVariable String id) {
    return ApiResponse.success(
        "Order picked up",
        service.transition(
            id,
            DeliveryAssignment.Status.ARRIVED_AT_RESTAURANT,
            DeliveryAssignment.Status.PICKED_UP));
  }

  @PostMapping("/deliveries/{id}/start-delivery")
  ApiResponse<?> start(@PathVariable String id) {
    return ApiResponse.success(
        "Delivery started",
        service.transition(
            id, DeliveryAssignment.Status.PICKED_UP, DeliveryAssignment.Status.ON_THE_WAY));
  }

  @PostMapping("/deliveries/{id}/arrived-customer")
  ApiResponse<?> arrivedCustomer(@PathVariable String id) {
    return ApiResponse.success(
        "Arrived at customer",
        service.transition(
            id,
            DeliveryAssignment.Status.ON_THE_WAY,
            DeliveryAssignment.Status.ARRIVED_AT_CUSTOMER));
  }

  @PostMapping("/deliveries/{id}/complete")
  ApiResponse<?> complete(
      @PathVariable String id, @RequestBody(required = false) Complete request) {
    return ApiResponse.success(
        "Delivery completed", service.complete(id, request != null && request.cashCollected()));
  }

  public record Status(String availability) {}

  public record Complete(boolean cashCollected) {}
}
