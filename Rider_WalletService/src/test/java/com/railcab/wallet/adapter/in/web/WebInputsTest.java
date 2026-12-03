package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.WalletQueryService;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebInputsTest {

    @Test
    void dateOnlyBoundsAreUtcAndTheEndDayIsInclusive() {
        WalletQueryService.Window w = WebInputs.window("2026-01-01", "2026-01-31");
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), w.from());
        assertEquals(Instant.parse("2026-02-01T00:00:00Z"), w.to());
    }

    @Test
    void instantsAreParsedAndOpenSidesAreNull() {
        assertEquals(Instant.parse("2026-01-01T10:00:00Z"), WebInputs.window(" 2026-01-01T10:00:00Z ", null).from());
        WalletQueryService.Window open = WebInputs.window(null, "  ");
        assertNull(open.from());
        assertNull(open.to());
    }

    @Test
    void malformedOrInvertedWindowIsAValidationError() {
        WalletDomainException bad = assertThrows(WalletDomainException.class, () -> WebInputs.window("yesterday", null));
        assertEquals(WalletErrorCode.VALIDATION_ERROR, bad.errorCode());
        assertThrows(WalletDomainException.class,
                () -> WebInputs.window("2026-01-02T00:00:00Z", "2026-01-02T00:00:00Z"));
        assertThrows(WalletDomainException.class, () -> WebInputs.window(null, "2026-13-01"));
    }

    @Test
    void pagingAndBlankHelpers() {
        assertEquals(0, WebInputs.paging(-3, 0).page());
        assertEquals(100, WebInputs.paging(1, 5000).size());
        assertNull(WebInputs.blankToNull(" "));
        assertNull(WebInputs.blankToNull(null));
        assertEquals("x", WebInputs.blankToNull(" x "));
    }
}
