package com.railcab.train.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.account.IrctcUserStatusChecker.IrctcUserStatus;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IrctcUserStatusCheckerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private IrctcClient irctc;
    private IrctcUserStatusChecker checker;

    @BeforeEach
    void setUp() {
        irctc = mock(IrctcClient.class);
        when(irctc.properties()).thenReturn(new IrctcProperties("b", "t", "tb", "u", "a", "http://profile", "w",
                null, null, null, null, null));
        checker = new IrctcUserStatusChecker(irctc);
    }

    private IrctcUserStatus checkBody(String body) throws Exception {
        JsonNode node = JSON.readTree(body);
        when(irctc.getResult(any(), any(), any())).thenReturn(IrctcResult.ok(200, node));
        return checker.check("my login");
    }

    @Test
    void fullyVerifiedAccountIsValid() throws Exception {
        IrctcUserStatus s = checkBody("{\"status\":\"1#1#1#1\"}");
        assertThat(s.ok()).isTrue();
        assertThat(s.valid()).isTrue();
        assertThat(s.mobileVerified()).isTrue();
        assertThat(s.emailVerified()).isTrue();
        assertThat(s.raw()).isNotNull();
        verify(irctc).getResult(eq("http://profile" + IrctcAccountConstants.PATH_USER_STATUS + "my%20login"), isNull(), any());
    }

    @Test
    void partialFlagsAreReportedIndividually() throws Exception {
        IrctcUserStatus s = checkBody("{\"status\":\"1#0#0#1\"}");
        assertThat(s.ok()).isTrue();
        assertThat(s.verified()).isTrue();
        assertThat(s.enabled()).isFalse();
        assertThat(s.valid()).isFalse();
        assertThat(s.mobileVerified()).isFalse();
        assertThat(s.emailVerified()).isTrue();
    }

    @Test
    void malformedOrMissingStatusIsUsableButNotValid() throws Exception {
        assertThat(checkBody("{\"status\":\"1#1\"}").valid()).isFalse();
        IrctcUserStatus missing = checkBody("{}");
        assertThat(missing.ok()).isTrue();
        assertThat(missing.verified()).isFalse();
    }

    @Test
    void unreachableIrctcGivesUnreachableResult() {
        when(irctc.getResult(any(), any(), any())).thenReturn(IrctcResult.failure(IrctcResult.Kind.TIMEOUT, 0, "t"));
        assertThat(checker.check("abc")).isEqualTo(IrctcUserStatus.unreachable());
        assertThat(IrctcUserStatus.unreachable().ok()).isFalse();
        when(irctc.getResult(any(), any(), any())).thenReturn(IrctcResult.ok(200, null));
        assertThat(checker.check("abc").ok()).isFalse();
    }
}
