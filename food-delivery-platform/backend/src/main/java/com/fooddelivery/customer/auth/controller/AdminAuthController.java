package com.fooddelivery.customer.auth.controller;

import com.fooddelivery.customer.auth.dto.*;
import com.fooddelivery.customer.auth.service.AdminAuthService;
import com.fooddelivery.customer.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/admin")
public class AdminAuthController {
  private final AdminAuthService service;

  public AdminAuthController(AdminAuthService service) {
    this.service = service;
  }

  @PostMapping("/register")
  ResponseEntity<ApiResponse<AuthResponse>> register(
      @Valid @RequestBody AdminRegisterRequest request) {
    RegisterRequest registration =
        new RegisterRequest(
            request.firstName(),
            request.lastName(),
            request.email(),
            request.mobile(),
            request.password());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success("Administrator registered", service.register(registration)));
  }

  @PostMapping("/login")
  ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
    return ApiResponse.success("Administrator login successful", service.login(request));
  }

  @PostMapping("/refresh")
  ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
    return ApiResponse.success("Administrator token refreshed", service.refresh(request));
  }

  @PostMapping("/logout")
  ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
    service.logout(request);
    return ApiResponse.success("Administrator logged out", null);
  }

  public record AdminRegisterRequest(
      @jakarta.validation.constraints.NotBlank String firstName,
      @jakarta.validation.constraints.NotBlank String lastName,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email,
      @jakarta.validation.constraints.NotBlank
          @jakarta.validation.constraints.Pattern(regexp = "^[1-9][0-9]{7,14}$")
          String mobile,
      @jakarta.validation.constraints.NotBlank
          @jakarta.validation.constraints.Size(min = 8, max = 72)
          String password) {}
}
