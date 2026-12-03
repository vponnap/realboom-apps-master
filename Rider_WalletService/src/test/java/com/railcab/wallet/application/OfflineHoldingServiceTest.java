package com.railcab.wallet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.port.WalletReadPort.OfflineHolding;
import com.railcab.wallet.application.view.PageResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The per-agent offline holdings: the caller's organization, the application in upper case, held only by default, capped pages. */
class OfflineHoldingServiceTest {

    private final WalletReadPort read = mock(WalletReadPort.class);
    private final OfflineHoldingService service = new OfflineHoldingService(read);

    @Test
    void readsTheOrganizationsHoldingsWithTheApplicationInUpperCaseAndHeldOnlyByDefault() {
        PageResult<OfflineHolding> page = PageResult.of(List.of(new OfflineHolding("agent-1", "MATRIMONY", new BigDecimal("500.00"),
                new BigDecimal("125.50"), Instant.parse("2026-11-08T10:00:00Z"))), 0, 20, 1);
        when(read.offlineHoldings("org-a", "MATRIMONY", true, 0, 20)).thenReturn(page);

        PageResult<OfflineHolding> result = service.holdings("org-a", " matrimony ", null, null, null);

        assertThat(result.content()).singleElement().satisfies(h -> assertThat(h.held()).isEqualByComparingTo("374.50"));
    }

    @Test
    void allApplicationsEveryAgentAndTheLargestPageAtMost() {
        when(read.offlineHoldings(any(), any(), anyBoolean(), anyInt(), anyInt())).thenReturn(PageResult.of(List.of(), 2, 100, 0));

        service.holdings("org-a", " ", false, 2, 10_000);

        verify(read).offlineHoldings("org-a", null, false, 2, WalletApplicationConstants.MAX_PAGE_SIZE);
    }

    @Test
    void anOrganizationIsRequired() {
        assertThatThrownBy(() -> service.holdings(" ", "MATRIMONY", true, 0, 20)).isInstanceOf(RuntimeException.class);
        verify(read, never()).offlineHoldings(any(), any(), anyBoolean(), anyInt(), anyInt());
    }
}
