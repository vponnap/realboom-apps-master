package com.fooddelivery.customer.auth.controller;

import com.fooddelivery.customer.auth.dto.*;
import com.fooddelivery.customer.auth.service.AuthService;
import com.fooddelivery.customer.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AuthService service;

  public AuthController(AuthService service) {
    this.service = service;
  }

  @PostMapping("/register")
  ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest r) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success("Registration successful", service.register(r)));
  }

  @PostMapping("/login")
  ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest r) {
    return ApiResponse.success("Login successful", service.login(r));
  }

  @PostMapping("/refresh")
  ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest r) {
    return ApiResponse.success("Token refreshed", service.refresh(r));
  }

  @PostMapping("/logout")
  ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
    service.logout(request);
    return ApiResponse.success("Logged out", null);
  }
}
