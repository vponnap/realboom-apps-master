package com.fooddelivery.customer.auth.controller;

import com.fooddelivery.customer.auth.service.DriverAuthService;
import com.fooddelivery.customer.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/driver")
public class DriverAuthController {
  private final DriverAuthService service;

  public DriverAuthController(DriverAuthService service) {
    this.service = service;
  }

  @PostMapping("/login")
  ApiResponse<DriverAuthService.Response> login(
      @Valid @RequestBody DriverAuthService.Login request) {
    return ApiResponse.success("Driver login successful", service.login(request));
  }

  @PostMapping("/refresh")
  ApiResponse<DriverAuthService.Response> refresh(
      @Valid @RequestBody DriverAuthService.Refresh request) {
    return ApiResponse.success("Driver token refreshed", service.refresh(request));
  }
}
