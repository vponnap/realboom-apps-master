package com.rider.onboardingservice.integration.provisioning;

import com.rider.onboardingservice.config.DefaultOnboardingDefinitions;
import com.rider.onboardingservice.config.WebClientConfig;
import com.rider.onboardingservice.dto.SchemaField;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Optional;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DRIVER belongs to the rider application for its organization choice, but is still created on the role path. */
class DriverApplicationMappingTest {

    @Test
    void driverMapsToTheRiderApplicationButIsNotAnApplicationMember() {
        assertEquals(Optional.of("BESTRIDE_RIDER_APP"), ApplicationProvisioningConstants.applicationCodeFor("DRIVER"));
        assertEquals(Optional.empty(), ApplicationProvisioningConstants.memberApplicationCodeFor("DRIVER"));
        assertTrue(ApplicationProvisioningConstants.isRiderApplicationType("DRIVER"));
    }

    @Test
    void matrimonyAndCustomerAreUnchanged() {
        assertEquals(Optional.of(ApplicationProvisioningConstants.MATRIMONY_APPLICATION_CODE),
                ApplicationProvisioningConstants.memberApplicationCodeFor("MATRIMONY_MEMBER"));
        assertFalse(ApplicationProvisioningConstants.isRiderApplicationType("MATRIMONY_MEMBER"));
        assertEquals(Optional.empty(), ApplicationProvisioningConstants.applicationCodeFor("CUSTOMER"));
        assertEquals(Optional.empty(), ApplicationProvisioningConstants.memberApplicationCodeFor(null));
        assertFalse(ApplicationProvisioningConstants.isRiderApplicationType(null));
    }

    @Test
    void driverNoticesKeepTheirPlainEvents() {
        assertEquals("ONBOARDING_APPROVED", ApplicationProvisioningConstants.notificationEventFor("DRIVER", "ONBOARDING_APPROVED"));
        assertEquals("MATRIMONY_ONBOARDING_APPROVED",
                ApplicationProvisioningConstants.notificationEventFor("MATRIMONY_MEMBER", "ONBOARDING_APPROVED"));
    }

    @Test
    void theDriverFormAsksAnOptionalUpiIdWithDispatchsRule() {
        SchemaField upi = DefaultOnboardingDefinitions.driverDefinition().getSteps().stream()
                .filter(step -> "bank_details".equals(step.getKey()))
                .flatMap(step -> step.getFields().stream())
                .filter(field -> "upiId".equals(field.getKey()))
                .findFirst().orElseThrow();

        assertFalse(upi.isRequired());
        assertEquals("Enter a valid UPI ID, e.g. name@bank", upi.getPatternErrorMessage());
        Pattern rule = Pattern.compile(upi.getPattern());
        assertTrue(rule.matcher("ravi.k@okhdfc").matches());
        assertFalse(rule.matcher("ravi@").matches());
        assertFalse(rule.matcher("not-a-upi").matches());
    }

    @Test
    void theFranchiseClientBeanIsBuiltWithOrWithoutAnExplicitAddress() {
        WebClientConfig config = new WebClientConfig();
        WebClient.Builder lb = config.loadBalancedWebClientBuilder();

        assertNotNull(config.franchiseServiceWebClient("http://franchise.test/api/v1/franchise", "http://F/api/v1/franchise", lb, "t"));
        assertNotNull(config.franchiseServiceWebClient("", "http://F/api/v1/franchise", lb, "t"));
    }
}
