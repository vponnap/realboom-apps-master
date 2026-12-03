package com.matrimonial.api.service.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.matrimonial.api.domain.PhoneOtp;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.OperationalSettingsResponse;
import com.matrimonial.api.exception.InvalidPhoneNumberException;
import com.matrimonial.api.exception.InvalidPhoneOtpException;
import com.matrimonial.api.exception.TooManyRequestsException;
import com.matrimonial.api.repository.PhoneOtpRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.notification.NmsClient;
import com.matrimonial.api.service.ratelimit.RateLimiterService;

/** A member proves a phone number with a texted code: it works once, for a limited time, and cannot be guessed endlessly. */
class PhoneVerificationServiceTest {
    private static final String USER = "u1";

    private final Instant start = Instant.parse("2026-10-14T10:00:00Z");
    private Clock clock = Clock.fixed(start, ZoneOffset.UTC);
    private PhoneOtp stored;
    private PhoneOtpRepository otps;
    private UserRepository users;
    private User user;
    private NmsClient nms;
    private RateLimiterService limiter;
    private PhoneVerificationService service;

    @BeforeEach
    void setUp() {
        otps = mock(PhoneOtpRepository.class);
        users = mock(UserRepository.class);
        nms = mock(NmsClient.class);
        limiter = new RateLimiterService();
        user = User.builder().id(USER).email("a@x.com").build();
        when(users.findById(USER)).thenReturn(Optional.of(user));
        when(otps.findByUserId(USER)).thenAnswer(call -> Optional.ofNullable(stored));
        when(otps.save(any(PhoneOtp.class))).thenAnswer(call -> {
            stored = call.getArgument(0);
            return stored;
        });
        OperationalSettingsService settings = mock(OperationalSettingsService.class);
        when(settings.getSettings()).thenReturn(OperationalSettingsResponse.builder()
                .phoneOtpExpiryMinutes(10).rateLimitPhoneOtpCapacity(3).rateLimitPhoneOtpWindowMinutes(60).build());
        service = build(settings);
    }

    private PhoneVerificationService build(OperationalSettingsService settings) {
        return new PhoneVerificationService(otps, users, settings, limiter, nms, new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return clock.instant();
            }
        });
    }

    @Test
    void theCodeIsTextedToTheNormalisedNumberAndOnlyItsHashIsStored() {
        service.sendOtp(USER, "+91 98765 43210");

        String code = sentCode();
        assertThat(code).matches("[0-9]{6}");
        assertThat(stored.getPhoneNumber()).isEqualTo("+919876543210");
        assertThat(stored.getCode()).isNotEqualTo(code).doesNotContain(code);
        assertThat(stored.getExpiresAt()).isEqualTo(start.plus(Duration.ofMinutes(10)));
        ArgumentCaptor<NmsClient.Message> message = ArgumentCaptor.forClass(NmsClient.Message.class);
        verify(nms).send(message.capture());
        assertThat(message.getValue().toPhone()).isEqualTo("+919876543210");
        assertThat(message.getValue().channels()).containsExactly("SMS");
    }

    @Test
    void aNumberThatIsNotAValidPhoneNumberIsRefusedAndNothingIsSent() {
        assertThatThrownBy(() -> service.sendOtp(USER, "12345")).isInstanceOf(InvalidPhoneNumberException.class);
        verify(nms, never()).send(any());
    }

    @Test
    void aNumberFromAnotherCountryIsAccepted() {
        service.sendOtp(USER, "+1 415 555 2671");

        assertThat(stored.getPhoneNumber()).isEqualTo("+14155552671");
    }

    @Test
    void theRightCodeMakesTheNumberTheVerifiedOneAndWorksOnlyOnce() {
        service.sendOtp(USER, "9876543210");
        String code = sentCode();

        service.verifyOtp(USER, code);

        assertThat(user.getPhoneNumber()).isEqualTo("+919876543210");
        assertThat(user.isPhoneVerified()).isTrue();
        assertThatThrownBy(() -> service.verifyOtp(USER, code)).isInstanceOf(InvalidPhoneOtpException.class);
    }

    @Test
    void aWrongOrExpiredCodeChangesNothing() {
        service.sendOtp(USER, "9876543210");
        String code = sentCode();

        assertThatThrownBy(() -> service.verifyOtp(USER, wrongCode(code))).isInstanceOf(InvalidPhoneOtpException.class);
        clock = Clock.fixed(start.plus(Duration.ofMinutes(11)), ZoneOffset.UTC);
        assertThatThrownBy(() -> service.verifyOtp(USER, code)).isInstanceOf(InvalidPhoneOtpException.class);
        assertThat(user.isPhoneVerified()).isFalse();
    }

    @Test
    void aNewCodeReplacesTheOneBefore() {
        service.sendOtp(USER, "9876543210");
        String first = sentCode();
        service.sendOtp(USER, "9876543210");
        String second = sentCode();

        if (!first.equals(second)) {
            assertThatThrownBy(() -> service.verifyOtp(USER, first)).isInstanceOf(InvalidPhoneOtpException.class);
        }
        service.verifyOtp(USER, second);
        assertThat(user.isPhoneVerified()).isTrue();
    }

    @Test
    void sendingIsRateLimitedPerMember() {
        service.sendOtp(USER, "9876543210");
        service.sendOtp(USER, "9876543210");
        service.sendOtp(USER, "9876543210");

        assertThatThrownBy(() -> service.sendOtp(USER, "9876543210")).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void guessingStopsAfterAFewWrongTries() {
        service.sendOtp(USER, "9876543210");
        String wrong = wrongCode(sentCode());
        for (int i = 0; i < PhoneVerificationConstants.MAX_VERIFY_ATTEMPTS; i++) {
            assertThatThrownBy(() -> service.verifyOtp(USER, wrong)).isInstanceOf(InvalidPhoneOtpException.class);
        }

        assertThatThrownBy(() -> service.verifyOtp(USER, wrong)).isInstanceOf(TooManyRequestsException.class);
    }

    /** The code is only known to the test through what was texted. */
    private String sentCode() {
        ArgumentCaptor<NmsClient.Message> message = ArgumentCaptor.forClass(NmsClient.Message.class);
        verify(nms, org.mockito.Mockito.atLeastOnce()).send(message.capture());
        return message.getValue().variables().get(PhoneVerificationConstants.VAR_CODE);
    }

    private static String wrongCode(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }
}
