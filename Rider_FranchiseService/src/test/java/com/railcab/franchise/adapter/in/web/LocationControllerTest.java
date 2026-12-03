package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.LocationImportUseCase;
import com.railcab.franchise.application.LocationImportUseCase.Result;
import com.railcab.franchise.application.LocationUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationCsvParser;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;

import jakarta.validation.Validation;

/** The locations endpoints: identity comes from the token, bodies are validated, filters are read, failures use the standard envelope. */
class LocationControllerTest {
    private static final String TENANT = "org-a";
    private static final String USER = "user-1";
    private static final String BASE = "/api/v1/franchise/locations";

    private final LocationUseCase useCase = mock(LocationUseCase.class);
    private final LocationImportUseCase importer = mock(LocationImportUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken(USER, null, List.of());
        auth.setDetails(new CallerDetails(TENANT, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new LocationController(useCase, importer, mapper)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static Location town() {
        return new Location("t1", "IN", LocationType.TOWN, "NZ", "Nuzvid", new LocationRef("d1", LocationType.DISTRICT, "KR", "Krishna"), true, 3, 2,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"));
    }

    @Test
    void theListReadsTheFiltersAndShowsLevelAndParent() throws Exception {
        when(useCase.search(any(), any())).thenReturn(new Paging.Result<>(List.of(town()), 1, 5, 11));

        mvc.perform(get(BASE).param("countryCode", "in").param("type", "town").param("level", "urban").param("parentId", "d1")
                .param("active", "true").param("usable", "true").param("q", " nuz ").param("page", "1").param("size", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.totalElements").value(11))
                .andExpect(jsonPath("$.responseObject.items[0].id").value("t1")).andExpect(jsonPath("$.responseObject.items[0].type").value("TOWN"))
                .andExpect(jsonPath("$.responseObject.items[0].level").value("URBAN")).andExpect(jsonPath("$.responseObject.items[0].levelNumber").value(2))
                .andExpect(jsonPath("$.responseObject.items[0].parentId").value("d1")).andExpect(jsonPath("$.responseObject.items[0].parent.name").value("Krishna"))
                .andExpect(jsonPath("$.responseObject.items[0].version").value(2));

        ArgumentCaptor<LocationFilter> filter = ArgumentCaptor.forClass(LocationFilter.class);
        ArgumentCaptor<Paging.Query> page = ArgumentCaptor.forClass(Paging.Query.class);
        verify(useCase).search(filter.capture(), page.capture());
        assertThat(filter.getValue()).isEqualTo(new LocationFilter("IN", LocationType.TOWN, LocationLevel.URBAN, "d1", true, true, "nuz"));
        assertThat(page.getValue()).isEqualTo(new Paging.Query(1, 5));
    }

    @Test
    void anUnknownTypeLevelOrCountryIsA400() throws Exception {
        mvc.perform(get(BASE).param("type", "planet")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("INVALID"));
        mvc.perform(get(BASE).param("level", "galaxy")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE).param("countryCode", "IND")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }

    @Test
    void onePlaceAndItsChildrenAreRead() throws Exception {
        when(useCase.get("t1")).thenReturn(town());
        when(useCase.get("nope")).thenThrow(FranchiseException.notFound("Location not found: nope"));
        when(useCase.children(eq("d1"), anyBoolean(), any(), any())).thenReturn(new Paging.Result<>(List.of(town()), 0, 20, 1));

        mvc.perform(get(BASE + "/t1")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.code").value("NZ"));
        mvc.perform(get(BASE + "/nope")).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        mvc.perform(get(BASE + "/d1/children").param("includeInactive", "true").param("q", "nu")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].id").value("t1"));

        verify(useCase).children("d1", true, "nu", new Paging.Query(0, 20));
    }

    @Test
    void aPlaceIsAddedAndChangedWithTheCallerTakenFromTheToken() throws Exception {
        when(useCase.create(eq(TENANT), eq(USER), any())).thenReturn(town());
        when(useCase.update(eq(TENANT), eq(USER), eq("t1"), any())).thenReturn(town());
        String body = "{\"requestObject\":{\"countryCode\":\"IN\",\"type\":\"TOWN\",\"code\":\"NZ\",\"name\":\"Nuzvid\",\"parentId\":\" d1 \",\"sortOrder\":3,"
                + "\"version\":2}}";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.name").value("Nuzvid"));
        mvc.perform(put(BASE + "/t1").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());

        ArgumentCaptor<LocationUseCase.Command> command = ArgumentCaptor.forClass(LocationUseCase.Command.class);
        verify(useCase).create(eq(TENANT), eq(USER), command.capture());
        assertThat(command.getValue()).isEqualTo(new LocationUseCase.Command("IN", "TOWN", "NZ", "Nuzvid", "d1", null, 3, 2L));
    }

    @Test
    void aBadPlaceBodyIsRejectedWithFieldErrors() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"countryCode\":\"IND\",\"sortOrder\":-1}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }

    @Test
    void aPlaceIsActivatedOrDeactivatedAndAConflictIsA409() throws Exception {
        when(useCase.setActive(TENANT, USER, "t1", false, 4L)).thenReturn(town());
        when(useCase.setActive(TENANT, USER, "t2", false, null)).thenThrow(FranchiseException.conflict("The location is used by franchise plans"));

        mvc.perform(put(BASE + "/t1/status").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"active\":false,\"version\":4}}"))
                .andExpect(status().isOk());
        mvc.perform(put(BASE + "/t2/status").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"active\":false}}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("CONFLICT"));
        mvc.perform(put(BASE + "/t1/status").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{}}")).andExpect(status().isBadRequest());
    }

    @Test
    void aCsvImportIsPassedOnWithItsDryRunFlagAndTheResultIsReturned() throws Exception {
        when(importer.importCsv(eq(TENANT), eq(USER), any(), anyBoolean())).thenReturn(new Result(true, false, 2, 2, 0, 0, 0, false, List.of()));

        mvc.perform(post(BASE + "/imports").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"csv\":\"country_code,type,code,name\\nIN,STATE,AP,Andhra\",\"dryRun\":true}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.dryRun").value(true))
                .andExpect(jsonPath("$.responseObject.created").value(2)).andExpect(jsonPath("$.responseObject.applied").value(false));

        verify(importer).importCsv(TENANT, USER, "country_code,type,code,name\nIN,STATE,AP,Andhra", true);
    }

    @Test
    void jsonRowsAreImportedAndNotDryRunByDefault() throws Exception {
        when(importer.importRows(eq(TENANT), eq(USER), any(), anyBoolean())).thenReturn(new Result(false, true, 1, 1, 0, 0, 0, false, List.of()));

        mvc.perform(post(BASE + "/imports").contentType(MediaType.APPLICATION_JSON).content(
                "{\"requestObject\":{\"rows\":[{\"countryCode\":\"IN\",\"type\":\"CITY\",\"code\":\"HYD\",\"name\":\"Hyderabad\",\"parentType\":\"STATE\","
                        + "\"parentCode\":\"TS\"}]}}")).andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.applied").value(true));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LocationCsvParser.Row>> rows = ArgumentCaptor.forClass(List.class);
        verify(importer).importRows(eq(TENANT), eq(USER), rows.capture(), eq(false));
        assertThat(rows.getValue()).containsExactly(new LocationCsvParser.Row(1, 1, "IN", "CITY", "HYD", "Hyderabad", "STATE", "TS", ""));
    }

    @Test
    void anImportNeedsExactlyOneOfCsvAndRows() throws Exception {
        mvc.perform(post(BASE + "/imports").contentType(MediaType.APPLICATION_JSON).content("{\"requestObject\":{\"dryRun\":true}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Give either csv or rows"));
        mvc.perform(post(BASE + "/imports").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"csv\":\"a\",\"rows\":[{\"code\":\"x\"}]}}")).andExpect(status().isBadRequest());
        verifyNoInteractions(importer);
    }
}
