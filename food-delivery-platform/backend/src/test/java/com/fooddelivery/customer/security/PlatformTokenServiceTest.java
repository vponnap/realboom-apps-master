package com.fooddelivery.customer.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;

class PlatformTokenServiceTest {
  private static final String SECRET = "platform-signing-secret-of-at-least-32-bytes-long!";
  private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

  private final PlatformTokenService service = new PlatformTokenService(SECRET);

  private static String token(SecretKey key, String subject, Object orgWide, Instant expiresAt) {
    var builder = Jwts.builder().subject(subject).expiration(Date.from(expiresAt));
    if (orgWide != null) {
      builder.claim("orgWide", orgWide);
    }
    return builder.signWith(key).compact();
  }

  @Test
  void acceptsAValidOperatorToken() {
    String token = token(KEY, "user-1", true, Instant.now().plusSeconds(60));

    assertThat(service.enabled()).isTrue();
    assertThat(service.operatorId(token)).contains("user-1");
  }

  @Test
  void rejectsATokenThatIsNotAnOperatorToken() {
    assertThat(service.operatorId(token(KEY, "user-1", null, Instant.now().plusSeconds(60))))
        .isEmpty();
    assertThat(service.operatorId(token(KEY, "user-1", false, Instant.now().plusSeconds(60))))
        .isEmpty();
    assertThat(service.operatorId(token(KEY, "user-1", "true", Instant.now().plusSeconds(60))))
        .isEmpty();
  }

  @Test
  void rejectsATokenWithoutASubject() {
    String token =
        Jwts.builder()
            .claim("orgWide", true)
            .expiration(Date.from(Instant.now().plusSeconds(60)))
            .signWith(KEY)
            .compact();

    assertThat(service.operatorId(token)).isEmpty();
  }

  @Test
  void rejectsAnExpiredToken() {
    assertThat(service.operatorId(token(KEY, "user-1", true, Instant.now().minusSeconds(60))))
        .isEmpty();
  }

  @Test
  void rejectsATokenSignedWithAnotherSecret() {
    SecretKey other =
        Keys.hmacShaKeyFor(
            "another-secret-that-is-also-32-bytes-long-ok!!".getBytes(StandardCharsets.UTF_8));

    assertThat(service.operatorId(token(other, "user-1", true, Instant.now().plusSeconds(60))))
        .isEmpty();
  }

  @Test
  void rejectsGarbageAndEmptyInput() {
    assertThat(service.operatorId("not-a-token")).isEmpty();
    assertThat(service.operatorId("")).isEmpty();
    assertThat(service.operatorId(null)).isEmpty();
  }

  @Test
  void isOffWhenNoSecretIsConfigured() {
    String token = token(KEY, "user-1", true, Instant.now().plusSeconds(60));

    for (String secret : new String[] {"", "   ", null}) {
      PlatformTokenService off = new PlatformTokenService(secret);
      assertThat(off.enabled()).isFalse();
      assertThat(off.operatorId(token)).isEmpty();
    }
  }
}
