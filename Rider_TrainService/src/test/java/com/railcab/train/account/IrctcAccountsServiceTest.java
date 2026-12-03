package com.railcab.train.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.account.dto.IrctcOtpVerifyRequest;
import com.railcab.train.account.dto.LinkIrctcAccountRequest;
import com.railcab.train.account.dto.PatchIrctcAccountRequest;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IrctcAccountsServiceTest {
    private static final String USER = "user-1";
    private static final String LOGIN = "Rohit@45";

    @Mock IrctcAccountRepository accounts;
    @Mock IrctcAccountWriter writer;
    @Mock IrctcUserStatusChecker statusChecker;
    @Mock IrctcClient irctc;
    @Mock IrctcLinkVerificationStore verification;
    @Mock IrctcOtpRateLimiter limiter;

    private final ObjectMapper mapper = new ObjectMapper();
    private IrctcAccountsService service;

    @BeforeEach
    void setUp() {
        service = new IrctcAccountsService(accounts, writer, statusChecker, irctc, verification, limiter, mapper);
        when(irctc.properties()).thenReturn(new IrctcProperties("b", "t", "tb", "http://reg", "http://auth",
                "http://profile", "w", "u", "p", "m", "wu", "wp"));
        when(statusChecker.check(anyString())).thenReturn(
                new IrctcUserStatusChecker.IrctcUserStatus(true, true, true, true, true, true, null));
        when(accounts.findFirstByUserIdExcludingStatus(anyString(), anyString())).thenReturn(Optional.empty());
        when(accounts.findLinkedByIrctcUserLogin(anyString(), anyString())).thenReturn(Optional.empty());
    }

    private static IrctcAccount account(Long id, String user, String login) {
        IrctcAccount a = new IrctcAccount();
        a.setId(id);
        a.setUserId(user);
        a.setIrctcUserLogin(login);
        a.setStatus("ACTIVE");
        return a;
    }

    private static IrctcAccountsServiceUseCase.LinkInput linkInput() {
        return new IrctcAccountsServiceUseCase.LinkInput(USER, new LinkIrctcAccountRequest(LOGIN, null));
    }

    private static HttpStatus statusOf(Throwable t) {
        return ((TrainException) t).getStatus();
    }

    @Test
    void linkWithoutPriorOtpVerificationIsForbidden() {
        when(verification.isVerified(USER, LOGIN)).thenReturn(false);

        assertThatThrownBy(() -> service.link(linkInput())).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.FORBIDDEN));
        verify(writer, never()).link(anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void linkConsumesTheVerificationAndSaves() {
        when(verification.isVerified(USER, LOGIN)).thenReturn(true);
        when(verification.consume(USER, LOGIN)).thenReturn(true);
        when(writer.link(USER, LOGIN, false)).thenReturn(account(7L, USER, LOGIN));

        var out = service.link(linkInput());

        assertThat(out.account().id()).isEqualTo(7L);
        verify(verification).consume(USER, LOGIN);
    }

    @Test
    void linkFailsWhenAnotherAccountHoldsTheLoginAndKeepsTheProof() {
        when(verification.isVerified(USER, LOGIN)).thenReturn(true);
        when(accounts.findLinkedByIrctcUserLogin(eq(LOGIN), anyString()))
                .thenReturn(Optional.of(account(3L, "someone-else", LOGIN)));

        assertThatThrownBy(() -> service.link(linkInput())).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT));
        verify(verification, never()).consume(anyString(), anyString());
    }

    @Test
    void linkFailsWhenUserAlreadyHasAnAccount() {
        when(verification.isVerified(USER, LOGIN)).thenReturn(true);
        when(accounts.findFirstByUserIdExcludingStatus(eq(USER), anyString()))
                .thenReturn(Optional.of(account(1L, USER, "other")));

        assertThatThrownBy(() -> service.link(linkInput())).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void linkLosingTheConsumeRaceIsForbidden() {
        when(verification.isVerified(USER, LOGIN)).thenReturn(true);
        when(verification.consume(USER, LOGIN)).thenReturn(false);

        assertThatThrownBy(() -> service.link(linkInput())).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.FORBIDDEN));
        verify(writer, never()).link(anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void databaseUniquenessRaceMapsToConflict() {
        when(verification.isVerified(USER, LOGIN)).thenReturn(true);
        when(verification.consume(USER, LOGIN)).thenReturn(true);
        doThrow(new org.springframework.dao.DataIntegrityViolationException("dup"))
                .when(writer).link(USER, LOGIN, false);

        assertThatThrownBy(() -> service.link(linkInput())).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void patchOfAnotherUsersAccountIsNotFound() {
        when(accounts.findByIdAndUserIdExcludingStatus(eq(9L), eq(USER), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.patch(new IrctcAccountsServiceUseCase.PatchInput(
                USER, 9L, new PatchIrctcAccountRequest(null, true))))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.NOT_FOUND));
        verify(writer, never()).update(anyString(), any(), any(), any());
    }

    @Test
    void changingTheLoginNeedsTheSameOtpProof() {
        when(accounts.findByIdAndUserIdExcludingStatus(eq(9L), eq(USER), anyString()))
                .thenReturn(Optional.of(account(9L, USER, "old")));
        when(verification.isVerified(USER, "newlogin")).thenReturn(false);

        assertThatThrownBy(() -> service.patch(new IrctcAccountsServiceUseCase.PatchInput(
                USER, 9L, new PatchIrctcAccountRequest("newlogin", null))))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void otpSendOverTheRateLimitNeverCallsIrctc() {
        doThrow(new TrainException("slow down", HttpStatus.TOO_MANY_REQUESTS)).when(limiter).acquire("send", USER);

        assertThatThrownBy(() -> service.otpSend(new IrctcAccountsServiceUseCase.OtpSendInput(USER, "B", LOGIN)))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        verify(irctc, never()).getResult(anyString(), anyMap(), any());
    }

    @Test
    void successfulOtpVerifyRecordsOwnershipProof() throws Exception {
        JsonNode body = mapper.readTree("{\"updateFlag\":true,\"status\":\"verified\"}");
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, body));

        var out = service.otpVerify(new IrctcAccountsServiceUseCase.OtpVerifyInput(
                USER, "B", new IrctcOtpVerifyRequest(LOGIN, "123456", "654321")));

        assertThat(out.data()).containsEntry("status", 1);
        verify(limiter).acquire("verify", USER);
        verify(verification).markVerified(USER, LOGIN);
    }

    @Test
    void rejectedOtpDoesNotRecordProof() throws Exception {
        JsonNode body = mapper.readTree("{\"updateFlag\":false,\"error\":\"Invalid OTP\"}");
        when(irctc.getResult(anyString(), anyMap(), any())).thenReturn(IrctcResult.ok(200, body));

        assertThatThrownBy(() -> service.otpVerify(new IrctcAccountsServiceUseCase.OtpVerifyInput(
                USER, "B", new IrctcOtpVerifyRequest(LOGIN, "1", "2")))).isInstanceOf(TrainException.class);
        verify(verification, never()).markVerified(anyString(), anyString());
    }
}
