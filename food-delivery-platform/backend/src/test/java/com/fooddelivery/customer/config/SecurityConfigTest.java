package com.fooddelivery.customer.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.delivery.repository.DeliveryPartnerRepository;
import com.fooddelivery.customer.security.JwtAuthenticationFilter;
import com.fooddelivery.customer.security.JwtService;
import com.fooddelivery.customer.security.PlatformTokenService;
import com.fooddelivery.customer.security.RateLimitFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SecurityConfigTest.ProbeController.class)
@org.springframework.test.context.ContextConfiguration(
    classes = {
      SecurityConfig.class, SecurityConfigTest.ProbeController.class,
      JwtAuthenticationFilter.class, RateLimitFilter.class
    })
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, RateLimitFilter.class})
class SecurityConfigTest {
  @org.springframework.web.bind.annotation.RestController
  static class ProbeController {
    @org.springframework.web.bind.annotation.GetMapping("/api/v1/profile")
    String profile() {
      return "ok";
    }
  }

  @Autowired MockMvc mvc;
  @MockitoBean JwtService jwt;
  @MockitoBean PlatformTokenService platformTokens;
  @MockitoBean CustomerRepository customers;
  @MockitoBean AdminUserRepository admins;
  @MockitoBean DeliveryPartnerRepository drivers;
  @MockitoBean StringRedisTemplate redis;

  @Test
  void missingAccessTokenReturnsUnauthorized() throws Exception {
    mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
  }

  @Test
  void rejectedAccessTokenReturnsUnauthorized() throws Exception {
    org.mockito.Mockito.when(jwt.subject("expired", "access"))
        .thenThrow(new IllegalArgumentException("Expired token"));
    mvc.perform(get("/api/v1/profile").header("Authorization", "Bearer expired"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "CUSTOMER")
  void authenticatedCustomerWithoutAdminRoleStillGetsForbidden() throws Exception {
    mvc.perform(get("/api/v1/admin/customers")).andExpect(status().isForbidden());
  }

  @Test
  void aPlatformOperatorTokenPassesTheAdminRule() throws Exception {
    org.mockito.Mockito.when(jwt.subject("portal", "access"))
        .thenThrow(new IllegalArgumentException("Not our token"));
    org.mockito.Mockito.when(platformTokens.operatorId("portal"))
        .thenReturn(java.util.Optional.of("portal-user"));

    // Security lets the request through; the probe app has no handler for the path, so it ends in
    // 404 (not 401 or 403).
    mvc.perform(get("/api/v1/admin/customers").header("Authorization", "Bearer portal"))
        .andExpect(status().isNotFound());
  }

  @Test
  void aTokenThatIsNeitherOursNorAnOperatorsStillGetsUnauthorized() throws Exception {
    org.mockito.Mockito.when(jwt.subject("other", "access"))
        .thenThrow(new IllegalArgumentException("Not our token"));
    org.mockito.Mockito.when(platformTokens.operatorId("other"))
        .thenReturn(java.util.Optional.empty());

    mvc.perform(get("/api/v1/admin/customers").header("Authorization", "Bearer other"))
        .andExpect(status().isUnauthorized());
  }
}
