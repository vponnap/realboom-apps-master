package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.IdempotencyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Refuses a value-moving request ({@link RequiresIdempotencyKey}) without a usable {@code Idempotency-Key} before
 * its body is bound or validated. The thrown exception is answered by the global exception handler.
 */
@Component
public class IdempotencyKeyInterceptor implements HandlerInterceptor {

    private final IdempotencyService idempotency;

    public IdempotencyKeyInterceptor(IdempotencyService idempotency) {
        this.idempotency = idempotency;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method && method.hasMethodAnnotation(RequiresIdempotencyKey.class)) {
            idempotency.requireKey(request.getHeader(WebConstants.IDEMPOTENCY_KEY_HEADER));
        }
        return true;
    }
}
