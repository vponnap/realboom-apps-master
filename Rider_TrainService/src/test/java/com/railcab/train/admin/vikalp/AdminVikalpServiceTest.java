package com.railcab.train.admin.vikalp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.vikalp.dto.VikalpAllotmentItem;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.PageResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminVikalpServiceTest {

    @Test
    void summarisesTheLatestOptInOfVikalpOptedBookings() {
        TrainBookingRepository repo = mock(TrainBookingRepository.class);
        TrainBooking b = new TrainBooking();
        b.setId(9L);
        b.setClientTxnId("C9");
        b.setPnr("1234567890");
        b.setBookingResponse("{\"vikalp_selections\":[{\"opted_at\":\"t1\",\"token\":\"0\",\"selectedTrainIndices\":[\"0\"],\"specialTrainFlag\":\"0\"},"
                + "{\"opted_at\":\"t2\",\"selectedTrainIndices\":[\"0\",\"2\"],\"specialTrainFlag\":\"1\",\"response\":{\"statusMessage\":\"OK\"}}]}");
        when(repo.searchForAdmin(any(TrainBookingAdminFilter.class), anyInt(), anyInt()))
                .thenReturn(new PageResult<>(List.of(b), 1, 1, 20, 0, 1, true, true, false));

        PageResult<VikalpAllotmentItem> out = new AdminVikalpService(repo, new ObjectMapper()).list(1, 20);

        VikalpAllotmentItem item = out.content().get(0);
        assertThat(item.optedAt()).isEqualTo("t2");
        assertThat(item.selectedTrains()).isEqualTo(2);
        assertThat(item.specialTrainFlag()).isEqualTo("1");
        assertThat(item.irctcMessage()).isEqualTo("OK");
        assertThat(item.optInCount()).isEqualTo(2);
        ArgumentCaptor<TrainBookingAdminFilter> f = ArgumentCaptor.forClass(TrainBookingAdminFilter.class);
        verify(repo).searchForAdmin(f.capture(), anyInt(), anyInt());
        assertThat(f.getValue().includeStatuses()).containsExactly("VIKALP_OPTED");
    }

    @Test
    void toleratesMissingOrBrokenStoredResponse() {
        TrainBookingRepository repo = mock(TrainBookingRepository.class);
        TrainBooking none = new TrainBooking();
        none.setId(1L);
        TrainBooking broken = new TrainBooking();
        broken.setId(2L);
        broken.setBookingResponse("{not json");
        when(repo.searchForAdmin(any(TrainBookingAdminFilter.class), anyInt(), anyInt()))
                .thenReturn(new PageResult<>(List.of(none, broken), 2, 1, 20, 0, 2, true, true, false));

        List<VikalpAllotmentItem> items = new AdminVikalpService(repo, new ObjectMapper()).list(1, 20).content();

        assertThat(items).extracting(VikalpAllotmentItem::optInCount).containsExactly(0, 0);
        assertThat(items).extracting(VikalpAllotmentItem::optedAt).containsOnlyNulls();
    }
}
