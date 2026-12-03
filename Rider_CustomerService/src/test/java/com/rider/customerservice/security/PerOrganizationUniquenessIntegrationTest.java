package com.rider.customerservice.security;

import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.corporate.dto.CreateCorporateRequest;
import com.rider.customerservice.corporate.entity.CorporateAccountEntity;
import com.rider.customerservice.corporate.repository.CorporateAccountRepository;
import com.rider.customerservice.corporate.service.CorporateService;
import com.rider.customerservice.customer.dto.CreateCustomerRequest;
import com.rider.customerservice.customer.dto.UpdateCustomerProfileRequest;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.service.CustomerService;
import com.rider.customerservice.offer.dto.OfferResponse;
import com.rider.customerservice.offer.repository.PromoCodeUsageRepository;
import com.rider.customerservice.offer.service.OfferService;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Phone numbers, GSTINs and promo codes are unique per organization, not platform-wide. */
@SpringBootTest
@ActiveProfiles("test")
class PerOrganizationUniquenessIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private CustomerService customerService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private CorporateService corporateService;
    @Autowired private CorporateAccountRepository accountRepository;
    @Autowired private OfferService offerService;
    @Autowired private PromoCodeUsageRepository usageRepository;

    @BeforeEach
    @AfterEach
    void clean() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from promo_code_usages");
        jdbcTemplate.update("delete from promo_code_vehicle_types");
        jdbcTemplate.update("delete from promo_codes");
        jdbcTemplate.update("delete from corporate_employees");
        jdbcTemplate.update("delete from corporate_accounts");
        jdbcTemplate.update("delete from customer_fcm_tokens");
        jdbcTemplate.update("delete from customer_ride_preferences");
        jdbcTemplate.update("delete from customers");
    }

    private static void as(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin", "SUPER_ADMIN", tenantId), null, List.of()));
    }

    private static void asService() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, null), null, List.of()));
    }

    private void row(String id, String phone, String tenantId) {
        customerRepository.save(CustomerEntity.builder().id(id).name(id).phoneNumber(phone).tenantId(tenantId)
                .createdAt(LocalDateTime.of(2026, 1, 1, 0, 0)).updatedAt(LocalDateTime.of(2026, 1, 1, 0, 0)).build());
    }

    private void promo(String id, String code, String tenantId, String description) {
        jdbcTemplate.update("insert into promo_codes (id, code, tenant_id, description, discount_type, discount_value,"
                + " min_order_amount, usage_limit, used_count, per_user_limit, is_active)"
                + " values (?, ?, ?, ?, 'FLAT', 10, 0, 0, 0, 1, true)", id, code, tenantId, description);
    }

    private void usage(String id, String userId, String code, String tenantId) {
        jdbcTemplate.update("insert into promo_code_usages (id, user_id, promo_code, tenant_id) values (?, ?, ?, ?)",
                id, userId, code, tenantId);
    }

    // ---- customer phone -----------------------------------------------------------------------------------------

    @Test
    void samePhoneInTwoOrganizationsBothSucceed() {
        as("org-a");
        customerService.createCustomer(new CreateCustomerRequest("c-a", "A", "+9111", null, null));
        as("org-b");
        customerService.createCustomer(new CreateCustomerRequest("c-b", "B", "+9111", null, null));

        asService();
        assertThat(customerRepository.findById("c-a")).get().extracting(CustomerEntity::getTenantId).isEqualTo("org-a");
        assertThat(customerRepository.findById("c-b")).get().extracting(CustomerEntity::getTenantId).isEqualTo("org-b");
    }

    @Test
    void samePhoneTwiceInOneOrganizationConflicts() {
        as("org-a");
        customerService.createCustomer(new CreateCustomerRequest("c-1", "A", "+9111", null, null));

        assertThatThrownBy(() -> customerService.createCustomer(new CreateCustomerRequest("c-2", "B", "+9111", null, null)))
                .isInstanceOf(CustomerServiceException.class).hasMessageContaining("+9111");
        customerService.createCustomer(new CreateCustomerRequest("c-3", "C", "+9222", null, null));
        assertThatThrownBy(() -> customerService.updateProfile("c-3",
                new UpdateCustomerProfileRequest(null, null, null, "+9111", null, null, null, null, null, null)))
                .isInstanceOf(CustomerServiceException.class);
    }

    @Test
    void unownedDuplicatePhoneConflicts() {
        asService();
        customerService.createCustomer(new CreateCustomerRequest("c-1", "A", "+9111", null, null));
        assertThatThrownBy(() -> customerService.createCustomer(new CreateCustomerRequest("c-2", "B", "+9111", null, null)))
                .isInstanceOf(CustomerServiceException.class);
    }

    @Test
    void phoneExistenceCheckIsLimitedToTheGivenOrganization() {
        row("other", "+9111", "org-b");

        assertThat(customerRepository.existsByPhoneNumberInOrganization("+9111", "org-a")).isFalse();
        assertThat(customerRepository.existsByPhoneNumberInOrganization("+9111", "org-b")).isTrue();
        assertThat(customerRepository.existsByPhoneNumberInOrganization("+9111", null)).isFalse();
    }

    @Test
    void createFromAccountKeepsPhoneHeldByAnotherOrganizationButDropsOneHeldInTheSameOrganization() {
        row("o-b", "+9333", "org-b");
        row("o-a", "+9444", "org-a");
        as("org-a");

        var otherOrgPhone = new UamServiceClient.UamAccount("X", "x@x.com", "+9333");
        assertThat(customerService.getProfile("new-1", null, otherOrgPhone).phoneNumber()).isEqualTo("+9333");
        var sameOrgPhone = new UamServiceClient.UamAccount("Y", "y@x.com", "+9444");
        assertThat(customerService.getProfile("new-2", null, sameOrgPhone).phoneNumber()).isEmpty();
    }

    // ---- GSTIN --------------------------------------------------------------------------------------------------

    @Test
    void sameGstinInTwoOrganizationsBothSucceedAndLookupReturnsOwnRow() {
        as("org-a");
        var a = corporateService.createAccount(new CreateCorporateRequest("Acme A", "GST1", "a@x.com", "1", null));
        as("org-b");
        var b = corporateService.createAccount(new CreateCorporateRequest("Acme B", "GST1", "b@x.com", "2", null));

        as("org-a");
        assertThat(accountRepository.findByGstin("GST1")).get().extracting(CorporateAccountEntity::getId).isEqualTo(a.id());
        as("org-b");
        assertThat(accountRepository.findByGstin("GST1")).get().extracting(CorporateAccountEntity::getId).isEqualTo(b.id());
        as("org-c");
        assertThat(accountRepository.findByGstin("GST1")).isEmpty();
    }

    @Test
    void sameGstinTwiceInOneOrganizationOrAmongUnownedConflicts() {
        as("org-a");
        corporateService.createAccount(new CreateCorporateRequest("Acme", "GST1", "a@x.com", "1", null));
        assertThatThrownBy(() -> corporateService.createAccount(new CreateCorporateRequest("Acme2", "GST1", "a@x.com", "1", null)))
                .isInstanceOf(CustomerServiceException.class).hasMessage("Corporate account already exists for GSTIN: GST1");

        asService();
        corporateService.createAccount(new CreateCorporateRequest("Legacy", "GST9", "a@x.com", "1", null));
        assertThatThrownBy(() -> corporateService.createAccount(new CreateCorporateRequest("Legacy2", "GST9", "a@x.com", "1", null)))
                .isInstanceOf(CustomerServiceException.class);
    }

    @Test
    void unrestrictedGstinLookupWithSeveralMatchesNeverThrowsAndPrefersTheUnownedRow() {
        as("org-a");
        corporateService.createAccount(new CreateCorporateRequest("A", "GST1", "a@x.com", "1", null));
        as("org-b");
        corporateService.createAccount(new CreateCorporateRequest("B", "GST1", "b@x.com", "2", null));

        asService();
        assertThat(accountRepository.findByGstin("GST1")).isPresent();
        var unowned = corporateService.createAccount(new CreateCorporateRequest("U", "GST1", "u@x.com", "3", null));
        assertThat(accountRepository.findByGstin("GST1")).get().extracting(CorporateAccountEntity::getId).isEqualTo(unowned.id());
    }

    // ---- promo codes --------------------------------------------------------------------------------------------

    @Test
    void sameCodeInTwoOrganizationsAndSharedListsOwnPromoOverSharedAndHidesOtherOrganizations() {
        promo("p-shared", "SAVE", null, "shared");
        promo("p-a", "SAVE", "org-a", "own-a");
        promo("p-b", "SAVE", "org-b", "own-b");
        promo("p-b2", "ONLYB", "org-b", "b-only");
        promo("p-s2", "SHAREDONLY", null, "shared-2");

        as("org-a");
        assertThat(offerService.listOffers("u1")).extracting(OfferResponse::description)
                .containsExactlyInAnyOrder("own-a", "shared-2");
        as("org-b");
        assertThat(offerService.listOffers("u1")).extracting(OfferResponse::description)
                .containsExactlyInAnyOrder("own-b", "b-only", "shared-2");
        as("org-c");
        assertThat(offerService.listOffers("u1")).extracting(OfferResponse::description)
                .containsExactlyInAnyOrder("shared", "shared-2");
    }

    @Test
    void redemptionCountsArePerOrganization() {
        promo("p-shared", "SAVE", null, "shared");
        usage("use-1", "u1", "SAVE", "org-a");
        usage("use-2", "u1", "SAVE", "org-b");

        as("org-a");
        assertThat(usageRepository.countByUserIdAndPromoCode("u1", "SAVE")).isEqualTo(1);
        // per-user limit is 1 and org-a's user already redeemed it: gone for org-a, still offered to org-c.
        assertThat(offerService.listOffers("u1")).isEmpty();
        as("org-c");
        assertThat(usageRepository.countByUserIdAndPromoCode("u1", "SAVE")).isZero();
        assertThat(offerService.listOffers("u1")).hasSize(1);
        asService();
        assertThat(usageRepository.countByUserIdAndPromoCode("u1", "SAVE")).isEqualTo(2);
    }
}
