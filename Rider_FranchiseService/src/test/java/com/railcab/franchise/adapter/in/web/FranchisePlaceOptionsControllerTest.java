package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.LocationUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationType;

/** The franchise form's place picker: usable places only, whatever the caller asks for. */
class FranchisePlaceOptionsControllerTest {

    private static final String BASE = "/api/v1/franchise/place-options";

    private final LocationUseCase places = mock(LocationUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FranchisePlaceOptionsController(places))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    private static Location state() {
        return new Location("ap", "IN", LocationType.STATE, "AP", "Andhra Pradesh", null, true, 0, 0, null, null);
    }

    @Test
    void listsOnlyUsablePlacesOfTheCountryAndType() throws Exception {
        when(places.search(any(), any())).thenReturn(new Paging.Result<>(List.of(state()), 0, 100, 1));

        mvc.perform(get(BASE).param("countryCode", "in").param("type", "STATE").param("q", " andhra ").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].id").value("ap"))
                .andExpect(jsonPath("$.responseObject.totalElements").value(1));

        ArgumentCaptor<LocationFilter> filter = ArgumentCaptor.forClass(LocationFilter.class);
        verify(places).search(filter.capture(), eq(new Paging.Query(0, 100)));
        assertThat(filter.getValue()).isEqualTo(new LocationFilter("IN", LocationType.STATE, null, null, null, true, "andhra"));
    }

    @Test
    void listsTheUsableChildrenOfAPlaceAndNeverTheInactiveOnes() throws Exception {
        when(places.children(eq("ap"), eq(false), eq(null), any())).thenReturn(new Paging.Result<>(List.of(), 0, 20, 0));

        mvc.perform(get(BASE + "/ap/children")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.totalElements").value(0));

        verify(places).children("ap", false, null, new Paging.Query(0, 20));
    }

    @Test
    void anUnknownTypeIsABadRequest() throws Exception {
        mvc.perform(get(BASE).param("type", "PLANET")).andExpect(status().isBadRequest());
    }
}
