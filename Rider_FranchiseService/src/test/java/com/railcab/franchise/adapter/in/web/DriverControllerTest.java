package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.DriverMembershipUseCase;
import com.railcab.franchise.application.DriverMembershipUseCase.AddDriverCommand;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverMember;

/** The owner's and the administrator's driver lists: organization and owner from the token, paging, 404 for anyone else. */
class DriverControllerTest {

    private static final String BASE = "/api/v1/franchise";

    private final DriverMembershipUseCase drivers = mock(DriverMembershipUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new DriverController(drivers))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    private static void signIn(String userId, String tenantId) {
        var auth = new UsernamePasswordAuthenticationToken(userId, null, List.of());
        auth.setDetails(new CallerDetails(tenantId, false));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private static Paging.Result<DriverMember> onePage() {
        return new Paging.Result<>(List.of(new DriverMember("m1", "f1", "d1", "Ravi", "+919000000001", null,
                Instant.parse("2026-10-31T10:00:00Z"))), 1, 5, 6);
    }

    @Test
    void theOwnerReadsAPageOfTheirFranchisesDrivers() throws Exception {
        signIn("owner-1", "org-a");
        when(drivers.driversOfOwnFranchise("org-a", "owner-1", "f1", new Paging.Query(1, 5))).thenReturn(onePage());

        mvc.perform(get(BASE + "/f1/drivers").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.items[0].memberId").value("m1"))
                .andExpect(jsonPath("$.responseObject.items[0].userId").value("d1"))
                .andExpect(jsonPath("$.responseObject.items[0].name").value("Ravi"))
                .andExpect(jsonPath("$.responseObject.items[0].phone").value("+919000000001"))
                .andExpect(jsonPath("$.responseObject.items[0].onboardedAt").exists())
                .andExpect(jsonPath("$.responseObject.items[0].franchiseId").doesNotExist())
                .andExpect(jsonPath("$.responseObject.page").value(1))
                .andExpect(jsonPath("$.responseObject.size").value(5))
                .andExpect(jsonPath("$.responseObject.totalElements").value(6));
    }

    @Test
    void someoneWhoIsNotTheOwnerGetsNotFound() throws Exception {
        signIn("intruder", "org-a");
        when(drivers.driversOfOwnFranchise(eq("org-a"), eq("intruder"), eq("f1"), any()))
                .thenThrow(FranchiseException.notFound("Franchise not found: f1"));

        mvc.perform(get(BASE + "/f1/drivers"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    @Test
    void aTokenWithoutAnOrganizationIsRefused() throws Exception {
        signIn("owner-1", null);

        mvc.perform(get(BASE + "/f1/drivers")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/admin/f1/drivers")).andExpect(status().isBadRequest());
        verify(drivers, never()).driversOfOwnFranchise(anyString(), anyString(), anyString(), any());
        verify(drivers, never()).driversAsAdmin(anyString(), anyString(), any());
    }

    @Test
    void theAdministratorReadsAnyFranchiseOfTheSessionOrganization() throws Exception {
        signIn("admin-1", "org-b");
        when(drivers.driversAsAdmin("org-b", "f1", new Paging.Query(0, 20))).thenReturn(onePage());
        when(drivers.driversAsAdmin("org-b", "f9", new Paging.Query(0, 20))).thenThrow(FranchiseException.notFound("Franchise not found: f9"));

        mvc.perform(get(BASE + "/admin/f1/drivers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].name").value("Ravi"));
        mvc.perform(get(BASE + "/admin/f9/drivers")).andExpect(status().isNotFound());
    }

    @Test
    void theAdministratorLinksADriverInTheTokensOrganizationNeverTheBodys() throws Exception {
        signIn("admin-1", "org-a");
        when(drivers.linkDriverAsAdmin("org-a", "admin-1", new AddDriverCommand("d1", "f1", "Ravi", null, null)))
                .thenReturn(new AddedDriver("m1", "f1", "d1", true));
        when(drivers.linkDriverAsAdmin("org-a", "admin-1", new AddDriverCommand("d2", "f1", null, null, null)))
                .thenThrow(FranchiseException.conflict("The driver already rides for another franchise of the organization"));

        mvc.perform(post(BASE + "/admin/f1/drivers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"d1\",\"name\":\"Ravi\",\"tenantId\":\"org-b\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.memberId").value("m1"))
                .andExpect(jsonPath("$.responseObject.created").value(true));
        mvc.perform(post(BASE + "/admin/f1/drivers").contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"d2\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post(BASE + "/admin/f1/drivers").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ravi\"}"))
                .andExpect(status().isBadRequest());
        verify(drivers, never()).linkDriverAsAdmin(eq("org-b"), anyString(), any());
    }

    @Test
    void theAdministratorUnlinksADriver() throws Exception {
        signIn("admin-1", "org-a");
        org.mockito.Mockito.doThrow(FranchiseException.notFound("Driver not found")).when(drivers)
                .unlinkDriverAsAdmin("org-a", "admin-1", "f1", "d9");

        mvc.perform(delete(BASE + "/admin/f1/drivers/d1")).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        verify(drivers).unlinkDriverAsAdmin("org-a", "admin-1", "f1", "d1");
        mvc.perform(delete(BASE + "/admin/f1/drivers/d9")).andExpect(status().isNotFound());
    }
}
