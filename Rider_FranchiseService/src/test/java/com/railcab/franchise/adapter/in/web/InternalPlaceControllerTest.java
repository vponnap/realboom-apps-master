package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.PlaceLocateUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.location.LocatedPlace;
import com.railcab.franchise.domain.location.LocationType;

/** The service-to-service place of a map point (build contract "Locate"). */
class InternalPlaceControllerTest {

    private static final String URL = "/api/v1/franchise/internal/places/locate";

    private final PlaceLocateUseCase places = mock(PlaceLocateUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalPlaceController(places))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void answersTheDeepestPlaceWithItsPath() throws Exception {
        when(places.locate("org-a", 16.51, 80.63, null)).thenReturn(Optional.of(
                new LocatedPlace("ward-12", LocationType.WARD, "Ward 12", List.of("ward-12", "city-1", "ap"))));

        mvc.perform(get(URL).param("lat", "16.51").param("lng", "80.63").param("tenantId", "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.locationId").value("ward-12"))
                .andExpect(jsonPath("$.responseObject.type").value("WARD"))
                .andExpect(jsonPath("$.responseObject.name").value("Ward 12"))
                .andExpect(jsonPath("$.responseObject.path[1]").value("city-1"));
    }

    @Test
    void theOrganizationMayComeInTheHeaderAndAPointInNoPlaceIs404() throws Exception {
        when(places.locate("org-b", 1.0, 2.0, null)).thenReturn(Optional.empty());

        mvc.perform(get(URL).param("lat", "1").param("lng", "2").header("X-Tenant-Id", "org-b"))
                .andExpect(status().isNotFound());
    }

    @Test
    void noOrganizationOrNoPointIsABadRequest() throws Exception {
        mvc.perform(get(URL).param("lat", "1").param("lng", "2")).andExpect(status().isBadRequest());
        mvc.perform(get(URL).param("lat", "1").param("tenantId", "org-a")).andExpect(status().isBadRequest());
        verify(places, never()).locate(any(), anyDouble(), anyDouble(), any());
    }
}
