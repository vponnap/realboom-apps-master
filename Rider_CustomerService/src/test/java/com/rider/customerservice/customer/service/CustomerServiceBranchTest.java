package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.client.dto.DmsDocumentResponse;
import com.rider.customerservice.customer.dto.CreateCustomerRequest;
import com.rider.customerservice.customer.dto.CustomerProfileResponse;
import com.rider.customerservice.customer.dto.DeleteAccountRequest;
import com.rider.customerservice.customer.dto.EmergencyContactLookupResponse;
import com.rider.customerservice.customer.dto.EmergencyContactRequest;
import com.rider.customerservice.customer.dto.PrivacyPreferencesRequest;
import com.rider.customerservice.customer.dto.ProfileImageResponse;
import com.rider.customerservice.customer.dto.SavedPlace;
import com.rider.customerservice.customer.dto.SearchHistoryItemResponse;
import com.rider.customerservice.customer.dto.UpdateCustomerProfileRequest;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.entity.EmergencyContactEmbeddable;
import com.rider.customerservice.customer.entity.SearchHistoryEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.security.AuthPrincipal;
import com.rider.customerservice.shared.exception.AccountDeletionBlockedException;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Branch-level behaviour of {@link CustomerService}: profile CRUD, auto-provisioning, uploads, saved places, tokens. */
class CustomerServiceBranchTest {

    private static final String ID = "cust-1";
    private static final String AUTH = "Bearer t";

    private CustomerRepository repo;
    private SearchHistoryRepository history;
    private DmsServiceClient dms;
    private RideServiceClient ride;
    private WalletServiceClient wallet;
    private UamServiceClient uam;
    private TrustedContactAlertRepository alerts;
    private DriverRatingFeedbackRepository ratings;
    private SupportTicketRepository tickets;
    private CustomerService service;

    @BeforeEach
    void setUp() {
        repo = mock(CustomerRepository.class);
        history = mock(SearchHistoryRepository.class);
        dms = mock(DmsServiceClient.class);
        ride = mock(RideServiceClient.class);
        wallet = mock(WalletServiceClient.class);
        uam = mock(UamServiceClient.class);
        alerts = mock(TrustedContactAlertRepository.class);
        ratings = mock(DriverRatingFeedbackRepository.class);
        tickets = mock(SupportTicketRepository.class);
        service = new CustomerService(repo, history, new ObjectMapper(), dms, ride, wallet, uam, alerts, ratings, tickets, new org.springframework.transaction.support.TransactionTemplate(org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)), org.mockito.Mockito.mock(com.rider.customerservice.client.FranchiseServiceClient.class));
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private CustomerEntity existing() {
        CustomerEntity c = CustomerEntity.builder().id(ID).name("Asha").phoneNumber("+919876543210").tenantId("org-a").build();
        when(repo.findById(ID)).thenReturn(Optional.of(c));
        return c;
    }

