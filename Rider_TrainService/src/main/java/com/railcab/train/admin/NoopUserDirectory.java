package com.railcab.train.admin;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Default {@link UserDirectory}: knows nobody, so rows show only the contact details stored on the booking. */
public class NoopUserDirectory implements UserDirectory {

    @Override
    public Optional<UserSummary> find(String userId) {
        return Optional.empty();
    }

    @Override
    public Map<String, UserSummary> findAll(Collection<String> ids) {
        return Map.of();
    }
}
