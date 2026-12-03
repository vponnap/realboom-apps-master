package com.railcab.franchise.domain.driver;

/** The driver's membership after an add: {@code created} is false when the same membership already existed (an idempotent repeat). */
public record AddedDriver(String memberId, String franchiseId, String userId, boolean created) {
}
