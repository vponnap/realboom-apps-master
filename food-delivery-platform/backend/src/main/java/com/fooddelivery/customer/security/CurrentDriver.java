package com.fooddelivery.customer.security;

import com.fooddelivery.customer.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentDriver {
  public DriverPrincipal principal() {
    Object value = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    if (value instanceof DriverPrincipal driver) return driver;
    throw new BusinessException(
        "DRIVER_UNAUTHORIZED", "Driver authentication required", HttpStatus.UNAUTHORIZED);
  }

  public String id() {
    return principal().driver().getDeliveryPartnerId();
  }
}
