package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import com.rider.dispatchservice.security.JwtProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full stack (JWT filter + controller + service + JPA on H2) for the payout account endpoints and the driver
 * registration fields (name rule, date of birth, payout account). The Redis-backed cache is mocked.
 */
@SpringBootTest(properties = "rider.internal.service-token=test-service-token")
@AutoConfigureMockMvc
class DriverPayoutAccountControllerTest {

    private static final String PATH = "/api/v1/dispatch/drivers/{driverId}/payout-account";
    private static final String ACCOUNT_NUMBER = "123456789012";
    private static final String VALID_BODY = """
            {"accountHolderName":"Ravi Kumar","accountNumber":"123456789012","ifscCode":"hdfc0001234","bankName":"HDFC Bank"}
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private DriverRepository driverRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProperties jwtProperties;
    @MockBean private DriverCacheService driverCacheService;

    @BeforeEach
    void clean() {
        jdbcTemplate.update("DELETE FROM driver_payout_accounts");
        jdbcTemplate.update("DELETE FROM driver_ride_request_events");
        jdbcTemplate.update("DELETE FROM driver_fcm_tokens");
        jdbcTemplate.update("DELETE FROM drivers");
    }

    private void driver(String id, String tenant) {
        driverRepository.save(DriverEntity.builder().id(id).name("Driver").phoneNumber("phone-" + id)
                .tenantId(tenant).status(DriverStatus.OFFLINE).isDriverOnline(false)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build());
    }

    private String bearer(String userId, String role, String tenantId) {
        var builder = Jwts.builder().subject(userId).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 3_600_000));
        if (tenantId != null) {
            builder.claim("tenantId", tenantId);
        }
        return "Bearer " + builder.signWith(Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void driverSavesAndReadsOwnAccountMasked() throws Exception {
        driver("d1", "org-a");
        String token = bearer("d1", "DRIVER", "org-a");

        mockMvc.perform(get(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object").value(nullValue()));

        MvcResult saved = mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.accountHolderName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.object.accountNumberMasked").value("XXXXXXXX9012"))
                .andExpect(jsonPath("$.object.accountNumberLast4").value("9012"))
                .andExpect(jsonPath("$.object.ifscCode").value("HDFC0001234"))
                .andExpect(jsonPath("$.object.bankName").value("HDFC Bank"))
                .andExpect(jsonPath("$.object.updatedAt").isNotEmpty())
                .andReturn();
        assertThat(saved.getResponse().getContentAsString()).doesNotContain(ACCOUNT_NUMBER);

        MvcResult read = mockMvc.perform(get(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.accountNumberMasked").value("XXXXXXXX9012"))
                .andReturn();
        assertThat(read.getResponse().getContentAsString()).doesNotContain(ACCOUNT_NUMBER);
        assertThat(jdbcTemplate.queryForObject("select tenant_id from driver_payout_accounts where driver_id = 'd1'",
                String.class)).isEqualTo("org-a");
    }

    @Test
    void invalidBodiesAreRejectedWith400() throws Exception {
        driver("d1", "org-a");
        String token = bearer("d1", "DRIVER", "org-a");
        String[] invalid = {
                "{\"accountHolderName\":\"Ravi 2\",\"accountNumber\":\"123456789012\",\"ifscCode\":\"HDFC0001234\"}",
                "{\"accountHolderName\":\"Ravi Kumar\",\"accountNumber\":\"12345\",\"ifscCode\":\"HDFC0001234\"}",
                "{\"accountHolderName\":\"Ravi Kumar\",\"accountNumber\":\"123456789012\",\"ifscCode\":\"HDFC1001234\"}",
                "{\"accountNumber\":\"123456789012\",\"ifscCode\":\"HDFC0001234\"}",
        };
        for (String body : invalid) {
            mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(false));
        }
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(invalid[0]))
                .andExpect(jsonPath("$.errorMsg").value(
                        "accountHolderName: Name may contain only letters, spaces, '.', apostrophe and hyphen."));
        assertThat(jdbcTemplate.queryForObject("select count(*) from driver_payout_accounts", Integer.class)).isZero();
    }

    @Test
    void driverSavesOwnUpiIdLowerCasedAndGetsItBackUnmaskedAndOtherOrganizationsCannotSeeIt() throws Exception {
        driver("d1", "org-a");
        String token = bearer("d1", "DRIVER", "org-a");
        String body = """
                {"accountHolderName":"Ravi Kumar","accountNumber":"123456789012","ifscCode":"HDFC0001234",
                 "upiId":"  Ravi.Kumar-1@OkHDFC "}
                """;

        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.upiId").value("ravi.kumar-1@okhdfc"));
        mockMvc.perform(get(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.upiId").value("ravi.kumar-1@okhdfc"));
        assertThat(jdbcTemplate.queryForObject("select upi_id from driver_payout_accounts where driver_id = 'd1'",
                String.class)).isEqualTo("ravi.kumar-1@okhdfc");
        mockMvc.perform(get(PATH, "d1").header(HttpHeaders.AUTHORIZATION, bearer("admin-b", "ADMIN", "org-b")))
                .andExpect(status().isNotFound());

        // A blank UPI id clears it (PUT replaces the account).
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY.replace("}", ",\"upiId\":\"  \"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.upiId").value(nullValue()));
    }

    @Test
    void theUpiIdCanBeChangedWithoutTheAccountNumber_andABodyWithoutUpiIdKeepsIt() throws Exception {
        driver("d1", "org-a");
        String token = bearer("d1", "DRIVER", "org-a");
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());

        // The app only has the masked number: it sends the other fields and the UPI id.
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"accountHolderName":"Ravi Kumar","ifscCode":"HDFC0001234","upiId":"ravi@okaxis"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.upiId").value("ravi@okaxis"))
                .andExpect(jsonPath("$.object.accountNumberLast4").value("9012"));
        assertThat(jdbcTemplate.queryForObject("select account_number from driver_payout_accounts where driver_id = 'd1'",
                String.class)).isEqualTo(ACCOUNT_NUMBER);

        // The wallet payout form (no upiId in its body) replaces the bank details but keeps the UPI id.
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY.replace("123456789012", "999988887777")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.upiId").value("ravi@okaxis"))
                .andExpect(jsonPath("$.object.accountNumberLast4").value("7777"));
    }

    @Test
    void aFirstAccountWithoutAnAccountNumberIsRejectedWith400() throws Exception {
        driver("d1", "org-a");
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, bearer("d1", "DRIVER", "org-a"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"accountHolderName":"Ravi Kumar","ifscCode":"HDFC0001234","upiId":"ravi@okaxis"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("accountNumber: Account number is required."));
        assertThat(jdbcTemplate.queryForObject("select count(*) from driver_payout_accounts", Integer.class)).isZero();
    }

    @Test
    void invalidUpiIdsAreRejectedWith400AndNothingIsStored() throws Exception {
        driver("d1", "org-a");
        String token = bearer("d1", "DRIVER", "org-a");
        for (String upi : new String[] {"ravi", "r@okhdfc", "ravi@ok1hdfc", "ravi kumar@okhdfc", "ravi@@okhdfc",
                "ravi@o", "a".repeat(95) + "@okhdfc"}) {
            String body = VALID_BODY.replace("}", ",\"upiId\":\"" + upi + "\"}");
            mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(false));
        }
        assertThat(jdbcTemplate.queryForObject("select count(*) from driver_payout_accounts", Integer.class)).isZero();
    }

    @Test
    void aDriverCannotReadOrWriteAnotherDriversAccount() throws Exception {
        driver("d1", "org-a");
        driver("d2", "org-a");
        String token = bearer("d1", "DRIVER", "org-a");

        mockMvc.perform(get(PATH, "d2").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(PATH, "d2").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void anUnauthenticatedCallerGets401() throws Exception {
        driver("d1", "org-a");
        mockMvc.perform(get(PATH, "d1")).andExpect(status().isUnauthorized());
    }

    @Test
    void anotherOrganizationsStaffGets404AndTheirOwnStaffSeesIt() throws Exception {
        driver("d1", "org-a");
        mockMvc.perform(put(PATH, "d1").header(HttpHeaders.AUTHORIZATION, bearer("d1", "DRIVER", "org-a"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());

        mockMvc.perform(get(PATH, "d1").header(HttpHeaders.AUTHORIZATION, bearer("admin-b", "ADMIN", "org-b")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(PATH, "d1").header(HttpHeaders.AUTHORIZATION, bearer("admin-a", "ADMIN", "org-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.accountNumberLast4").value("9012"));
        mockMvc.perform(get(PATH, "missing").header(HttpHeaders.AUTHORIZATION, bearer("admin-a", "ADMIN", "org-a")))
                .andExpect(status().isNotFound());
    }

    @Test
    void registrationStoresDateOfBirthAndPayoutAccount() throws Exception {
        String dob = LocalDate.now().minusYears(30).toString();
        mockMvc.perform(post("/api/v1/dispatch/drivers").header(HttpHeaders.AUTHORIZATION, bearer("d7", "DRIVER", "org-a"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"driverId":"d7","name":"राजेश O'Neil-Kumar","phoneNumber":"9876500007",
                                 "dateOfBirth":"%s",
                                 "payoutAccount":{"accountHolderName":"Rajesh Kumar","accountNumber":"000123456789",
                                                  "ifscCode":"SBIN0000123"}}
                                """.formatted(dob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.id").value("d7"))
                .andExpect(jsonPath("$.object.dateOfBirth").value(dob))
                .andExpect(jsonPath("$.object.payoutAccount").doesNotExist());

        assertThat(driverRepository.findById("d7")).get().extracting(DriverEntity::getTenantId).isEqualTo("org-a");
        mockMvc.perform(get(PATH, "d7").header(HttpHeaders.AUTHORIZATION, bearer("d7", "DRIVER", "org-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.accountNumberMasked").value("XXXXXXXX6789"))
                .andExpect(jsonPath("$.object.ifscCode").value("SBIN0000123"));
    }

    @Test
    void registrationRejectsDigitsInTheNameAnUnderAgeDriverAndABadPayoutAccount() throws Exception {
        mockMvc.perform(post("/api/v1/dispatch/drivers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"d8\",\"name\":\"Ravi 2\",\"phoneNumber\":\"9876500008\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value(containsString("Name may contain only letters")));

        mockMvc.perform(post("/api/v1/dispatch/drivers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"d8\",\"name\":\"Ravi\",\"phoneNumber\":\"9876500008\",\"dateOfBirth\":\""
                                + LocalDate.now().minusYears(10) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("Driver must be at least 18 years old."));

        mockMvc.perform(post("/api/v1/dispatch/drivers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"d8\",\"name\":\"Ravi\",\"phoneNumber\":\"9876500008\","
                                + "\"payoutAccount\":{\"accountHolderName\":\"Ravi\",\"accountNumber\":\"12\",\"ifscCode\":\"X\"}}"))
                .andExpect(status().isBadRequest());

        assertThat(driverRepository.existsById("d8")).isFalse();
    }
}
