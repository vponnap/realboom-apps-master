package com.fooddelivery.customer.auth.service;

import com.fooddelivery.customer.admin.model.AdminUser;
import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.auth.dto.*;
import com.fooddelivery.customer.customer.model.Role;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.security.*;
import io.jsonwebtoken.JwtException;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {
  private final AdminUserRepository admins;
  private final PasswordEncoder encoder;
  private final JwtService jwt;
  private final RefreshTokenStore refreshTokens;

  public AdminAuthService(
      AdminUserRepository admins,
      PasswordEncoder encoder,
      JwtService jwt,
      RefreshTokenStore refreshTokens) {
    this.admins = admins;
    this.encoder = encoder;
    this.jwt = jwt;
    this.refreshTokens = refreshTokens;
  }

  public AuthResponse register(RegisterRequest request) {
    String email = request.email().trim().toLowerCase();
    if (admins.existsByEmailIgnoreCase(email) || admins.existsByMobile(request.mobile())) {
      throw new BusinessException(
          "ADMIN_ALREADY_REGISTERED",
          "Admin email or mobile is already registered",
          HttpStatus.CONFLICT);
    }
    AdminUser admin =
        admins.save(
            AdminUser.builder()
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .email(email)
                .mobile(request.mobile())
                .password(encoder.encode(request.password()))
                .build());
    return response(admin);
  }

  public AuthResponse login(LoginRequest request) {
    String identifier = request.identifier().trim();
    AdminUser admin =
        (identifier.contains("@")
                ? admins.findByEmailIgnoreCase(identifier)
                : admins.findByMobile(identifier))
            .orElseThrow(this::unauthorized);
    if (!encoder.matches(request.password(), admin.getPassword())) throw unauthorized();
    ensureActive(admin);
    return response(admin);
  }

  public AuthResponse refresh(RefreshTokenRequest request) {
    try {
      String adminId = jwt.subject(request.refreshToken(), "refresh");
      if (!refreshTokens.consume(adminId, request.refreshToken())) throw unauthorized();
      AdminUser admin = admins.findById(adminId).orElseThrow(this::unauthorized);
      ensureActive(admin);
      return response(admin);
    } catch (JwtException exception) {
      throw unauthorized();
    }
  }

  public void logout(RefreshTokenRequest request) {
    try {
      String adminId = jwt.subject(request.refreshToken(), "refresh");
      refreshTokens.revoke(adminId, request.refreshToken());
    } catch (JwtException ignored) {
      // Logout is idempotent.
    }
  }

  private AuthResponse response(AdminUser admin) {
    AdminPrincipal principal = new AdminPrincipal(admin);
    String accessToken = jwt.access(principal);
    String refreshToken = jwt.refresh(principal);
    refreshTokens.save(admin.getAdminId(), refreshToken);
    return new AuthResponse(
        admin.getAdminId(),
        admin.getFirstName(),
        Role.ADMIN,
        Set.of(Role.ADMIN),
        accessToken,
        refreshToken,
        jwt.accessExpirySeconds());
  }

  private void ensureActive(AdminUser admin) {
    if (!"ACTIVE".equals(admin.getStatus())) {
      throw new BusinessException(
          "ADMIN_INACTIVE", "Administrator account is inactive", HttpStatus.FORBIDDEN);
    }
  }

  private BusinessException unauthorized() {
    return new BusinessException(
        "INVALID_CREDENTIALS", "Invalid administrator credentials", HttpStatus.UNAUTHORIZED);
  }
}
