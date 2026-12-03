package com.fooddelivery.customer.auth.service;

import com.fooddelivery.customer.auth.dto.*;
import com.fooddelivery.customer.customer.model.*;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.security.*;
import io.jsonwebtoken.JwtException;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
  private final CustomerRepository customers;
  private final PasswordEncoder encoder;
  private final JwtService jwt;
  private final RefreshTokenStore refreshTokens;

  public AuthService(
      CustomerRepository customers,
      PasswordEncoder encoder,
      JwtService jwt,
      RefreshTokenStore refreshTokens) {
    this.customers = customers;
    this.encoder = encoder;
    this.jwt = jwt;
    this.refreshTokens = refreshTokens;
  }

  public AuthResponse register(RegisterRequest r) {
    String email = r.email().trim().toLowerCase();
    if (customers.existsByEmailIgnoreCase(email))
      throw new BusinessException(
          "EMAIL_ALREADY_REGISTERED", "Email is already registered", HttpStatus.CONFLICT);
    if (customers.existsByMobile(r.mobile()))
      throw new BusinessException(
          "MOBILE_ALREADY_REGISTERED", "Mobile is already registered", HttpStatus.CONFLICT);
    Customer c =
        customers.save(
            Customer.builder()
                .firstName(r.firstName().trim())
                .lastName(r.lastName().trim())
                .email(email)
                .mobile(r.mobile())
                .password(encoder.encode(r.password()))
                .build());
    return response(c);
  }

  public AuthResponse login(LoginRequest r) {
    String id = r.identifier().trim();
    Customer c =
        (id.contains("@") ? customers.findByEmailIgnoreCase(id) : customers.findByMobile(id))
            .orElseThrow(() -> unauthorized());
    if (!encoder.matches(r.password(), c.getPassword())) throw unauthorized();
    ensureActive(c);
    return response(c);
  }

  public AuthResponse refresh(RefreshTokenRequest r) {
    try {
      String customerId = jwt.subject(r.refreshToken(), "refresh");
      if (!refreshTokens.consume(customerId, r.refreshToken())) throw unauthorized();
      Customer c = customers.findById(customerId).orElseThrow(this::unauthorized);
      ensureActive(c);
      return response(c);
    } catch (JwtException ex) {
      throw unauthorized();
    }
  }

  public void logout(RefreshTokenRequest request) {
    try {
      String customerId = jwt.subject(request.refreshToken(), "refresh");
      refreshTokens.revoke(customerId, request.refreshToken());
    } catch (JwtException ignored) {
      // Logout remains idempotent for expired, malformed, or already-revoked tokens.
    }
  }

  private AuthResponse response(Customer c) {
    CustomerPrincipal p = new CustomerPrincipal(c);
    String accessToken = jwt.access(p);
    String refreshToken = jwt.refresh(p);
    refreshTokens.save(c.getCustomerId(), refreshToken);
    Role primaryRole =
        c.getRoles().contains(Role.ADMIN) ? Role.ADMIN : c.getRoles().iterator().next();
    return new AuthResponse(
        c.getCustomerId(),
        c.getFirstName(),
        primaryRole,
        Set.copyOf(c.getRoles()),
        accessToken,
        refreshToken,
        jwt.accessExpirySeconds());
  }

  private void ensureActive(Customer customer) {
    if (customer.getAccountStatus() != AccountStatus.ACTIVE)
      throw new BusinessException(
          "ACCOUNT_INACTIVE", "Account is suspended or deactivated", HttpStatus.FORBIDDEN);
  }

  private BusinessException unauthorized() {
    return new BusinessException(
        "INVALID_CREDENTIALS", "Invalid credentials", HttpStatus.UNAUTHORIZED);
  }
}
