package com.fooddelivery.customer.security;

import com.fooddelivery.customer.admin.model.AdminUser;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record AdminPrincipal(AdminUser admin) implements UserDetails {
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
  }

  public String getPassword() {
    return admin.getPassword();
  }

  public String getUsername() {
    return admin.getAdminId();
  }

  public boolean isAccountNonExpired() {
    return true;
  }

  public boolean isAccountNonLocked() {
    return "ACTIVE".equals(admin.getStatus());
  }

  public boolean isCredentialsNonExpired() {
    return true;
  }

  public boolean isEnabled() {
    return isAccountNonLocked();
  }
}
