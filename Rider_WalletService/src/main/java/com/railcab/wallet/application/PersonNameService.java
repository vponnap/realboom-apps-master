package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.PersonScope;
import com.railcab.wallet.domain.port.UserDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Turns user ids into names so screens can show people instead of codes, but only people the caller's organization has records of. Names are for display only: when the identity
 * directory cannot answer, the result is empty and screens fall back to the id; nothing else depends on it.
 */
@Service
public class PersonNameService {
    private static final Logger log = LoggerFactory.getLogger(PersonNameService.class);

    private final UserDirectory directory;
    private final PersonScope scope;

    public PersonNameService(UserDirectory directory, PersonScope scope) {
        this.directory = directory;
        this.scope = scope;
    }

    /** @param commaSeparatedIds user ids separated by commas (at most {@link UserDirectory#MAX_NAMES} are looked up) */
    public Map<String, String> names(String tenantId, String commaSeparatedIds) {
        if (commaSeparatedIds == null || commaSeparatedIds.isBlank()) {
            return Map.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        Arrays.stream(commaSeparatedIds.split(",")).map(String::trim).filter(s -> !s.isEmpty()).limit(UserDirectory.MAX_NAMES).forEach(ids::add);
        Set<String> mine = scope.known(tenantId, ids);
        if (mine.isEmpty()) {
            return Map.of();
        }
        try {
            return directory.names(mine);
        } catch (WalletDomainException e) {
            if (e.errorCode() != WalletErrorCode.DOWNSTREAM_UNAVAILABLE) {
                throw e;
            }
            log.warn("wallet.names.unavailable");
            return Map.of();
        }
    }
}
