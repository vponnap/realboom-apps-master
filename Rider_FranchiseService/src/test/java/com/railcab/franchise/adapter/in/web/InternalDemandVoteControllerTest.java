package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.DemandVoteUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;

import jakarta.validation.Validation;

/** The service-to-service erasure of a deleted account's demand votes. */
class InternalDemandVoteControllerTest {

    private final DemandVoteUseCase useCase = mock(DemandVoteUseCase.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalDemandVoteController(useCase,
                    new CommonRequestMapper(new ObjectMapper(), Validation.buildDefaultValidatorFactory().getValidator())))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void detachesTheAccountAndSaysHowManyVotes() throws Exception {
        when(useCase.eraseVoter("u1")).thenReturn(3);

        mvc.perform(post("/api/v1/franchise/internal/demand-votes/erasures").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"userId\":\"u1\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.erased").value(3));
    }

    @Test
    void theAccountIsRequired() throws Exception {
        mvc.perform(post("/api/v1/franchise/internal/demand-votes/erasures").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{}}"))
                .andExpect(status().isBadRequest());
        verify(useCase, never()).eraseVoter(any());
    }
}
