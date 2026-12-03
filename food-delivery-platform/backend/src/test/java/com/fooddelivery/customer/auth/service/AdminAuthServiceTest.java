package com.fooddelivery.customer.auth.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fooddelivery.customer.admin.model.AdminUser;
import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.auth.dto.LoginRequest;
import com.fooddelivery.customer.auth.dto.RegisterRequest;
import com.fooddelivery.customer.customer.model.Role;
import com.fooddelivery.customer.security.JwtService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AdminAuthServiceTest {
  private final AdminUserRepository admins = mock(AdminUserRepository.class);
  private final RefreshTokenStore refreshTokens = mock(RefreshTokenStore.class);
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
  private final JwtService jwt =
      new JwtService(
          "admin-auth-test-secret-key-with-at-least-thirty-two-bytes", 900_000, 2_592_000_000L);
  private AdminAuthService service;

  @BeforeEach
  void setup() {
    service = new AdminAuthService(admins, encoder, jwt, refreshTokens);
    when(admins.save(any(AdminUser.class)))
        .thenAnswer(
            invocation -> {
              AdminUser admin = invocation.getArgument(0);
              admin.setAdminId("admin-1");
              return admin;
            });
  }

  @Test
  void registersAdminInDedicatedStoreWithAdminRole() {
    var response =
        service.register(
            new RegisterRequest(
                "Platform", "Admin", "admin@example.com", "919999999998", "Password1!"));

    assertThat(response.role()).isEqualTo(Role.ADMIN);
    assertThat(response.customerId()).isEqualTo("admin-1");
    verify(admins).save(any(AdminUser.class));
  }

  @Test
  void authenticatesOnlyDedicatedActiveAdmin() {
    AdminUser admin =
        AdminUser.builder()
            .adminId("admin-1")
            .firstName("Platform")
            .email("admin@example.com")
            .mobile("919999999998")
            .password(encoder.encode("Password1!"))
            .build();
    when(admins.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));

    assertThat(service.login(new LoginRequest("admin@example.com", "Password1!")).role())
        .isEqualTo(Role.ADMIN);
  }
}
