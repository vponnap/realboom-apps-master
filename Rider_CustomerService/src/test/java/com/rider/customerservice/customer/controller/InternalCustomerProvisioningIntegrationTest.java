package com.rider.customerservice.customer.controller;

import com.rider.customerservice.customer.repository.CustomerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The onboarding approval flow creates the customer profile as a backend service, with no user token
 * (the applicant has no session yet). That call used to hit the public POST /api/v1/customers, which
 * needs a user JWT, and answered 401 "Authentication required. Please login." so every approved
 * customer application ended in ACCOUNT_CREATION_FAILED.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalCustomerProvisioningIntegrationTest {

    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String TOKEN = "test-internal-service-token";
    private static final String BODY = """
            {"customerId":"uam-user-1","name":"Asha","phoneNumber":"9876543210","email":"asha@example.com","city":"Pune"}""";

    @Autowired private MockMvc mockMvc;
    @Autowired private CustomerRepository customers;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("delete from customers");
    }

    @AfterEach
    void cleanAfter() {
        jdbc.update("delete from customers");
    }

    @Test
    void theServiceTokenAloneCreatesTheProfile() throws Exception {
        mockMvc.perform(post("/api/v1/internal/customers")
                        .header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated());

        assertThat(customers.findById("uam-user-1")).isPresent();
    }

    @Test
    void aRepeatedCallSaysAlreadyExistsSoTheCallerCanTreatItAsDone() throws Exception {
        mockMvc.perform(post("/api/v1/internal/customers").header(TOKEN_HEADER, TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/internal/customers").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().is4xxClientError())
                .andExpect(content().string(containsString("already exists")));
    }

    @Test
    void withoutTheServiceTokenTheInternalPathIsRefused() throws Exception {
        mockMvc.perform(post("/api/v1/internal/customers")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/internal/customers").header(TOKEN_HEADER, "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());

        assertThat(customers.findById("uam-user-1")).isEmpty();
    }

    @Test
    void thePublicPathStillNeedsAUserLoginAndIgnoresTheServiceToken() throws Exception {
        mockMvc.perform(post("/api/v1/customer/customers").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Authentication required. Please login."));
    }
}
