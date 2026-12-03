package com.fooddelivery.customer.security;

import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.delivery.repository.DeliveryPartnerRepository;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
  private final JwtService jwt;
  private final PlatformTokenService platformTokens;
  private final CustomerRepository customers;
  private final AdminUserRepository admins;
  private final DeliveryPartnerRepository drivers;

  public JwtAuthenticationFilter(
      JwtService jwt,
      PlatformTokenService platformTokens,
      CustomerRepository customers,
      AdminUserRepository admins,
      DeliveryPartnerRepository drivers) {
    this.jwt = jwt;
    this.platformTokens = platformTokens;
    this.customers = customers;
    this.admins = admins;
    this.drivers = drivers;
  }

  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String h = request.getHeader("Authorization");
    if (h != null
        && h.startsWith("Bearer ")
        && SecurityContextHolder.getContext().getAuthentication() == null) {
      String token = h.substring(7);
      UserDetails principal = ownPrincipal(token);
      if (principal == null) {
        // Not one of this product's tokens: it may be a platform operator's portal token (off
        // unless configured).
        principal =
            platformTokens
                .operatorId(token)
                .<UserDetails>map(PlatformOperatorPrincipal::new)
                .orElse(null);
      }
      if (principal != null) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    principal, null, principal.getAuthorities()));
      }
    }
    chain.doFilter(request, response);
  }

  /**
   * The admin, customer or delivery partner this product's own access token belongs to; null when
   * it is not one.
   */
  private UserDetails ownPrincipal(String token) {
    try {
      String id = jwt.subject(token, "access");
      return admins
          .findById(id)
          .<UserDetails>map(AdminPrincipal::new)
          .orElseGet(
              () ->
                  customers
                      .findById(id)
                      .<UserDetails>map(CustomerPrincipal::new)
                      .orElseGet(
                          () -> drivers.findById(id).map(DriverPrincipal::new).orElse(null)));
    } catch (Exception ignored) {
      return null;
    }
  }
}
