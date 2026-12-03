package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.SaleSplitUseCase;
import com.railcab.franchise.application.SaleSplitUseCase.SaleQuery;
import com.railcab.franchise.application.SaleSplitUseCase.Share;
import com.railcab.franchise.application.SaleSplitUseCase.Split;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.rule.ScopeLevel;

import jakarta.validation.Validation;

/** The service-to-service split of a sale: the request shape, the answer, and a missing plan as 404. */
class InternalSaleSplitControllerTest {

    private final SaleSplitUseCase useCase = mock(SaleSplitUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalSaleSplitController(useCase,
                    new CommonRequestMapper(new ObjectMapper().findAndRegisterModules(), Validation.buildDefaultValidatorFactory().getValidator())))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    private static String body(String gross) {
        return "{\"requestObject\":{\"tenantId\":\"org-a\",\"vertical\":\"BESTRIDE_RIDER_APP\",\"cityCode\":\"VJW\",\"gross\":" + gross
                + ",\"occurredOn\":\"2026-11-08\"}}";
    }

    @Test
    void answersThePlatformFeeAndTheProviderShare() throws Exception {
        // A JSON number's scale is not the request's text, so the amount is compared by value.
        when(useCase.split(org.mockito.ArgumentMatchers.argThat((SaleQuery q) -> q.tenantId().equals("org-a") && q.franchiseId() == null
                && q.vertical().equals("BESTRIDE_RIDER_APP") && q.cityCode().equals("VJW") && q.gross().compareTo(new BigDecimal("250")) == 0
                && q.occurredOn().equals(LocalDate.parse("2026-11-08")))))
                .thenReturn(new Split("p1", 3, ScopeLevel.CITY_VERTICAL, new BigDecimal("250.00"), BigDecimal.ZERO,
                        List.of(new Share(CommissionParty.PLATFORM, new BigDecimal("25.00")), new Share(CommissionParty.PROVIDER, new BigDecimal("225.00"))),
                        new BigDecimal("25.00"), new BigDecimal("225.00")));

        mvc.perform(post("/api/v1/franchise/internal/sales/splits").contentType(MediaType.APPLICATION_JSON).content(body("250.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.platformFee.code").value("INR"))
                .andExpect(jsonPath("$.responseObject.platformFee.value").value(25.00))
                .andExpect(jsonPath("$.responseObject.providerShare.value").value(225.00))
                .andExpect(jsonPath("$.responseObject.shares[1].amount.value").value(225.00))
                .andExpect(jsonPath("$.responseObject.planId").value("p1"))
                .andExpect(jsonPath("$.responseObject.planVersion").value(3))
                .andExpect(jsonPath("$.responseObject.scopeLevel").value("CITY_VERTICAL"))
                .andExpect(jsonPath("$.responseObject.shares[1].party").value("PROVIDER"));
    }

    @Test
    void noPlanInForceIs404() throws Exception {
        when(useCase.split(any())).thenThrow(FranchiseException.notFound("No commission plan"));

        mvc.perform(post("/api/v1/franchise/internal/sales/splits").contentType(MediaType.APPLICATION_JSON).content(body("100")))
                .andExpect(status().isNotFound());
    }

    @Test
    void anAmountOfZeroOrAMissingFieldIsABadRequest() throws Exception {
        mvc.perform(post("/api/v1/franchise/internal/sales/splits").contentType(MediaType.APPLICATION_JSON).content(body("0")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/franchise/internal/sales/splits").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"tenantId\":\"org-a\",\"gross\":10,\"occurredOn\":\"2026-11-08\"}}"))
                .andExpect(status().isBadRequest());
        verify(useCase, never()).split(any());
    }
}
