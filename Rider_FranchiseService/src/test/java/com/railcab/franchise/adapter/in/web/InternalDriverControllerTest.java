package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.DriverMembershipUseCase;
import com.railcab.franchise.application.DriverMembershipUseCase.AddDriverCommand;
import com.railcab.franchise.application.DriverMembershipUseCase.DriverFranchiseRef;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverFranchise;
import com.railcab.franchise.domain.driver.DriverFranchiseOption;

/** The service-to-service driver endpoints: the shapes other services read, the required organization and the error statuses. */
class InternalDriverControllerTest {

    private static final String BASE = "/api/v1/franchise/internal/drivers";
    private static final String BODY = """
            {"userId":"d1","franchiseId":"f1","name":"Ravi","phone":"+919000000001","email":null}""";

    private final DriverMembershipUseCase drivers = mock(DriverMembershipUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalDriverController(drivers))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void franchiseOptionsCarryTheCodeAsNameAndTheCity() throws Exception {
        when(drivers.franchiseOptions("org-a")).thenReturn(List.of(new DriverFranchiseOption("f1", "RBM-00001", "vja", "Vijayawada"),
                new DriverFranchiseOption("f2", "RBM-00002", null, null)));

        mvc.perform(get(BASE + "/franchise-options").param("tenantId", "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject[0].franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject[0].code").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject[0].name").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject[0].cityId").value("vja"))
                .andExpect(jsonPath("$.responseObject[0].cityName").value("Vijayawada"))
                .andExpect(jsonPath("$.responseObject[1].cityId").doesNotExist());
    }

    @Test
    void everyReadNeedsTheOrganization() throws Exception {
        mvc.perform(get(BASE + "/franchise-options")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/franchises/f1")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/d1/franchise")).andExpect(status().isBadRequest());
        verify(drivers, never()).franchiseOptions(anyString());
        verify(drivers, never()).driverFranchise(anyString(), anyString());
        verify(drivers, never()).franchiseOfDriver(anyString(), anyString());
    }

    @Test
    void aFranchiseLookupIsFoundWithItsOwnerOrNotFound() throws Exception {
        when(drivers.driverFranchise("org-a", "f1")).thenReturn(Optional.of(new DriverFranchiseRef("f1", "RBM-00001", "RBM-00001", "owner-1")));
        when(drivers.driverFranchise("org-a", "f9")).thenReturn(Optional.empty());

        mvc.perform(get(BASE + "/franchises/f1").param("tenantId", "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(true))
                .andExpect(jsonPath("$.responseObject.franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject.code").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.name").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.ownerUserId").value("owner-1"));
        mvc.perform(get(BASE + "/franchises/f9").param("tenantId", "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(false))
                .andExpect(jsonPath("$.responseObject.franchiseId").doesNotExist());
    }

    @Test
    void addingAMembershipTakesTheOrganizationFromTheHeader() throws Exception {
        when(drivers.addDriver("org-a", new AddDriverCommand("d1", "f1", "Ravi", "+919000000001", null)))
                .thenReturn(new AddedDriver("m1", "f1", "d1", true));

        mvc.perform(post(BASE + "/memberships").header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.memberId").value("m1"))
                .andExpect(jsonPath("$.responseObject.franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject.userId").value("d1"))
                .andExpect(jsonPath("$.responseObject.created").value(true));
    }

    @Test
    void aMembershipWithoutTheHeaderOrARequiredFieldIsABadRequest() throws Exception {
        mvc.perform(post(BASE + "/memberships").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/memberships").header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"d1\",\"franchiseId\":\"f1\",\"name\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        verify(drivers, never()).addDriver(anyString(), any());
    }

    @Test
    void aDriverOfAnotherFranchiseIsAConflictAndAnUnknownFranchiseIsNotFound() throws Exception {
        when(drivers.addDriver(anyString(), any())).thenThrow(FranchiseException.conflict("another franchise"))
                .thenThrow(FranchiseException.notFound("no franchise"));
        mvc.perform(post(BASE + "/memberships").header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));

        mvc.perform(post(BASE + "/memberships").header("X-Tenant-Id", "org-a").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void theFranchiseOfADriverOrNotFoundForACompanyRunDriver() throws Exception {
        when(drivers.franchiseOfDriver("org-a", "d1"))
                .thenReturn(Optional.of(new DriverFranchise("f1", "RBM-00001", Instant.parse("2026-10-31T10:00:00Z"))));
        when(drivers.franchiseOfDriver("org-a", "d2")).thenReturn(Optional.empty());

        mvc.perform(get(BASE + "/d1/franchise").param("tenantId", "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(true))
                .andExpect(jsonPath("$.responseObject.franchiseId").value("f1"))
                .andExpect(jsonPath("$.responseObject.code").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.name").value("RBM-00001"))
                .andExpect(jsonPath("$.responseObject.memberSince").exists());
        mvc.perform(get(BASE + "/d2/franchise").param("tenantId", "org-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.found").value(false));
    }
}
