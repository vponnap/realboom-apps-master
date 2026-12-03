package com.rider.onboardingservice.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the one-time sign-in password Rider_UAM chose for an account it just created, from the moment provisioning
 * returns it until the approval message that tells the member has been built. Kept in memory only, never written to the
 * database or a log, and handed out once ({@link #take}); an entry that is never used expires. If the service restarts in
 * between, the member simply has no password in their message and signs in with a one-time code or "forgot password".
 */
@Component
public class IssuedCredentials {

    /** Long enough for a failed account-creation step to be retried by a reviewer; short enough not to keep it around. */
    static final Duration LIFETIME = OnboardingConstants.ISSUED_CREDENTIALS_LIFETIME;

    /** What the member signs in with. */
    public record Issued(String loginEmail, String temporaryPassword) {
    }

    private record Entry(Issued issued, Instant expiresAt) {
    }

    private final Map<String, Entry> byUserId = new ConcurrentHashMap<>();

    public void remember(String userId, String loginEmail, String temporaryPassword) {
        if (userId == null || temporaryPassword == null || temporaryPassword.isBlank()) {
            return;
        }
        purgeExpired();
        byUserId.put(userId, new Entry(new Issued(loginEmail, temporaryPassword), Instant.now().plus(LIFETIME)));
    }

    /** Removes and returns the credentials issued for this account, if any are still held. */
    public Optional<Issued> take(String userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Entry entry = byUserId.remove(userId);
        return entry == null || entry.expiresAt().isBefore(Instant.now()) ? Optional.empty() : Optional.of(entry.issued());
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        byUserId.values().removeIf(entry -> entry.expiresAt().isBefore(now));
    }
}
