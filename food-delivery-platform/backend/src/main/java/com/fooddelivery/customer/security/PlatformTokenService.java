package com.fooddelivery.customer.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Reads access tokens issued by the RealBoom staff portal (UAM), so a platform operator who is
 * signed in to the portal can use the food admin without a second sign-in. This product has its own
 * accounts and its own tokens; this is the only way a portal token is accepted, and only for a
 * token that is validly signed, not expired, and carries the {@value #ORG_WIDE_CLAIM} claim (UAM
 * writes it for holders of the organization-wide privilege, the platform operators).
 *
 * <p>Switched off unless {@code app.platform-jwt.secret} is set; the secret is the platform's token
 * signing secret.
 */
@Service
public class PlatformTokenService {
  /**
   * Claim UAM adds to the tokens of platform operators (those who may look across organizations).
   */
  static final String ORG_WIDE_CLAIM = "orgWide";

  private final SecretKey key;

  public PlatformTokenService(@Value("${app.platform-jwt.secret:}") String secret) {
    this.key =
        secret == null || secret.isBlank()
            ? null
            : Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
  }

  /** True when a platform signing secret is configured, so portal tokens can be accepted at all. */
  public boolean enabled() {
    return key != null;
  }

  /**
   * The portal user id (the token's subject) when the token is a valid platform operator token;
   * empty for anything else: no secret configured, a bad signature, an expired or malformed token,
   * or a token without the operator claim.
   */
  public Optional<String> operatorId(String token) {
    if (key == null || token == null || token.isBlank()) {
      return Optional.empty();
    }
    try {
      Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
      boolean operator = Boolean.TRUE.equals(claims.get(ORG_WIDE_CLAIM, Boolean.class));
      String subject = claims.getSubject();
      return operator && subject != null && !subject.isBlank()
          ? Optional.of(subject)
          : Optional.empty();
    } catch (RuntimeException e) {
      // Not a platform token (our own tokens fail the signature check here), expired, or malformed.
      return Optional.empty();
    }
  }
}
