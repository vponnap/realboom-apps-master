package com.fooddelivery.customer.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fooddelivery.customer.admin.model.AdminUser;
import com.fooddelivery.customer.admin.repository.AdminUserRepository;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.delivery.repository.DeliveryPartnerRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {
  private static final String OWN_SECRET = "this-products-own-jwt-secret-is-long-enough-123";
  private static final String PLATFORM_SECRET =
      "platform-signing-secret-of-at-least-32-bytes-long!";

  private final JwtService jwt = new JwtService(OWN_SECRET, 60_000, 120_000);
  private final CustomerRepository customers = mock(CustomerRepository.class);
  private final AdminUserRepository admins = mock(AdminUserRepository.class);
  private final DeliveryPartnerRepository drivers = mock(DeliveryPartnerRepository.class);

  @BeforeEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @AfterEach
  void clearContextAfter() {
    SecurityContextHolder.clearContext();
  }

  private JwtAuthenticationFilter filter(String platformSecret) {
    return new JwtAuthenticationFilter(
        jwt, new PlatformTokenService(platformSecret), customers, admins, drivers);
  }

  private Authentication run(JwtAuthenticationFilter filter, String authorization)
      throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (authorization != null) {
      request.addHeader("Authorization", authorization);
    }
    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    return SecurityContextHolder.getContext().getAuthentication();
  }

  private static String platformToken(Object orgWide) {
    SecretKey key = Keys.hmacShaKeyFor(PLATFORM_SECRET.getBytes(StandardCharsets.UTF_8));
    var builder =
        Jwts.builder().subject("portal-user").expiration(Date.from(Instant.now().plusSeconds(60)));
    if (orgWide != null) {
      builder.claim("orgWide", orgWide);
    }
    return builder.signWith(key).compact();
  }

  @Test
  void aPlatformOperatorTokenActsAsAnAdminOfThisProduct() throws Exception {
    Authentication auth = run(filter(PLATFORM_SECRET), "Bearer " + platformToken(true));

    assertThat(auth).isNotNull();
    assertThat(auth.getName()).isEqualTo("platform:portal-user");
    assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
  }

  @Test
  void aPortalTokenWithoutTheOperatorClaimIsNotAccepted() throws Exception {
    assertThat(run(filter(PLATFORM_SECRET), "Bearer " + platformToken(null))).isNull();
  }

  @Test
  void aPortalTokenIsIgnoredWhenNoPlatformSecretIsConfigured() throws Exception {
    assertThat(run(filter(""), "Bearer " + platformToken(true))).isNull();
  }

  @Test
  void thisProductsOwnAdminTokenStillWorks() throws Exception {
    AdminUser admin = mock(AdminUser.class);
    when(admin.getAdminId()).thenReturn("admin-1");
    when(admin.getPassword()).thenReturn("x");
    when(admins.findById("admin-1")).thenReturn(Optional.of(admin));
    String own = jwt.access(new AdminPrincipal(admin));

    Authentication auth = run(filter(PLATFORM_SECRET), "Bearer " + own);

    assertThat(auth).isNotNull();
    assertThat(auth.getName()).isEqualTo("admin-1");
  }

  @Test
  void noHeaderOrAnUnknownTokenLeavesTheRequestAnonymous() throws Exception {
    assertThat(run(filter(PLATFORM_SECRET), null)).isNull();
    assertThat(run(filter(PLATFORM_SECRET), "Bearer garbage")).isNull();
    assertThat(run(filter(PLATFORM_SECRET), "Basic abc")).isNull();
  }
}
