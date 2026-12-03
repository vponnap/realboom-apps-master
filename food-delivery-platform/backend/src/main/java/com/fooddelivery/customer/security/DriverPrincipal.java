package com.fooddelivery.customer.security;

import com.fooddelivery.customer.admin.model.DeliveryPartner;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record DriverPrincipal(DeliveryPartner driver) implements UserDetails {
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_DELIVERY_PARTNER"));
  }

  public String getPassword() {
    return driver.getPassword();
  }

  public String getUsername() {
    return driver.getDeliveryPartnerId();
  }

  public boolean isAccountNonExpired() {
    return true;
  }

  public boolean isAccountNonLocked() {
    return !"BLOCKED".equals(driver.getStatus());
  }

  public boolean isCredentialsNonExpired() {
    return true;
  }

  public boolean isEnabled() {
    return "ACTIVE".equals(driver.getStatus());
  }
}
