package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.PersonScope;
import com.railcab.wallet.domain.port.UserDirectory;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PersonNameServiceTest {
    private final UserDirectory directory = mock(UserDirectory.class);
    private final PersonScope scope = mock(PersonScope.class);
    private final PersonNameService service = new PersonNameService(directory, scope);

    @Test
    @SuppressWarnings("unchecked")
    void resolvesOnlyPeopleOfTheCallersOrganization() {
        when(scope.known(eq("org-a"), any(Collection.class))).thenReturn(Set.of("u1"));
        when(directory.names(Set.of("u1"))).thenReturn(Map.of("u1", "Asha Rao"));
        assertEquals(Map.of("u1", "Asha Rao"), service.names("org-a", " u1, u1 ,,u2"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void anIdOfAnotherOrganizationIsNeverAskedFor() {
        when(scope.known(eq("org-a"), any(Collection.class))).thenReturn(Set.of());
        assertTrue(service.names("org-a", "someone-from-org-b").isEmpty());
        verifyNoInteractions(directory);
    }

    @Test
    void blankInputDoesNotCallAnything() {
        assertTrue(service.names("org-a", "  ").isEmpty());
        verifyNoInteractions(directory);
        verifyNoInteractions(scope);
    }

    @Test
    @SuppressWarnings("unchecked")
    void anUnavailableDirectoryDegradesToNoNames() {
        when(scope.known(eq("org-a"), any(Collection.class))).thenReturn(Set.of("u1"));
        when(directory.names(any(Collection.class)))
                .thenThrow(new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "down"));
        assertTrue(service.names("org-a", "u1").isEmpty());
        verify(directory).names(any(Collection.class));
    }
}
