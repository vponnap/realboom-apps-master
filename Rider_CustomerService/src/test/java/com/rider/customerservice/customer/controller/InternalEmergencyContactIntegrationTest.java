package com.rider.customerservice.customer.controller;

import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.entity.EmergencyContactEmbeddable;
import com.rider.customerservice.customer.repository.CustomerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Service-token protected emergency-contact lookup used by Rider_RideService's SOS alerting. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalEmergencyContactIntegrationTest {

    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String TOKEN = "test-internal-service-token";
    private static final String PATH = "/api/v1/internal/customers/%s/emergency-contact";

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

    private void save(String id, EmergencyContactEmbeddable contact) {
        customers.save(CustomerEntity.builder().id(id).name("Asha").emergencyContact(contact).build());
    }

    @Test
    void returnsTheContactWithTheServiceToken() throws Exception {
        save("c1", EmergencyContactEmbeddable.builder().name("Meera").phone("+919800000001").build());

        mockMvc.perform(get(PATH.formatted("c1")).header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Meera"))
                .andExpect(jsonPath("$.phone").value("+919800000001"));
    }

    @Test
    void customerWithoutContactPhoneIsNotFound() throws Exception {
        save("c2", null);

        mockMvc.perform(get(PATH.formatted("c2")).header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownCustomerIsNotFound() throws Exception {
        mockMvc.perform(get(PATH.formatted("ghost")).header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isNotFound());
    }

    @Test
    void withoutOrWithWrongServiceTokenItIsRefused() throws Exception {
        save("c1", EmergencyContactEmbeddable.builder().phone("+919800000001").build());

        mockMvc.perform(get(PATH.formatted("c1"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(PATH.formatted("c1")).header(TOKEN_HEADER, "wrong-token"))
                .andExpect(status().isUnauthorized());
    }
}
