package com.railcab.wallet.adapter.in.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an endpoint that moves value: it requires the {@code Idempotency-Key} header. The check runs in
 * {@link IdempotencyKeyInterceptor} before the body is read, so a missing key is always answered with
 * 400 IDEMPOTENCY_KEY_REQUIRED, whatever else is wrong with the request.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresIdempotencyKey {
}
