package com.rider.onboardingservice.service;

import com.rider.onboardingservice.integration.provisioning.ApplicationAccessProvisioningClient;
import com.rider.onboardingservice.integration.provisioning.ApplicationAccessProvisioningClient.ProvisionedUser;
import com.rider.onboardingservice.integration.provisioning.DriverProfileDetails;
import com.rider.onboardingservice.integration.provisioning.DuplicateAccountException;
import com.rider.onboardingservice.integration.provisioning.MatrimonyProfileClient;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
import com.rider.onboardingservice.integration.provisioning.ProvisioningException;
import com.rider.onboardingservice.integration.provisioning.UserProvisioningClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccountProvisioningServiceTest {
    private static final Map<String, Object> ANSWERS = Map.of(
            "fullName", "Asha Rao", "mobile", "+919876543210", "email", "asha@example.com");

    private UserProvisioningClient client;
    private ApplicationAccessProvisioningClient applicationAccess;
    private MatrimonyProfileClient matrimonyProfiles;
    private com.rider.onboardingservice.integration.franchise.FranchiseDriverClient franchises;
    private AccountProvisioningService service;

    @BeforeEach
    void setUp() {
        client = mock(UserProvisioningClient.class);
        applicationAccess = mock(ApplicationAccessProvisioningClient.class);
        matrimonyProfiles = mock(MatrimonyProfileClient.class);
        franchises = mock(com.rider.onboardingservice.integration.franchise.FranchiseDriverClient.class);
        service = new AccountProvisioningService(client, applicationAccess, matrimonyProfiles, franchises);
    }

    @Test
    void matrimonyMemberReusesOrCreatesTheAccountAndIsGrantedTheApplication() {
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ProvisionedUser("u-1", false));

        String userId = service.provision("MATRIMONY_MEMBER", ANSWERS);

        assertEquals("u-1", userId);
        // no organization known: none is sent, UAM keeps its default
        verify(applicationAccess).provisionUser("Asha Rao", "+919876543210", "asha@example.com", "CUSTOMER", "PASUPU_KUMKUMA_MATRIMONY_APP", null);
        verify(client, never()).registerUamUser(any(), any(), any(), any());
        verify(client, never()).createCustomerProfile(any(), any(), any(), any(), any());
        verify(matrimonyProfiles).createProfile("u-1", ANSWERS);
    }

    // ---- a person who already has an account (a second submission, or onboarded before) ----

    private static final Map<String, Object> DRIVER_ANSWERS = Map.of("fullName", "Ravi Kumar", "mobile", "+917396322497",
            "email", "ravi@example.com", "vehicleType", "AUTO", "vehicleRegistrationNumber", "AP09X1234");

    private void uamRefusesAsDuplicate() {
        when(client.registerUamUser(any(), any(), any(), any()))
                .thenThrow(new DuplicateAccountException("Rider_UAM registration rejected: An account with this phone number already exists."));
    }

    @Test
    void aDriverWhoSubmittedTwiceReusesTheirOwnAccountWhenPhoneEmailRoleAndStateAllMatch() {
        uamRefusesAsDuplicate();
        when(client.lookupUamAccount("+917396322497", "ravi@example.com")).thenReturn(java.util.Optional.of(
                new UserProvisioningClient.UamAccount("u-7", true, true, true, java.util.List.of("DRIVER"))));

        String userId = service.provision("DRIVER", DRIVER_ANSWERS);

        assertEquals("u-7", userId);
        verify(client).createDriverProfile("u-7", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234", DriverProfileDetails.NONE, null);
    }

    @Test
    void aDriversDateOfBirthAndBankDetailsReachTheProfile() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-9");
        Map<String, Object> answers = new java.util.HashMap<>(DRIVER_ANSWERS);
        answers.put("dateOfBirth", " 1990-05-17 ");
        answers.put("accountHolderName", "Ravi Kumar");
        answers.put("accountNumber", "123456789012");
        answers.put("ifscCode", "hdfc0001234");
        answers.put("bankName", "HDFC Bank");

        service.provision("DRIVER", answers);

        verify(client).createDriverProfile("u-9", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234",
                new DriverProfileDetails("1990-05-17",
                        new DriverProfileDetails.PayoutAccount("Ravi Kumar", "123456789012", "HDFC0001234", "HDFC Bank")), null);
    }

    @Test
    void anIncompleteBankAnswerSendsNoPayoutAccountAndABlankBankNameIsLeftOut() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-9");
        Map<String, Object> partial = new java.util.HashMap<>(DRIVER_ANSWERS);
        partial.put("accountHolderName", "Ravi Kumar");
        partial.put("accountNumber", "123456789012");
        partial.put("dateOfBirth", "");

        service.provision("DRIVER", partial);
        verify(client).createDriverProfile("u-9", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234",
                DriverProfileDetails.NONE, null);

        partial.put("ifscCode", "HDFC0001234");
        partial.put("bankName", " ");
        service.provision("DRIVER", partial, "u-9");
        verify(client).createDriverProfile("u-9", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234",
                new DriverProfileDetails(null,
                        new DriverProfileDetails.PayoutAccount("Ravi Kumar", "123456789012", "HDFC0001234", null)), null);
    }

    @Test
    void anAccountThatMatchesOnlyThePhoneIsNeverReusedAndNoProfileIsCreated() {
        uamRefusesAsDuplicate();
        when(client.lookupUamAccount(any(), any())).thenReturn(java.util.Optional.of(
                new UserProvisioningClient.UamAccount("u-7", true, false, true, java.util.List.of("DRIVER"))));

        ProvisioningException refused = org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class,
                () -> service.provision("DRIVER", DRIVER_ANSWERS));

        org.junit.jupiter.api.Assertions.assertTrue(refused.getMessage().contains("already exists"));
        org.junit.jupiter.api.Assertions.assertTrue(refused.getMessage().contains("Access management"));
        verify(client, never()).createDriverProfile(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void anInactiveAccountOrOneWithoutTheRequestedRoleOrNoAnswerFromUamIsNotReused() {
        uamRefusesAsDuplicate();
        for (java.util.Optional<UserProvisioningClient.UamAccount> answer : java.util.List.of(
                java.util.Optional.of(new UserProvisioningClient.UamAccount("u-7", true, true, false, java.util.List.of("DRIVER"))),
                java.util.Optional.of(new UserProvisioningClient.UamAccount("u-7", true, true, true, java.util.List.of("CUSTOMER"))),
                java.util.Optional.<UserProvisioningClient.UamAccount>empty())) {
            when(client.lookupUamAccount(any(), any())).thenReturn(answer);

            org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class, () -> service.provision("DRIVER", DRIVER_ANSWERS));
        }
        verify(client, never()).createDriverProfile(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void aRefusalThatIsNotADuplicateIsNotLookedUpAtAll() {
        when(client.registerUamUser(any(), any(), any(), any())).thenThrow(new ProvisioningException("Rider_UAM registration rejected: invalid email"));

        org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class, () -> service.provision("DRIVER", DRIVER_ANSWERS));

        verify(client, never()).lookupUamAccount(any(), any());
    }

    @Test
    void aNewPersonStillRegistersNormallyWithoutAnyLookUp() {
        when(client.registerUamUser("Ravi Kumar", "+917396322497", "ravi@example.com", "DRIVER")).thenReturn("u-new");

        assertEquals("u-new", service.provision("DRIVER", DRIVER_ANSWERS));

        verify(client, never()).lookupUamAccount(any(), any());
        verify(client).createDriverProfile("u-new", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234", DriverProfileDetails.NONE, null);
    }

    private IssuedCredentials provisionWithTemporaryPassword(com.rider.onboardingservice.config.SelfRegistrationProperties properties) {
        IssuedCredentials issued = new IssuedCredentials();
        org.springframework.test.util.ReflectionTestUtils.setField(service, "issuedCredentials", issued);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "selfRegistration", new SelfRegistrationGate(properties,
                mock(com.rider.onboardingservice.integration.provisioning.SelfRegisterVerificationClient.class), java.time.Clock.systemUTC()));
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ProvisionedUser("u-9", true, "Temp#Pass123"));
        service.provision("MATRIMONY_MEMBER", ANSWERS);
        return issued;
    }

    @Test
    void aNewMembersTemporaryPasswordIsNeverHeldForTheMessageUnlessTheLegacySwitchIsOn() {
        assertEquals(java.util.Optional.empty(), provisionWithTemporaryPassword(
                com.rider.onboardingservice.config.SelfRegistrationProperties.defaults()).take("u-9"));
        assertEquals("Temp#Pass123", provisionWithTemporaryPassword(
                new com.rider.onboardingservice.config.SelfRegistrationProperties(true, true, false, true, 10, true, 18)).take("u-9").orElseThrow().temporaryPassword());
    }

    @Test
    void theSubmissionsOrganizationIsPassedToUamForAnApplicationMember() {
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ProvisionedUser("u-1", true));

        String userId = service.provision("MATRIMONY_MEMBER", ANSWERS, null, "org-a");

        assertEquals("u-1", userId);
        verify(applicationAccess).provisionUser("Asha Rao", "+919876543210", "asha@example.com", "CUSTOMER",
                "PASUPU_KUMKUMA_MATRIMONY_APP", "org-a");
        verify(matrimonyProfiles).createProfile("u-1", ANSWERS);
    }

    @Test
    void aUamRefusalOfTheOrganizationFailsProvisioningWithNoProfileCreated() {
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), eq("org-x")))
                .thenThrow(new ProvisioningException("Rider_UAM rejected the account: Organization org-x is SUSPENDED"));

        org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class,
                () -> service.provision("MATRIMONY_MEMBER", ANSWERS, null, "org-x"));
        verifyNoInteractions(matrimonyProfiles);
    }

    @Test
    void legacyCustomerRegistrationIgnoresTheOrganizationBecauseUamRegistrationHasNone() {
        when(client.registerUamUser("Asha Rao", "+919876543210", "asha@example.com", "CUSTOMER")).thenReturn("u-2");

        assertEquals("u-2", service.provision("CUSTOMER", ANSWERS, null, "org-a"));
        verifyNoInteractions(applicationAccess);
    }

    @Test
    void aRetryAfterAProfileFailureOnlyCreatesTheMissingProfile() {
        String userId = service.provision("MATRIMONY_MEMBER", ANSWERS, "u-7");

        assertEquals("u-7", userId);
        verifyNoInteractions(applicationAccess);
        verify(matrimonyProfiles).createProfile("u-7", ANSWERS);
    }

    @Test
    void customerAndDriverTypesStillRegisterANewUamAccountAsBefore() {
        when(client.registerUamUser("Asha Rao", "+919876543210", "asha@example.com", "CUSTOMER")).thenReturn("u-2");

        String userId = service.provision("CUSTOMER", ANSWERS);

        assertEquals("u-2", userId);
        verify(client).createCustomerProfile(eq("u-2"), eq("Asha Rao"), eq("+919876543210"), eq("asha@example.com"), any());
        verifyNoInteractions(applicationAccess, matrimonyProfiles);
    }

    @Test
    void mobileIsSentDownstreamInE164ForAnyCountry() {
        assertEquals("+919876543210", AccountProvisioningService.toE164("+91 98765 43210"));
        assertEquals("+919876543210", AccountProvisioningService.toE164("9876543210"));
        assertEquals("+919876543210", AccountProvisioningService.toE164("09876543210"));
        assertEquals("+14155552671", AccountProvisioningService.toE164("+1 415 555 2671"));
        assertEquals("+971501234567", AccountProvisioningService.toE164("+971501234567"));
    }

    @Test
    void anInvalidMobileIsRejectedWithAClearMessage() {
        org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class,
                () -> AccountProvisioningService.toE164("not a number"));
        org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class,
                () -> AccountProvisioningService.toE164("12345"));
    }

    // ---- driver: role path, then the rider application in the submission's organization, then the franchise ----

    @Test
    void aDriverIsRegisteredOnTheRolePathThenGrantedTheRiderAppInTheOrganization() {
        when(client.registerUamUser("Ravi Kumar", "+917396322497", "ravi@example.com", "DRIVER")).thenReturn("u-d");
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ProvisionedUser("u-d", false));

        assertEquals("u-d", service.provision("DRIVER", DRIVER_ANSWERS, null, "org-a"));

        // never the CUSTOMER application-member path
        verify(applicationAccess).provisionUser("Ravi Kumar", "+917396322497", "ravi@example.com", "DRIVER", "BESTRIDE_RIDER_APP", "org-a");
        verify(client).createDriverProfile("u-d", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234",
                DriverProfileDetails.NONE, "org-a");
        verifyNoInteractions(franchises, matrimonyProfiles);
    }

    @Test
    void aDriverWithNoOrganizationIsStillGrantedTheAppAndUamUsesItsDefault() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-d");

        service.provision("DRIVER", DRIVER_ANSWERS);

        verify(applicationAccess).provisionUser("Ravi Kumar", "+917396322497", "ravi@example.com", "DRIVER", "BESTRIDE_RIDER_APP", null);
        verify(client).createDriverProfile("u-d", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234",
                DriverProfileDetails.NONE, null);
    }

    @Test
    void aDriverRetryRepeatsTheGrantAndTheMembershipButNeverRegistersAgain() {
        service.provision("DRIVER", DRIVER_ANSWERS, "u-old", "org-a", "f-1");

        verify(client, never()).registerUamUser(any(), any(), any(), any());
        verify(applicationAccess).provisionUser("Ravi Kumar", "+917396322497", "ravi@example.com", "DRIVER", "BESTRIDE_RIDER_APP", "org-a");
        verify(franchises).addDriverMembership("org-a", "u-old", "f-1", "Ravi Kumar", "+917396322497", "ravi@example.com");
    }

    @Test
    void aFailedGrantKeepsTheAccountSoTheRetryOnlyRedoesTheMissingSteps() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-d");
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenThrow(new ProvisioningException("Rider_UAM rejected the account: Organization org-x is SUSPENDED"));

        ProfileCreationException e = org.junit.jupiter.api.Assertions.assertThrows(ProfileCreationException.class,
                () -> service.provision("DRIVER", DRIVER_ANSWERS, null, "org-x", "f-1"));

        assertEquals("u-d", e.getUserId());
        org.junit.jupiter.api.Assertions.assertTrue(e.getMessage().contains("SUSPENDED"));
        verify(client, never()).createDriverProfile(any(), any(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(franchises);
    }

    @Test
    void aGrantThatUamMatchedToAnotherAccountIsRefused() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-d");
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ProvisionedUser("someone-else", false));

        ProfileCreationException e = org.junit.jupiter.api.Assertions.assertThrows(ProfileCreationException.class,
                () -> service.provision("DRIVER", DRIVER_ANSWERS, null, "org-a"));

        assertEquals("u-d", e.getUserId());
        assertEquals(OnboardingConstants.MSG_APPLICATION_GRANT_OTHER_ACCOUNT, e.getMessage());
    }

    @Test
    void aDriverWithAFranchiseJoinsItAfterTheDispatchProfile() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-d");

        service.provision("DRIVER", DRIVER_ANSWERS, null, " org-a ", " f-1 ");

        var order = org.mockito.Mockito.inOrder(applicationAccess, client, franchises);
        order.verify(applicationAccess).provisionUser(any(), any(), any(), eq("DRIVER"), eq("BESTRIDE_RIDER_APP"), any());
        order.verify(client).createDriverProfile(eq("u-d"), any(), any(), any(), any(), any(), any(), eq(" org-a "));
        order.verify(franchises).addDriverMembership("org-a", "u-d", "f-1", "Ravi Kumar", "+917396322497", "ravi@example.com");
    }

    @Test
    void aMembershipFailureFailsTheApprovalWithTheUserId() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-d");
        when(franchises.addDriverMembership(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ProfileCreationException("u-d", "already in another franchise"));

        ProfileCreationException e = org.junit.jupiter.api.Assertions.assertThrows(ProfileCreationException.class,
                () -> service.provision("DRIVER", DRIVER_ANSWERS, null, "org-a", "f-1"));

        assertEquals("u-d", e.getUserId());
    }

    @Test
    void aFranchiseWithoutAnOrganizationIsNeverSentToFranchise() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-d");

        ProfileCreationException e = org.junit.jupiter.api.Assertions.assertThrows(ProfileCreationException.class,
                () -> service.provision("DRIVER", DRIVER_ANSWERS, null, null, "f-1"));

        assertEquals("u-d", e.getUserId());
        assertEquals(com.rider.onboardingservice.integration.franchise.FranchiseClientConstants.MSG_MEMBERSHIP_NO_ORGANIZATION, e.getMessage());
        verifyNoInteractions(franchises);
    }

    @Test
    void aFranchiseOnAnotherTypeIsIgnoredAndAMatrimonyMemberIsUnchanged() {
        when(applicationAccess.provisionUser(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new ProvisionedUser("u-1", false));

        service.provision("MATRIMONY_MEMBER", ANSWERS, null, "org-a", "f-1");

        verify(applicationAccess, org.mockito.Mockito.times(1)).provisionUser(any(), any(), any(), any(), any(), any());
        verify(applicationAccess).provisionUser("Asha Rao", "+919876543210", "asha@example.com", "CUSTOMER", "PASUPU_KUMKUMA_MATRIMONY_APP", "org-a");
        verifyNoInteractions(franchises);
    }

    @Test
    void aDriversUpiIdTravelsInsideThePayoutAccountLowerCased() {
        when(client.registerUamUser(any(), any(), any(), any())).thenReturn("u-9");
        Map<String, Object> answers = new java.util.HashMap<>(DRIVER_ANSWERS);
        answers.put("accountHolderName", "Ravi Kumar");
        answers.put("accountNumber", "123456789012");
        answers.put("ifscCode", "HDFC0001234");
        answers.put("upiId", " Ravi.K@OkHdfc ");

        service.provision("DRIVER", answers);

        verify(client).createDriverProfile("u-9", "Ravi Kumar", "+917396322497", "ravi@example.com", "AUTO", "AP09X1234",
                new DriverProfileDetails(null,
                        new DriverProfileDetails.PayoutAccount("Ravi Kumar", "123456789012", "HDFC0001234", null, "ravi.k@okhdfc")), null);
    }

    @Test
    void agentAssistedTypeIsNeverProvisioned() {
        org.junit.jupiter.api.Assertions.assertThrows(ProvisioningException.class,
                () -> service.provision("MATRIMONY_AGENT_MEMBER", Map.of("mobile", "9876543210", "email", "a@b.com")));
        verifyNoInteractions(client, applicationAccess, matrimonyProfiles);
    }
}
