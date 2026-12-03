package com.railcab.train.admin.tdr;

import com.railcab.train.admin.tdr.dto.TdrFilingItem;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.PageResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminTdrServiceTest {

    @Test
    void filingsAreQueriedByTdrPrefixWithOneBasedPageAndMapped() {
        TrainCancellationRepository repo = mock(TrainCancellationRepository.class);
        TrainCancellation row = new TrainCancellation();
        row.setId(7L);
        row.setBookingId(3L);
        row.setAgentCanTxnId("TDRabc");
        row.setTdrStatus("FILED");
        row.setTdrReasonIndex("2");
        row.setRefundAmount(new BigDecimal("120.00"));
        PageResult<TrainCancellation> page = new PageResult<>(List.of(row), 1, 1, 20, 0, 1, true, true, false);
        when(repo.findTdrFilings(eq("TDR"), eq("FILED"), eq(1), anyInt())).thenReturn(page);

        AdminTdrService service = new AdminTdrService(null, repo, null, null);
        PageResult<TdrFilingItem> out = service.filings(" FILED ", 2, 20);

        assertThat(out.totalElements()).isEqualTo(1);
        TdrFilingItem item = out.content().get(0);
        assertThat(item.tdrReference()).isEqualTo("TDRabc");
        assertThat(item.reasonIndex()).isEqualTo("2");
        assertThat(item.refundAmount().value()).isEqualByComparingTo("120.00");
        verify(repo).findTdrFilings("TDR", "FILED", 1, 20);
    }
}