    private void signInAsTenant(String tenant) {
        AuthPrincipal principal = new AuthPrincipal("u1", "CUSTOMER", tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    // ---- createCustomer ----

    @Test
    void createCustomer_duplicateId_isRejected() {
        when(repo.existsById(ID)).thenReturn(true);
        assertThrows(CustomerServiceException.class,
                () -> service.createCustomer(new CreateCustomerRequest(ID, "A", "9876543210", null, null)));
        verify(repo, never()).save(any());
    }

    @Test
    void createCustomer_phoneAlreadyHeldInOrganization_isRejected() {
        when(repo.existsByPhoneNumberInOrganization(anyString(), any())).thenReturn(true);
        CustomerServiceException ex = assertThrows(CustomerServiceException.class,
                () -> service.createCustomer(new CreateCustomerRequest(ID, "A", "9876543210", null, null)));
        assertTrue(ex.getMessage().contains("already registered"));
    }

    @Test
    void createCustomer_stampsTenantAndCanonicalPhone() {
        signInAsTenant("org-a");
        CustomerProfileResponse r = service.createCustomer(new CreateCustomerRequest(ID, "Asha", "9876543210", "a@b.c", "Pune"));
        ArgumentCaptor<CustomerEntity> cap = ArgumentCaptor.forClass(CustomerEntity.class);
        verify(repo).save(cap.capture());
        assertEquals("org-a", cap.getValue().getTenantId());
        assertEquals("+919876543210", cap.getValue().getPhoneNumber());
        assertEquals("Pune", r.city());
        assertEquals("READY_TO_RIDE", r.onboardingStatus());
    }

    @Test
    void createCustomer_blankPhone_skipsUniquenessCheck() {
        service.createCustomer(new CreateCustomerRequest(ID, "Asha", " ", null, null));
        verify(repo, never()).existsByPhoneNumberInOrganization(anyString(), any());
    }

    // ---- getProfile / auto-provision ----

    @Test
    void getProfile_unknownCustomer_throwsNotFound() {
        when(repo.findById(ID)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.getProfile(ID));
    }

    @Test
    void getProfile_rowOfAnotherOrganization_isNotRecreated() {
        when(repo.findById(ID)).thenReturn(Optional.empty());
        when(repo.existsById(ID)).thenReturn(true);
        assertThrows(NotFoundException.class, () -> service.getProfile(ID, AUTH, null));
        verify(repo, never()).save(any());
        verify(uam, never()).fetchMyAccount(any());
    }

    @Test
    void getProfile_noDetailsAnywhere_throwsNotFound() {
        when(repo.findById(ID)).thenReturn(Optional.empty());
        when(uam.fetchMyAccount(AUTH)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.getProfile(ID, AUTH, null));
        assertThrows(NotFoundException.class,
                () -> service.getProfile(ID, AUTH, new UamServiceClient.UamAccount(" ", null, "")));
    }

    @Test
    void getProfile_usesTokenDetailsWhenUamUnavailable() {
        when(repo.findById(ID)).thenReturn(Optional.empty());
        when(uam.fetchMyAccount(AUTH)).thenReturn(Optional.empty());
        CustomerProfileResponse r = service.getProfile(ID, AUTH, new UamServiceClient.UamAccount("Tok", "t@x.io", "9876543210"));
        assertEquals("Tok", r.name());
        assertEquals("t@x.io", r.email());
        assertEquals("+919876543210", r.phoneNumber());
    }

    @Test
    void getProfile_uamBlankNameFallsBackToToken() {
        when(repo.findById(ID)).thenReturn(Optional.empty());
        when(uam.fetchMyAccount(AUTH)).thenReturn(Optional.of(new UamServiceClient.UamAccount("", "u@x.io", null)));
        CustomerProfileResponse r = service.getProfile(ID, AUTH, new UamServiceClient.UamAccount("Tok", null, null));
        assertEquals("Tok", r.name());
        assertEquals("u@x.io", r.email());
        assertEquals("", r.phoneNumber());
    }

    @Test
    void getProfile_phoneHeldByAnotherProfile_createsWithoutPhone() {
        when(repo.findById(ID)).thenReturn(Optional.empty());
        when(uam.fetchMyAccount(AUTH)).thenReturn(Optional.of(new UamServiceClient.UamAccount("N", null, "9876543210")));
        when(repo.existsByPhoneNumberInOrganization(anyString(), any())).thenReturn(true);
        CustomerProfileResponse r = service.getProfile(ID, AUTH, null);
        assertEquals("", r.phoneNumber());
        ArgumentCaptor<CustomerEntity> cap = ArgumentCaptor.forClass(CustomerEntity.class);
        verify(repo).save(cap.capture());
        assertNull(cap.getValue().getPhoneNumber());
    }

    @Test
    void getProfile_concurrentCreateReturnsTheWinnersRow() {
        CustomerEntity winner = CustomerEntity.builder().id(ID).name("Winner").build();
        when(repo.findById(ID)).thenReturn(Optional.empty(), Optional.of(winner));
        when(uam.fetchMyAccount(AUTH)).thenReturn(Optional.of(new UamServiceClient.UamAccount("N", null, null)));
        when(repo.save(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertEquals("Winner", service.getProfile(ID, AUTH, null).name());
    }

    @Test
    void getProfile_phoneRaceRetriesWithoutPhone() {
        when(repo.findById(ID)).thenReturn(Optional.empty(), Optional.empty());
        when(uam.fetchMyAccount(AUTH)).thenReturn(Optional.of(new UamServiceClient.UamAccount("N", null, "9876543210")));
        when(repo.save(any())).thenThrow(new DataIntegrityViolationException("dup")).thenAnswer(i -> i.getArgument(0));
        CustomerProfileResponse r = service.getProfile(ID, AUTH, null);
        assertEquals("", r.phoneNumber());
        verify(repo, times(2)).save(any());
    }

    // ---- updateProfile ----

    @Test
    void updateProfile_appliesOnlyProvidedFields() {
        CustomerEntity c = existing();
        c.setCity("Old");
        CustomerProfileResponse r = service.updateProfile(ID, new UpdateCustomerProfileRequest(
                "New", "n@x.io", null, null, "UPI", false, List.of("Quiet"), "9123456780", "F", "1990-01-01"));
        assertEquals("New", c.getName());
        assertEquals("Old", c.getCity());
        assertEquals("UPI", r.preferredPaymentMethod());
        assertFalse(r.notificationsEnabled());
        assertEquals(List.of("Quiet"), r.ridePreferences());
        assertEquals("+919123456780", c.getAlternatePhone());
        assertEquals("F", r.gender());
        assertEquals("1990-01-01", r.dateOfBirth());
        verify(repo).save(c);
    }

    @Test
    void updateProfile_sameNumberInOtherFormat_skipsUniquenessCheck() {
        CustomerEntity c = existing();
        service.updateProfile(ID, new UpdateCustomerProfileRequest(null, null, "Pune", "9876543210", null, null, null, null, null, null));
        verify(repo, never()).existsByPhoneNumberInOrganization(anyString(), any());
        assertEquals("+919876543210", c.getPhoneNumber());
    }

    @Test
    void updateProfile_identicalNumber_skipsUniquenessCheck() {
        existing();
        service.updateProfile(ID, new UpdateCustomerProfileRequest(null, null, null, "+919876543210", null, null, null, null, null, null));
        verify(repo, never()).existsByPhoneNumberInOrganization(anyString(), any());
    }

    @Test
    void updateProfile_newNumberHeldInSameOrganization_isRejected() {
        CustomerEntity c = existing();
        when(repo.existsByPhoneNumberInOrganization(anyString(), org.mockito.ArgumentMatchers.eq("org-a"))).thenReturn(true);
        assertThrows(CustomerServiceException.class, () -> service.updateProfile(ID,
                new UpdateCustomerProfileRequest(null, null, null, "9123456780", null, null, null, null, null, null)));
        assertEquals("+919876543210", c.getPhoneNumber());
        verify(repo, never()).save(any());
    }

    @Test
    void updateProfile_newFreeNumber_isStoredCanonical() {
        CustomerEntity c = existing();
        service.updateProfile(ID, new UpdateCustomerProfileRequest(null, null, null, "9123456780", null, null, null, null, null, null));
        assertEquals("+919123456780", c.getPhoneNumber());
    }

    // ---- emergency contact / privacy ----

    @Test
    void updateEmergencyContact_createsThenMergesInPlace() {
        CustomerEntity c = existing();
        service.updateEmergencyContact(ID, new EmergencyContactRequest("Mom", "9123456780", false, false));
        assertEquals("Mom", c.getEmergencyContact().getName());
        assertEquals("+919123456780", c.getEmergencyContact().getPhone());

        CustomerProfileResponse r = service.updateEmergencyContact(ID, new EmergencyContactRequest(null, null, null, true));
        assertEquals("Mom", r.emergencyContactName());
        assertEquals("+919123456780", r.emergencyContactPhone());
        assertFalse(r.notifyOnRideStart());
        assertTrue(r.notifyOnRideEnd());
    }

    @Test
    void updatePrivacyPreferences_partialUpdate() {
        CustomerEntity c = existing();
        CustomerProfileResponse r = service.updatePrivacyPreferences(ID, new PrivacyPreferencesRequest(false, false, true, false));
        assertFalse(r.loginAlerts());
        assertFalse(r.personalizedOffers());
        assertTrue(r.usageAnalytics());
        assertFalse(r.locationHistory());

        service.updatePrivacyPreferences(ID, new PrivacyPreferencesRequest(null, null, null, null));
        assertTrue(c.getUsageAnalytics());
    }

    @Test
    void toProfile_defaultsWhenNothingStored() {
        existing();
        CustomerProfileResponse r = service.getProfile(ID);
        assertTrue(r.notifyOnRideStart());
        assertTrue(r.notifyOnRideEnd());
        assertTrue(r.notificationsEnabled());
        assertTrue(r.loginAlerts());
        assertTrue(r.personalizedOffers());
        assertFalse(r.usageAnalytics());
        assertTrue(r.locationHistory());
        assertEquals("Cash", r.preferredPaymentMethod());
        assertEquals(List.of("AC cab", "Driver calls on arrival"), r.ridePreferences());
        assertEquals("READY_TO_RIDE", r.onboardingStatus());
    }

    @Test
    void toProfile_emergencyContactWithNullFields_usesDefaults() {
        CustomerEntity c = existing();
        c.setEmergencyContact(new EmergencyContactEmbeddable());
        c.setOnboardingStatus("PENDING");
        CustomerProfileResponse r = service.getProfile(ID);
        assertEquals("", r.emergencyContactName());
        assertEquals("", r.emergencyContactPhone());
        assertTrue(r.notifyOnRideStart());
        assertEquals("PENDING", r.onboardingStatus());
    }

    // ---- delete account ----

    @Test
    void deleteAccount_wrongPhone_isRejectedBeforeAnyRemoteCall() {
        existing();
        assertThrows(CustomerServiceException.class,
                () -> service.deleteAccount(ID, new DeleteAccountRequest("9000000000", null)));
        verify(ride, never()).hasActiveRide(anyString());
    }

    @Test
    void deleteAccount_rideLookupFails_failsClosed() {
        existing();
        when(ride.hasActiveRide(ID)).thenThrow(new IllegalStateException("down"));
        assertThrows(AccountDeletionBlockedException.class,
                () -> service.deleteAccount(ID, new DeleteAccountRequest("9876543210", null)));
        verify(repo, never()).delete(any());
    }

    @Test
    void deleteAccount_walletLookupFails_failsClosed() {
        existing();
        when(wallet.getBalance(ID)).thenThrow(new IllegalStateException("down"));
        assertThrows(AccountDeletionBlockedException.class,
                () -> service.deleteAccount(ID, new DeleteAccountRequest("9876543210", null)));
        verify(repo, never()).delete(any());
    }

    @Test
    void deleteAccount_success_cascadesAcrossOwnedTables() {
        CustomerEntity c = existing();
        when(wallet.getBalance(ID)).thenReturn(BigDecimal.ZERO);
        service.deleteAccount(ID, new DeleteAccountRequest("+919876543210", "x"));
        verify(history).deleteByUserId(ID);
        verify(alerts).deleteByCustomerId(ID);
        verify(tickets).deleteByUserId(ID);
        verify(ratings).deleteByCustomerId(ID);
        verify(repo).delete(c);
    }

    // ---- profile image ----

    private static DmsDocumentResponse doc(String id, Instant at) {
        return new DmsDocumentResponse(id, "PROFILE", ID, "me.png", "s.png", "http://u/" + id, "LOCAL", null, null,
                "image/png", 10L, "CLEAN", "CLEAN", null, null, false, at);
    }

    @Test
    void uploadProfileImage_rejectsMissingEmptyOversizedAndWrongTypeFiles() {
        existing();
        assertThrows(CustomerServiceException.class, () -> service.uploadProfileImage(ID, null));
        assertThrows(CustomerServiceException.class,
                () -> service.uploadProfileImage(ID, new MockMultipartFile("f", "a.png", "image/png", new byte[0])));
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        assertThrows(CustomerServiceException.class,
                () -> service.uploadProfileImage(ID, new MockMultipartFile("f", "a.png", "image/png", big)));
        CustomerServiceException noType = assertThrows(CustomerServiceException.class,
                () -> service.uploadProfileImage(ID, new MockMultipartFile("f", "a.png", null, new byte[]{1})));
        assertFalse(noType.getMessage().contains("'"));
        CustomerServiceException gif = assertThrows(CustomerServiceException.class,
                () -> service.uploadProfileImage(ID, new MockMultipartFile("f", "a.gif", "image/gif", new byte[]{1})));
        assertTrue(gif.getMessage().contains("'image/gif'"));
        verify(dms, never()).uploadProfilePhoto(anyString(), any());
    }

    @Test
    void uploadProfileImage_cachesDmsReference() {
        CustomerEntity c = existing();
        MockMultipartFile file = new MockMultipartFile("f", "a.png", "image/png", new byte[]{1, 2});
        when(dms.uploadProfilePhoto(ID, file)).thenReturn(doc("d1", Instant.EPOCH));
        ProfileImageResponse r = service.uploadProfileImage(ID, file);
        assertEquals("d1", r.documentId());
        assertEquals("d1", c.getProfileImageMetadataId());
        assertEquals("http://u/d1", c.getProfilePhotoUrl());
        verify(repo).save(c);
    }

    @Test
    void getProfileImage_returnsNewestOrNotFound() {
        existing();
        when(dms.listProfilePhotos(ID)).thenReturn(List.of(doc("old", Instant.EPOCH), doc("new", Instant.EPOCH.plusSeconds(5))));
        assertEquals("new", service.getProfileImage(ID).documentId());
        when(dms.listProfilePhotos(ID)).thenReturn(List.of());
        assertThrows(NotFoundException.class, () -> service.getProfileImage(ID));
    }

    // ---- saved places ----

    @Test
    void savedPlaces_roundTripWithDedupeByLabel() {
        CustomerEntity c = existing();
        List<Map<String, String>> saved = service.putSavedPlaces(ID, List.of(
                new SavedPlace("Home", "A", null, null, null),
                new SavedPlace("home", "B", "lm", "1.0", "2.0")));
        assertEquals(1, saved.size());
        assertEquals("B", saved.get(0).get("address"));
        assertEquals("lm", saved.get(0).get("landmark"));
        assertEquals(1, service.getSavedPlaces(ID).size());
        assertEquals("B", service.getSavedPlaces(ID).get(0).get("address"));
        verify(repo).save(c);
    }

    @Test
    void putSavedPlaces_nullListClearsAndEmptyFieldsAreRejected() {
        CustomerEntity c = existing();
        assertTrue(service.putSavedPlaces(ID, null).isEmpty());
        assertEquals("[]", c.getSavedPlacesJson());
        for (SavedPlace bad : List.of(new SavedPlace(null, "a", null, null, null), new SavedPlace(" ", "a", null, null, null),
                new SavedPlace("l", null, null, null, null), new SavedPlace("l", " ", null, null, null))) {
            assertThrows(CustomerServiceException.class, () -> service.putSavedPlaces(ID, List.of(bad)));
        }
    }

    @Test
    void getSavedPlaces_corruptJsonYieldsEmptyList() {
        CustomerEntity c = existing();
        c.setSavedPlacesJson("{not json");
        assertTrue(service.getSavedPlaces(ID).isEmpty());
        c.setSavedPlacesJson("  ");
        assertTrue(service.getSavedPlaces(ID).isEmpty());
    }

    @Test
    void putSavedPlaces_serializationFailureIsReported() throws Exception {
        ObjectMapper failing = mock(ObjectMapper.class);
        when(failing.writeValueAsString(any())).thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("x") { });
        CustomerService s = new CustomerService(repo, history, failing, dms, ride, wallet, uam, alerts, ratings, tickets, new org.springframework.transaction.support.TransactionTemplate(org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)), org.mockito.Mockito.mock(com.rider.customerservice.client.FranchiseServiceClient.class));
        existing();
        assertThrows(CustomerServiceException.class, () -> s.putSavedPlaces(ID, List.of()));
    }

    // ---- search history ----

    @Test
    void addSearchHistory_validatesLabelAndReplacesPreviousEntry() {
        existing();
        assertThrows(CustomerServiceException.class, () -> service.addSearchHistory(ID, null));
        assertThrows(CustomerServiceException.class, () -> service.addSearchHistory(ID, " "));
        service.addSearchHistory(ID, "Airport");
        verify(history).deleteByUserIdAndSearchItem(ID, "Airport");
        ArgumentCaptor<SearchHistoryEntity> cap = ArgumentCaptor.forClass(SearchHistoryEntity.class);
        verify(history).save(cap.capture());
        assertEquals("Airport", cap.getValue().getSearchItem());
        assertEquals(ID, cap.getValue().getUserId());
    }

    @Test
    void getSearchHistory_mapsTimestampsAndToleratesNull() {
        existing();
        LocalDateTime t = LocalDateTime.of(2026, 1, 2, 3, 4);
        when(history.findTop10ByUserIdOrderByCreatedAtDesc(ID)).thenReturn(List.of(
                SearchHistoryEntity.builder().searchItem("a").createdAt(t).build(),
                SearchHistoryEntity.builder().searchItem("b").build()));
        List<SearchHistoryItemResponse> out = service.getSearchHistory(ID);
        assertEquals(t.toString(), out.get(0).createdAt());
        assertNull(out.get(1).createdAt());
    }

    // ---- FCM tokens ----

    @Test
    void fcmTokens_addDedupeAndRemove() {
        CustomerEntity c = existing();
        service.addFcmToken(ID, "t1");
        service.addFcmToken(ID, "t1");
        service.addFcmToken(ID, "t2");
        assertEquals(List.of("t1", "t2"), c.getFcmTokens());
        service.removeFcmToken(ID, "t1");
        assertEquals(List.of("t2"), c.getFcmTokens());
    }

    @Test
    void removeFcmToken_withoutTokensDoesNotSave() {
        existing();
        service.removeFcmToken(ID, "t1");
        verify(repo, never()).save(any());
    }

    // ---- emergency contact lookup ----

    @Test
    void getEmergencyContact_branches() {
        CustomerEntity c = existing();
        assertThrows(NotFoundException.class, () -> service.getEmergencyContact(ID));
        EmergencyContactEmbeddable e = new EmergencyContactEmbeddable();
        c.setEmergencyContact(e);
        assertThrows(NotFoundException.class, () -> service.getEmergencyContact(ID));
        e.setPhone("+919123456780");
        EmergencyContactLookupResponse r = service.getEmergencyContact(ID);
        assertNull(r.name());
        e.setName("Mom");
        assertEquals("Mom", service.getEmergencyContact(ID).name());
    }

    @Test
    void addFcmToken_toListAlreadyHeld() {
        CustomerEntity c = existing();
        c.setFcmTokens(new ArrayList<>(List.of("a")));
        service.addFcmToken(ID, "b");
        assertEquals(List.of("a", "b"), c.getFcmTokens());
    }
}
