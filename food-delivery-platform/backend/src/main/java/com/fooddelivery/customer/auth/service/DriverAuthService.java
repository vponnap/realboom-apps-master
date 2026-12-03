package com.fooddelivery.customer.auth.service;

import com.fooddelivery.customer.admin.model.DeliveryPartner;
import com.fooddelivery.customer.delivery.repository.DeliveryPartnerRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.security.*;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class DriverAuthService {
  private final DeliveryPartnerRepository drivers;
  private final PasswordEncoder encoder;
  private final JwtService jwt;
  private final RefreshTokenStore tokens;

  public DriverAuthService(
      DeliveryPartnerRepository drivers,
      PasswordEncoder encoder,
      JwtService jwt,
      RefreshTokenStore tokens) {
    this.drivers = drivers;
    this.encoder = encoder;
    this.jwt = jwt;
    this.tokens = tokens;
  }

  public Response login(Login request) {
    DeliveryPartner driver = drivers.findByMobile(request.mobile()).orElseThrow(this::unauthorized);
    if (driver.getPassword() == null || !encoder.matches(request.password(), driver.getPassword()))
      throw unauthorized();
    if (!"ACTIVE".equals(driver.getStatus()))
      throw new BusinessException(
          "DRIVER_NOT_ACTIVE", "Driver is not active", HttpStatus.FORBIDDEN);
    return response(driver);
  }

  public Response refresh(Refresh request) {
    try {
      String id = jwt.subject(request.refreshToken(), "refresh");
      if (!tokens.consume(id, request.refreshToken())) throw unauthorized();
      return response(drivers.findById(id).orElseThrow(this::unauthorized));
    } catch (JwtException e) {
      throw unauthorized();
    }
  }

  private Response response(DeliveryPartner d) {
    DriverPrincipal p = new DriverPrincipal(d);
    String access = jwt.access(p), refresh = jwt.refresh(p);
    tokens.save(d.getDeliveryPartnerId(), refresh);
    return new Response(
        d.getDeliveryPartnerId(), d.getName(), access, refresh, jwt.accessExpirySeconds());
  }

  private BusinessException unauthorized() {
    return new BusinessException(
        "INVALID_DRIVER_CREDENTIALS", "Invalid driver credentials", HttpStatus.UNAUTHORIZED);
  }

  public record Login(String mobile, String password) {}

  public record Refresh(String refreshToken) {}

  public record Response(
      String driverId, String name, String accessToken, String refreshToken, long expiresIn) {}
}
