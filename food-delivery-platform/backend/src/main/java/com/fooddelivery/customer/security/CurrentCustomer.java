package com.fooddelivery.customer.security;

import com.fooddelivery.customer.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentCustomer {
  public String id() {
    Object p = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    if (p instanceof CustomerPrincipal cp) return cp.customer().getCustomerId();
    if (p instanceof AdminPrincipal ap) return ap.admin().getAdminId();
    throw new BusinessException("UNAUTHORIZED", "Authentication required", HttpStatus.UNAUTHORIZED);
  }
}
