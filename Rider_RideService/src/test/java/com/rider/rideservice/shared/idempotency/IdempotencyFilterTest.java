package com.rider.rideservice.shared.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdempotencyFilterTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private IdempotencyFilter filter;
    private MockHttpServletRequest req;
    private MockHttpServletResponse res;
    private FilterChain chain;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        filter = new IdempotencyFilter(redis);
        req = new MockHttpServletRequest("POST", "/api/v1/ride/rides");
        res = new MockHttpServletResponse();
        chain = mock(FilterChain.class);
    }

    @Test
    void noHeader_passesThroughWithoutTouchingRedis() throws Exception {
        filter.doFilter(req, res, chain);
        verify(chain).doFilter(req, res);
        verify(redis, never()).opsForValue();
        req.addHeader("Idempotency-Key", "  ");
        filter.doFilter(req, res, chain);
        verify(redis, never()).opsForValue();
    }

    @Test
    void cachedResponseIsReplayedAndChainSkipped() throws Exception {
        req.addHeader("Idempotency-Key", "k1");
        when(ops.get("idem:/api/v1/ride/rides:k1")).thenReturn("201|{\"id\":1}");
        filter.doFilter(req, res, chain);
        assertThat(res.getStatus()).isEqualTo(201);
        assertThat(res.getContentAsString()).isEqualTo("{\"id\":1}");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void inFlightDuplicateGets409() throws Exception {
        req.addHeader("Idempotency-Key", "k1");
        when(ops.get(anyString())).thenReturn("\u0000IN_PROGRESS");
        filter.doFilter(req, res, chain);
        assertThat(res.getStatus()).isEqualTo(409);
        assertThat(res.getContentAsString()).contains("already being processed");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void lostClaimRaceGets409() throws Exception {
        req.addHeader("Idempotency-Key", "k1");
        when(ops.get(anyString())).thenReturn(null);
        when(ops.setIfAbsent(anyString(), eq("\u0000IN_PROGRESS"), any(Duration.class))).thenReturn(false);
        filter.doFilter(req, res, chain);
        assertThat(res.getStatus()).isEqualTo(409);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void successIsCachedAndBodyStillReachesClient() throws Exception {
        req.addHeader("Idempotency-Key", "k1");
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        doAnswer(i -> {
            HttpServletResponse r = i.getArgument(1);
            r.setStatus(200);
            r.getWriter().write("ok");
            return null;
        }).when(chain).doFilter(any(), any());
        filter.doFilter(req, res, chain);
        verify(ops).set(eq("idem:/api/v1/ride/rides:k1"), eq("200|ok"), any(Duration.class));
        assertThat(res.getContentAsString()).isEqualTo("ok");
    }

    @Test
    void failureIsNotCachedAndKeyReleased() throws Exception {
        req.addHeader("Idempotency-Key", "k1");
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        doAnswer(i -> {
            HttpServletResponse r = i.getArgument(1);
            r.setStatus(500);
            return null;
        }).when(chain).doFilter(any(), any());
        filter.doFilter(req, res, chain);
        verify(redis).delete("idem:/api/v1/ride/rides:k1");
        verify(ops, never()).set(anyString(), anyString(), any(Duration.class));
    }
}
