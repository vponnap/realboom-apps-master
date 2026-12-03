package com.rider.admin.driver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rider.admin.driver.model.Driver;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DriverRepositoryPhoneLookupTest {

    private DriverRepository repoHolding(String storedForm) {
        DriverRepository repo = mock(DriverRepository.class, CALLS_REAL_METHODS);
        Driver d = new Driver();
        d.setPhoneNumber(storedForm);
        when(repo.findByPhoneNumber(anyString())).thenAnswer(i ->
                storedForm.equals(i.getArgument(0)) ? Optional.of(d) : Optional.empty());
        return repo;
    }

    @Test
    void legacyBareRowIsFoundByE164AndBare() {
        DriverRepository repo = repoHolding("9876543210");
        assertTrue(repo.findByAnyPhoneForm("+919876543210").isPresent());
        assertTrue(repo.findByAnyPhoneForm("9876543210").isPresent());
    }

    @Test
    void e164RowForOtherCountryIsFound() {
        DriverRepository repo = repoHolding("+971501234567");
        assertEquals("+971501234567", repo.findByAnyPhoneForm("+971 50 123 4567").orElseThrow().getPhoneNumber());
    }

    @Test
    void garbageAndBlankFindNothing() {
        DriverRepository repo = repoHolding("+971501234567");
        assertTrue(repo.findByAnyPhoneForm("abc").isEmpty());
        assertTrue(repo.findByAnyPhoneForm(" ").isEmpty());
        assertTrue(repo.findByAnyPhoneForm(null).isEmpty());
    }

    @Test
    void otherCountryNumberDoesNotMatchABareIndianRow() {
        DriverRepository repo = repoHolding("9175550123");
        assertTrue(repo.findByAnyPhoneForm("+19175550123").isEmpty());
        assertTrue(repo.findByAnyPhoneForm("9175550123").isPresent());
    }
}
