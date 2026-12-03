package com.railcab.wallet.application.readiness;

/**
 * A value read for the readiness checks, or the reason it could not be read.
 *
 * @param value         the value (meaningful only when {@link #known()})
 * @param unknownReason why it could not be read ({@code timeout}, {@code error}, ...), or null when it was read
 * @param <T>           type of the value
 */
public record ReadinessFact<T>(T value, String unknownReason) {

    /** @return a fact that was read */
    public static <T> ReadinessFact<T> of(T value) {
        return new ReadinessFact<>(value, null);
    }

    /** @return a fact that could not be read, for {@code reason} */
    public static <T> ReadinessFact<T> unknown(String reason) {
        return new ReadinessFact<>(null, reason);
    }

    /** @return true when the value was read */
    public boolean known() {
        return unknownReason == null;
    }
}
