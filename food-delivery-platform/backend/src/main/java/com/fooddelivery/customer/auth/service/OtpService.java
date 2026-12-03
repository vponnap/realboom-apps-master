package com.fooddelivery.customer.auth.service;

import com.fooddelivery.customer.exception.BusinessException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OtpService {
  private static final Duration OTP_TTL = Duration.ofMinutes(5);
  private static final Duration VERIFIED_TTL = Duration.ofMinutes(10);
  private final StringRedisTemplate redis;
  private final SecureRandom random = new SecureRandom();

  public OtpService(StringRedisTemplate redis) {
    this.redis = redis;
  }

  public void issue(String destination, Purpose purpose) {
    String otp = String.format("%06d", random.nextInt(1_000_000));
    redis.opsForValue().set(key(destination, purpose), otp, OTP_TTL);
    // Delivery is intentionally behind an external SMS/email adapter; OTP is never returned or
    // logged.
  }

  public String verify(String destination, Purpose purpose, String otp) {
    String key = key(destination, purpose);
    String expected = redis.opsForValue().get(key);
    if (expected == null || !constantTimeEquals(expected, otp)) {
      throw new BusinessException(
          "OTP_INVALID", "OTP is invalid or expired", HttpStatus.BAD_REQUEST);
    }
    redis.delete(key);
    byte[] tokenBytes = new byte[32];
    random.nextBytes(tokenBytes);
    String verificationToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    redis.opsForValue().set(verifiedKey(destination, purpose), verificationToken, VERIFIED_TTL);
    return verificationToken;
  }

  public void consumeVerification(String destination, Purpose purpose, String verificationToken) {
    String key = verifiedKey(destination, purpose);
    String expected = redis.opsForValue().get(key);
    if (expected == null || !constantTimeEquals(expected, verificationToken)) {
      throw new BusinessException(
          "OTP_VERIFICATION_REQUIRED", "Verify OTP first", HttpStatus.BAD_REQUEST);
    }
    redis.delete(key);
  }

  private String key(String destination, Purpose purpose) {
    return "otp:" + purpose.name().toLowerCase() + ":" + destination.toLowerCase();
  }

  private String verifiedKey(String destination, Purpose purpose) {
    return "otp-verified:" + purpose.name().toLowerCase() + ":" + destination.toLowerCase();
  }

  private boolean constantTimeEquals(String left, String right) {
    if (right == null || left.length() != right.length()) return false;
    int result = 0;
    for (int i = 0; i < left.length(); i++) result |= left.charAt(i) ^ right.charAt(i);
    return result == 0;
  }

  public enum Purpose {
    EMAIL_VERIFICATION,
    MOBILE_VERIFICATION,
    PASSWORD_RESET
  }
}
