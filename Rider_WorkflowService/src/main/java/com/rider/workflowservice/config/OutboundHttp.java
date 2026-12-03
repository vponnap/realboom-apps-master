package com.rider.workflowservice.config;

import com.rider.workflowservice.common.CommonConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/** Shared building blocks for every outbound WebClient of this service: network timeouts and a per-call service token. */
public final class OutboundHttp {

    /** How long a service token lives. It is minted per request, so this only has to outlast one call. */
    public static final Duration SERVICE_TOKEN_TTL = Duration.ofMinutes(5);

    private OutboundHttp() {
    }

    /** A connector with a connect timeout and a response timeout (also applied to socket reads and writes). */
    public static ReactorClientHttpConnector connector(Duration connectTimeout, Duration responseTimeout) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) connectTimeout.toMillis())
                .responseTimeout(responseTimeout)
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(responseTimeout.toMillis(), TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(responseTimeout.toMillis(), TimeUnit.MILLISECONDS)));
        return new ReactorClientHttpConnector(httpClient);
    }

    /** A freshly signed service-identity JWT (role SERVICE) for {@code subject}, valid for {@link #SERVICE_TOKEN_TTL}. */
    public static String mintServiceToken(String secret, String subject) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Date now = new Date();
        return Jwts.builder()
                .subject(subject)
                .claim(CommonConstants.ROLE_CLAIM, CommonConstants.SERVICE_ROLE)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + SERVICE_TOKEN_TTL.toMillis()))
                .signWith(key)
                .compact();
    }

    /**
     * Adds a freshly minted service token to every request that does not already carry an Authorization header, so a
     * long-running service never sends an expired token (a token minted once at startup would stop working).
     */
    public static ExchangeFilterFunction serviceToken(String secret, String subject) {
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
            if (request.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                return Mono.just(request);
            }
            return Mono.just(ClientRequest.from(request)
                    .header(HttpHeaders.AUTHORIZATION, CommonConstants.BEARER_PREFIX + mintServiceToken(secret, subject)).build());
        });
    }
}
