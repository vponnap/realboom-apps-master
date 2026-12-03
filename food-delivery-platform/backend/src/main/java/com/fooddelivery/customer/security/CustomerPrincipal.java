package com.fooddelivery.customer.security;

import com.fooddelivery.customer.customer.model.Customer;
import java.util.Collection;
import org.springframework.security.core.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record CustomerPrincipal(Customer customer) implements UserDetails {
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return customer.getRoles().stream()
        .map(r -> new SimpleGrantedAuthority("ROLE_" + r.name()))
        .toList();
  }

  public String getPassword() {
    return customer.getPassword();
  }

  public String getUsername() {
    return customer.getCustomerId();
  }

  public boolean isAccountNonExpired() {
    return true;
  }

  public boolean isAccountNonLocked() {
    return customer.getAccountStatus().name().equals("ACTIVE");
  }

  public boolean isCredentialsNonExpired() {
    return true;
  }

  public boolean isEnabled() {
    return isAccountNonLocked();
  }
}
