package com.fooddelivery.customer.auth.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fooddelivery.customer.auth.dto.*;
import com.fooddelivery.customer.customer.model.Customer;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.security.JwtService;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.mockito.*;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {
  @Mock CustomerRepository customers;
  @Mock PasswordEncoder encoder;
  @Mock JwtService jwt;
  @Mock RefreshTokenStore refreshTokens;
  AuthService service;

  @BeforeEach
  void setup() {
    MockitoAnnotations.openMocks(this);
    service = new AuthService(customers, encoder, jwt, refreshTokens);
  }

  @Test
  void loginAcceptsEmailAndReturnsTokens() {
    Customer c =
        Customer.builder()
            .customerId("c1")
            .email("a@b.com")
            .password("hash")
            .firstName("A")
            .build();
    when(customers.findByEmailIgnoreCase("a@b.com")).thenReturn(Optional.of(c));
    when(encoder.matches("password", "hash")).thenReturn(true);
    when(jwt.access(any())).thenReturn("access");
    when(jwt.refresh(any())).thenReturn("refresh");
    when(jwt.accessExpirySeconds()).thenReturn(900L);
    AuthResponse result = service.login(new LoginRequest("a@b.com", "password"));
    assertEquals("access", result.accessToken());
  }

  @Test
  void registrationRejectsDuplicateEmailBeforeEncodingPassword() {
    when(customers.existsByEmailIgnoreCase("existing@example.com")).thenReturn(true);

    BusinessException error =
        assertThrows(
            BusinessException.class,
            () ->
                service.register(
                    new RegisterRequest(
                        "Existing",
                        "Customer",
                        "existing@example.com",
                        "919999999999",
                        "Password1!")));

    assertEquals("EMAIL_ALREADY_REGISTERED", error.getCode());
    verifyNoInteractions(encoder);
  }
}
