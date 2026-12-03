package com.fooddelivery.customer.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * A platform operator signed in to the staff portal, acting in the food admin. It has the admin
 * role of this product (so it reaches the admin API) and nothing else; it is not an account of this
 * product and has no password.
 */
public record PlatformOperatorPrincipal(String operatorId) implements UserDetails {
  /**
   * Prefix that keeps a portal user id from being mistaken for one of this product's own account
   * ids.
   */
  public static final String USERNAME_PREFIX = "platform:";

  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
  }

  public String getPassword() {
    return "";
  }

  public String getUsername() {
    return USERNAME_PREFIX + operatorId;
  }
}
