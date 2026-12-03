package com.fooddelivery.customer.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
  private final SecretKey key;
  private final long accessMs;
  private final long refreshMs;

  public JwtService(
      @Value("${app.jwt.secret}") String secret,
      @Value("${app.jwt.access-expiry-ms}") long accessMs,
      @Value("${app.jwt.refresh-expiry-ms}") long refreshMs) {
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.accessMs = accessMs;
    this.refreshMs = refreshMs;
  }

  public String access(UserDetails user) {
    return token(user, "access", accessMs);
  }

  public String refresh(UserDetails user) {
    return token(user, "refresh", refreshMs);
  }

  private String token(UserDetails user, String type, long ttl) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(user.getUsername())
        .id(UUID.randomUUID().toString())
        .claim("type", type)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusMillis(ttl)))
        .signWith(key)
        .compact();
  }

  public String subject(String token, String expectedType) {
    Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    if (!expectedType.equals(c.get("type", String.class)))
      throw new JwtException("Invalid token type");
    return c.getSubject();
  }

  public long accessExpirySeconds() {
    return accessMs / 1000;
  }

  public long refreshExpirySeconds() {
    return refreshMs / 1000;
  }
}
