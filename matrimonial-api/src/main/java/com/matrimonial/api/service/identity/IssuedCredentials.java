package com.matrimonial.api.service.identity;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the one-time sign-in password Rider_UAM chose for an account it created for a customer, from the moment the
 * customer is added until the message that tells them (sent when they are activated). Memory only: never written to a
 * database or a log, handed out once ({@link #take}), and dropped after {@link #LIFETIME}. If this service restarts in
 * between, the customer's message simply says how to sign in with a one-time code instead of carrying a password.
 */
@Component
public class IssuedCredentials {

    /** Long enough for an agent or Ops to confirm the payment later; short enough not to keep a password around. */
    static final Duration LIFETIME = Duration.ofHours(24);

    /** What the customer signs in with. */
    public record Issued(String loginEmail, String temporaryPassword) {

        @Override
        public String toString() {
            return "Issued[loginEmail=" + loginEmail + "]";
        }
    }

    private record Entry(Issued issued, Instant expiresAt) {
    }

    private final Map<String, Entry> byUserId = new ConcurrentHashMap<>();
    private final Clock clock;

    public IssuedCredentials(Clock clock) {
        this.clock = clock;
    }

    public void remember(String userId, String loginEmail, String temporaryPassword) {
        if (userId == null || temporaryPassword == null || temporaryPassword.isBlank()) {
            return;
        }
        purgeExpired();
        byUserId.put(userId, new Entry(new Issued(loginEmail, temporaryPassword), clock.instant().plus(LIFETIME)));
    }

    /** Removes and returns the credentials held for this account, if any are still held. */
    public Optional<Issued> take(String userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Entry entry = byUserId.remove(userId);
        return entry == null || entry.expiresAt().isBefore(clock.instant()) ? Optional.empty() : Optional.of(entry.issued());
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        byUserId.values().removeIf(entry -> entry.expiresAt().isBefore(now));
    }
}
