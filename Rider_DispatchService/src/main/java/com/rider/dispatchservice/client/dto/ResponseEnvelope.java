package com.rider.dispatchservice.client.dto;

/**
 * Location wraps every response body in this {@code {status, object, errorMsg}} envelope
 * (the same {@code shared.dto.ResponseObject} pattern this service also uses for its own
 * endpoints). Deserialize into this generic wrapper and unwrap {@link #object()} instead
 * of binding the target type directly against the raw response body.
 */
public record ResponseEnvelope<T>(boolean status, T object, String errorMsg) {}
