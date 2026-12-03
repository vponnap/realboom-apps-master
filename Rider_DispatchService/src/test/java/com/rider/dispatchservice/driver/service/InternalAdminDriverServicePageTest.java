package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalAdminDriverServicePageTest {

    private final DriverRepository drivers = mock(DriverRepository.class);
    private final InternalAdminDriverService service =
            new InternalAdminDriverService(drivers, mock(DriverRideRequestEventRepository.class));

    @Test
    void returnsTheRowsAndTotalOfTheRequestedPage() {
        DriverEntity d = DriverEntity.builder().id("d1").name("Ravi").phoneNumber("9000000001").build();
        when(drivers.search(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(d), Pageable.ofSize(20), 41));

        var page = service.page("rav", 1, 20);

        assertEquals(41, page.totalElements());
        assertEquals("d1", page.content().get(0).getId());
    }

    @Test
    void capsThePageSizeAndClampsNegativePages() {
        when(drivers.search(any(), any(Pageable.class))).thenReturn(Page.empty());

        service.page(null, -3, 100_000);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(drivers).search(any(), captor.capture());
        assertEquals(InternalAdminDriverService.MAX_PAGE_SIZE, captor.getValue().getPageSize());
        assertEquals(0, captor.getValue().getPageNumber());
    }
}
