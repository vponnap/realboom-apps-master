package com.matrimonial.api.service.account;

import com.matrimonial.api.domain.PhoneOtp;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.OperationalSettingsResponse;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.InvalidPhoneNumberException;
import com.railcab.phone.PhoneNumbers;
import com.matrimonial.api.exception.InvalidPhoneOtpException;
import com.matrimonial.api.exception.TooManyRequestsException;
import com.matrimonial.api.repository.PhoneOtpRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.notification.NmsClient;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * A member proving a phone number is theirs: a six-digit code is texted to it (through Rider_NMS' SMS channel) and, when the
 * member sends the code back, the number becomes the account's verified number. Only a hash of the code is stored, a code works
 * once and for a limited time (an operational setting), and both sending and guessing are rate limited.
 */
@Service
@RequiredArgsConstructor
public class PhoneVerificationService {

    private final PhoneOtpRepository phoneOtpRepository;
    private final UserRepository userRepository;
    private final OperationalSettingsService settingsService;
    private final RateLimiterService rateLimiter;
    private final NmsClient nms;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /** Texts a new code to {@code rawPhone}; a code sent earlier stops working. */
    public void sendOtp(String userId, String rawPhone) {
        User user = findUser(userId);
        String phone = PhoneNumbers.toE164(rawPhone).orElseThrow(InvalidPhoneNumberException::new);
        OperationalSettingsResponse settings = settingsService.getSettings();
        Duration sendWindow = Duration.ofMinutes(Math.max(settings.getRateLimitPhoneOtpWindowMinutes(), 1));
        if (!rateLimiter.tryConsume(PhoneVerificationConstants.SEND_LIMIT_KEY_PREFIX + userId,
                Math.max(settings.getRateLimitPhoneOtpCapacity(), 1), sendWindow)) {
            throw new TooManyRequestsException();
        }

        int lifetimeMinutes = Math.max(settings.getPhoneOtpExpiryMinutes(), 1);
        String code = newCode();
        Instant now = clock.instant();
        PhoneOtp otp = phoneOtpRepository.findByUserId(userId).orElseGet(() -> PhoneOtp.builder().userId(userId).build());
        otp.setPhoneNumber(phone);
        otp.setCode(hash(userId, code));
        otp.setExpiresAt(now.plus(Duration.ofMinutes(lifetimeMinutes)));
        otp.setUsed(false);
        otp.setCreatedAt(now);
        phoneOtpRepository.save(otp);

        nms.send(new NmsClient.Message(PhoneVerificationConstants.NMS_EVENT,
                Map.of(PhoneVerificationConstants.VAR_CODE, code, PhoneVerificationConstants.VAR_MINUTES, String.valueOf(lifetimeMinutes)),
                List.of(user.getId()), List.of(PhoneVerificationConstants.NMS_CHANNEL_SMS), user.getId(), null, phone));
    }

    /** Checks the code; on success the number becomes the account's verified number. */
    public void verifyOtp(String userId, String code) {
        OperationalSettingsResponse settings = settingsService.getSettings();
        Duration verifyWindow = Duration.ofMinutes(Math.max(settings.getPhoneOtpExpiryMinutes(), 1));
        if (!rateLimiter.tryConsume(PhoneVerificationConstants.VERIFY_LIMIT_KEY_PREFIX + userId,
                PhoneVerificationConstants.MAX_VERIFY_ATTEMPTS, verifyWindow)) {
            throw new TooManyRequestsException();
        }
        PhoneOtp otp = phoneOtpRepository.findByUserId(userId).orElseThrow(InvalidPhoneOtpException::new);
        Instant now = clock.instant();
        boolean usable = !otp.isUsed() && otp.getExpiresAt().isAfter(now);
        if (!usable || !MessageDigest.isEqual(hash(userId, code).getBytes(StandardCharsets.UTF_8),
                otp.getCode().getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidPhoneOtpException();
        }
        otp.setUsed(true);
        phoneOtpRepository.save(otp);

        User user = findUser(userId);
        user.setPhoneNumber(otp.getPhoneNumber());
        user.setPhoneVerified(true);
        user.setUpdatedAt(now);
        userRepository.save(user);
    }

    private String newCode() {
        return String.format("%0" + PhoneVerificationConstants.CODE_DIGITS + "d", random.nextInt(PhoneVerificationConstants.CODE_BOUND));
    }

    /** The code is bound to the member, so one member's code never matches another's stored hash. */
    private static String hash(String userId, String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((userId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private User findUser(String userId) {
        return userRepository.findById(userId).orElseThrow(CustomerNotFoundException::new);
    }
}
