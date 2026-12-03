package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.FranchiseServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.dto.DmsDocumentResponse;
import com.rider.customerservice.customer.CustomerConstants;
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
import com.rider.customerservice.security.TenantAccess;
import com.rider.customerservice.customer.entity.EmergencyContactEmbeddable;
import com.rider.customerservice.customer.entity.SearchHistoryEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.AccountDeletionBlockedException;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Customer-profile domain logic. The field handling and validation rules here are ported
 * from Rider_BookingsAPI's customer/controller/CustomerController.java
 * (updateProfile/savePlace/search-history handlers) — see method javadocs for exactly
 * which behavior came from where. Adapted pieces:
 *   - identity comes from the {customerId} path variable (REST-resource style) instead of
 *     the monolith's OwnershipGuard.currentUserId()-from-JWT / request-body userId mix;
 *     ownership is still enforced by the controller via OwnershipGuard.requireSelf(...).
 *   - wallet_balance is dropped entirely (see CustomerEntity javadoc).
 *   - saved places are replaced wholesale via PUT rather than the monolith's
 *     POST-one/DELETE-one-by-label pair, per this service's required endpoint list.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final SearchHistoryRepository searchHistoryRepository;
    private final ObjectMapper objectMapper;
    private final DmsServiceClient dmsServiceClient;
    private final RideServiceClient rideServiceClient;
    private final WalletServiceClient walletServiceClient;
    private final UamServiceClient uamServiceClient;
    private final TrustedContactAlertRepository trustedContactAlertRepository;
    private final DriverRatingFeedbackRepository driverRatingFeedbackRepository;
    private final SupportTicketRepository supportTicketRepository;
    /** Short write transactions opened only after the remote calls of a use case have returned. */
    private final TransactionTemplate transactionTemplate;
    private final FranchiseServiceClient franchiseServiceClient;

    @Transactional
    public CustomerProfileResponse createCustomer(CreateCustomerRequest request) {
        if (customerRepository.existsById(request.customerId())) {
            throw new CustomerServiceException("Customer already exists: " + request.customerId());
        }
        assertPhoneFreeInOrganization(request.phoneNumber(), TenantAccess.stamp());
        LocalDateTime now = LocalDateTime.now();
        CustomerEntity customer = CustomerEntity.builder()
                .id(request.customerId())
                .name(request.name())
                .phoneNumber(CustomerPhones.canonical(request.phoneNumber()))
                .email(request.email())
                .city(request.city())
                .tenantId(TenantAccess.stamp())
                .onboardingStatus(CustomerConstants.DEFAULT_ONBOARDING_STATUS)
                .createdAt(now)
                .updatedAt(now)
                .build();
        customerRepository.save(customer);
        return toProfile(customer);
    }

    public CustomerProfileResponse getProfile(String customerId) {
        CustomerEntity customer = findOrThrow(customerId);
        return toProfile(customer);
    }

    /**
     * Same as {@link #getProfile(String)}, but a customer who has a Rider_UAM login and no profile
     * row yet -- the profile-creation step after account setup failed or never ran -- gets one
     * created on the spot instead of a 404 that leaves every profile screen unusable.
     *
     * The row is built from what the caller's own login already proves: the name/email in their
     * token ({@code tokenAccount}) and, when Rider_UAM can be reached with that same token, the
     * account's phone number and any fuller details. Only when neither source yields anything
     * does this fall back to the normal "not found".
     */
    public CustomerProfileResponse getProfile(String customerId, String authorizationHeader,
                                              UamServiceClient.UamAccount tokenAccount) {
        return customerRepository.findById(customerId)
                .map(this::toProfile)
                .orElseGet(() -> createFromAccount(customerId, authorizationHeader, tokenAccount));
    }

    private CustomerProfileResponse createFromAccount(String customerId, String authorizationHeader,
                                                      UamServiceClient.UamAccount tokenAccount) {
        if (customerRepository.existsById(customerId)) {
            // The profile exists but belongs to another organization (an in-scope row would have been found):
            // never create over it, and do not reveal that it exists.
            throw new NotFoundException("Customer not found: " + customerId);
        }
        UamServiceClient.UamAccount uam = uamServiceClient.fetchMyAccount(authorizationHeader).orElse(null);
        String name = firstNonBlank(uam != null ? uam.name() : null, tokenAccount != null ? tokenAccount.name() : null);
        String email = firstNonBlank(uam != null ? uam.email() : null, tokenAccount != null ? tokenAccount.email() : null);
        String phone = firstNonBlank(uam != null ? uam.phoneNumber() : null, tokenAccount != null ? tokenAccount.phoneNumber() : null);
        if (name == null && email == null && phone == null) {
            log.warn("Customer {} has no profile row and no account details could be read (token empty, UAM unreachable?).", customerId);
            throw new NotFoundException("Customer not found: " + customerId);
        }
        String tenantId = TenantAccess.stamp();
        phone = CustomerPhones.canonical(phone);
        if (phone != null && phoneHeld(phone, tenantId)) {
            // Held by another profile of the SAME organization (the same number in another organization is fine).
            log.warn("Phone number of customer {} already belongs to another profile of the organization; creating the profile without it.", customerId);
            phone = null;
        }
        LocalDateTime now = LocalDateTime.now();
        CustomerEntity customer = CustomerEntity.builder()
                .id(customerId)
                .name(name)
                .phoneNumber(phone)
                .email(email)
                .tenantId(tenantId)
                .onboardingStatus(CustomerConstants.DEFAULT_ONBOARDING_STATUS)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            customerRepository.save(customer);
        } catch (DataIntegrityViolationException e) {
            // Either a concurrent first read just created this same row (return that one), or a concurrent
            // request just took this phone number within the organization (unique per organization). The login itself is valid, so create
            // the profile without the phone rather than failing every profile screen with a 500.
            Optional<CustomerEntity> concurrent = customerRepository.findById(customerId);
            if (concurrent.isPresent()) {
                return toProfile(concurrent.get());
            }
            log.warn("Phone number of customer {} already belongs to another profile of the organization; creating the profile without it.", customerId);
            customer.setPhoneNumber(null);
            customerRepository.save(customer);
        }
        log.info("Created missing customer profile {} (UAM lookup {}).", customerId, uam != null ? "succeeded" : "unavailable, used token details");
        return toProfile(customer);
    }

    /** Phone numbers are unique per organization: another customer of the same organization may not hold it. */
    private void assertPhoneFreeInOrganization(String phoneNumber, String tenantId) {
        if (StringUtils.hasText(phoneNumber) && phoneHeld(phoneNumber, tenantId)) {
            throw new CustomerServiceException("Phone number is already registered: " + phoneNumber);
        }
    }

    /** True when any written form of the number (E.164 or a legacy bare number) is held within the organization. */
    private boolean phoneHeld(String phoneNumber, String tenantId) {
        return CustomerPhones.heldInAnyForm(phoneNumber,
                form -> customerRepository.existsByPhoneNumberInOrganization(form, tenantId));
    }

    private static String firstNonBlank(String first, String second) {
        if (StringUtils.hasText(first)) {
            return first;
        }
        return StringUtils.hasText(second) ? second : null;
    }

    /**
     * Ported from CustomerController#updateProfile: only non-null fields in the request are
     * applied (a partial-update semantics), including the emergency-contact merge-in-place
     * behavior (existing contact fields are preserved when only one of name/phone is sent).
     */
    @Transactional
    public CustomerProfileResponse updateProfile(String customerId, UpdateCustomerProfileRequest request) {
        CustomerEntity customer = findOrThrow(customerId);

        if (request.name() != null) customer.setName(request.name());
        if (request.email() != null) customer.setEmail(request.email());
        if (request.city() != null) customer.setCity(request.city());
        if (request.phoneNumber() != null) {
            if (!request.phoneNumber().equals(customer.getPhoneNumber())
                    && !CustomerPhones.sameNumber(request.phoneNumber(), customer.getPhoneNumber())) {
                assertPhoneFreeInOrganization(request.phoneNumber(), customer.getTenantId());
            }
            customer.setPhoneNumber(CustomerPhones.canonical(request.phoneNumber()));
        }
        if (request.preferredPaymentMethod() != null) customer.setPreferredPaymentMethod(request.preferredPaymentMethod());
        if (request.notificationsEnabled() != null) customer.setNotificationsEnabled(request.notificationsEnabled());
        if (request.ridePreferences() != null) customer.setRidePreferences(request.ridePreferences());
        if (request.alternatePhone() != null) customer.setAlternatePhone(CustomerPhones.canonical(request.alternatePhone()));
        if (request.gender() != null) customer.setGender(request.gender());
        if (request.dateOfBirth() != null) customer.setDateOfBirth(request.dateOfBirth());
        customer.setUpdatedAt(LocalDateTime.now());

        customerRepository.save(customer);
        return toProfile(customer);
    }

    /** Ported from CustomerController#updateProfile's emergency-contact merge branch, split into its own endpoint. */
    @Transactional
    public CustomerProfileResponse updateEmergencyContact(String customerId, EmergencyContactRequest request) {
        CustomerEntity customer = findOrThrow(customerId);
        EmergencyContactEmbeddable existing = customer.getEmergencyContact() != null
                ? customer.getEmergencyContact()
                : new EmergencyContactEmbeddable();
        if (request.name() != null) existing.setName(request.name());
        if (request.phone() != null) existing.setPhone(CustomerPhones.canonical(request.phone()));
        if (request.notifyOnRideStart() != null) existing.setNotifyOnRideStart(request.notifyOnRideStart());
        if (request.notifyOnRideEnd() != null) existing.setNotifyOnRideEnd(request.notifyOnRideEnd());
        customer.setEmergencyContact(existing);
        customer.setUpdatedAt(LocalDateTime.now());
        customerRepository.save(customer);
        return toProfile(customer);
    }

    /**
     * Ported from Rider_BookingsAPI's CustomerController#updatePrivacyPreferences: only
     * the preferences present in the request are applied (partial update), same idiom as
     * {@link #updateProfile}. The four columns already existed on CustomerEntity/`customers`
     * (copied verbatim from the monolith's schema) but had no endpoint exposing them until
     * now.
     */
    @Transactional
    public CustomerProfileResponse updatePrivacyPreferences(String customerId, PrivacyPreferencesRequest request) {
        CustomerEntity customer = findOrThrow(customerId);

        if (request.loginAlerts() != null) customer.setLoginAlerts(request.loginAlerts());
        if (request.personalizedOffers() != null) customer.setPersonalizedOffers(request.personalizedOffers());
        if (request.usageAnalytics() != null) customer.setUsageAnalytics(request.usageAnalytics());
        if (request.locationHistory() != null) customer.setLocationHistory(request.locationHistory());
        customer.setUpdatedAt(LocalDateTime.now());

        customerRepository.save(customer);
        return toProfile(customer);
    }

    /**
     * Ported from Rider_BookingsAPI's CustomerController#deleteAccount. The monolith's
     * behavior is a genuine HARD DELETE (not a soft-delete/status-flag/anonymize): it
     * validates the supplied phone number against the account's stored phone number
     * (compared as the same E.164 number, so a bare Indian number matches its +91 form),
     * then cascades a delete across every table it directly owns before deleting the
     * customer row itself.
     * <p>
     * This service ported the phone-confirmation check and the hard delete verbatim, and
     * cascades across every table THIS service owns that references the customer
     * (search_history, trusted_contact_alerts, customer_support_tickets, user_feedbacks —
     * the Rating table, ported field-for-field from the monolith's driver-feedback table).
     * {@code profile_image_metadata} needs no cleanup here since this service never
     * populates that table (see {@link #uploadProfileImage} javadoc).
     * <p>
     * The monolith's two additional guards — block deletion while the customer has an active
     * ride, or a non-zero wallet balance — are now enforced here too, via inter-service calls
     * to Rider_RideService ({@link RideServiceClient#hasActiveRide}) and Rider_WalletService
     * ({@link WalletServiceClient#getBalance}), since this service has no direct access
     * to either service's data. Both checks run before any cascade-delete statement executes.
     * <p>
     * <b>Fail-closed on dependency failure.</b> If either Ride or Wallet is unreachable, or
     * returns an error, deletion is BLOCKED (an {@link AccountDeletionBlockedException}, same
     * as an actual active-ride/non-zero-balance finding) rather than allowed to proceed. This
     * is the opposite of the "swallow and degrade" idiom this platform otherwise uses for
     * read-only enrichment (e.g. Rider_RideService's driver-summary lookup, or this service's
     * own read-time enrichment patterns) — those failures only cost display detail, but
     * silently proceeding here could permanently destroy a customer's record while they still
     * have an unresolved ride or money sitting in their wallet, which is unrecoverable once
     * the hard delete below runs. A blocked-on-uncertainty deletion can simply be retried by
     * the caller once the dependency recovers; a wrongly-completed one cannot be undone. See
     * {@link AccountDeletionBlockedException}'s javadoc for the full reasoning.
     */
    public void deleteAccount(String customerId, DeleteAccountRequest request) {
        // The Ride and Wallet checks run before any transaction is opened, so a slow downstream never holds a pooled
        // connection; the deletes then run together in one short transaction, still only after both checks passed.
        CustomerEntity customer = findOrThrow(customerId);

        if (!CustomerPhones.sameNumber(request.phoneNumber(), customer.getPhoneNumber())) {
            throw new CustomerServiceException("The mobile number does not match this account.");
        }

        boolean hasActiveRide;
        try {
            hasActiveRide = rideServiceClient.hasActiveRide(customerId);
        } catch (Exception e) {
            log.error("Active-ride check failed for customerId={} during account deletion: {}", customerId, e.getMessage());
            throw new AccountDeletionBlockedException(
                    "Unable to verify whether this account has an active ride right now. Please try again shortly.");
        }
        if (hasActiveRide) {
            throw new AccountDeletionBlockedException(
                    "This account cannot be deleted while a ride is in progress. Please try again once the ride is complete.");
        }

        BigDecimal walletBalance;
        try {
            walletBalance = walletServiceClient.getBalance(customerId);
        } catch (Exception e) {
            log.error("Wallet-balance check failed for customerId={} during account deletion: {}", customerId, e.getMessage());
            throw new AccountDeletionBlockedException(
                    "Unable to verify this account's wallet balance right now. Please try again shortly.");
        }
        if (walletBalance.signum() != 0) {
            throw new AccountDeletionBlockedException(
                    "This account cannot be deleted while it has a non-zero wallet balance. Please clear the balance first.");
        }

        // The account's demand votes keep counting but lose the user id (the owner's decision: nothing of a deleted account
        // is kept). Done before the delete, and safe to repeat, so a failure stops the deletion instead of leaving them behind.
        try {
            franchiseServiceClient.eraseDemandVotes(customerId);
        } catch (Exception e) {
            log.error("Demand-vote erasure failed for customerId={} during account deletion: {}", customerId, e.getMessage());
            throw new AccountDeletionBlockedException(
                    "Unable to remove this account's requests for service right now. Please try again shortly.");
        }

        transactionTemplate.executeWithoutResult(status -> {
            CustomerEntity current = findOrThrow(customerId);
            searchHistoryRepository.deleteByUserId(customerId);
            trustedContactAlertRepository.deleteByCustomerId(customerId);
            supportTicketRepository.deleteByUserId(customerId);
            driverRatingFeedbackRepository.deleteByCustomerId(customerId);
            customerRepository.delete(current);
        });
    }

    /**
     * Uploads a customer profile photo to DMS (Rider_DMS, port 9104) via DmsServiceClient
     * and caches the DMS document reference on CustomerEntity (profileImageMetadataId/
     * profileImageFileName/profileImageStatus/profilePhotoUrl — fields already present on
     * the entity from the monolith port, previously unpopulated since no upload endpoint
     * existed). DMS remains the source of truth for the actual file and its metadata; these
     * columns are a local cache purely so profile reads don't need a DMS round trip. See
     * this method's caller (CustomerController) for why a DMS failure here is surfaced as
     * an error rather than swallowed.
     *
     * The separate {@code profile_image_metadata} table/ProfileImageMetadataEntity (carried
     * from the monolith port for schema completeness, per the README) is deliberately left
     * unpopulated: CustomerEntity already had dedicated profile-image columns for exactly
     * this purpose, and writing to a second table with an incompatible shape (separate
     * date/time strings, a "productName" field) would just create a second, harder-to-keep-
     * consistent cache of the same DMS reference for no benefit.
     */
    public ProfileImageResponse uploadProfileImage(String customerId, MultipartFile file) {
        findOrThrow(customerId);
        validateProfileImage(file);

        // The upload to DMS runs with no transaction open; the reference is cached in a short transaction afterwards.
        DmsDocumentResponse stored = dmsServiceClient.uploadProfilePhoto(customerId, file);

        transactionTemplate.executeWithoutResult(status -> {
            CustomerEntity customer = findOrThrow(customerId);
            customer.setProfileImageMetadataId(stored.id());
            customer.setProfileImageFileName(stored.originalFileName());
            customer.setProfileImageStatus(stored.status());
            customer.setProfilePhotoUrl(stored.publicUrl());
            customer.setUpdatedAt(LocalDateTime.now());
            customerRepository.save(customer);
        });

        return ProfileImageResponse.from(stored);
    }

    /**
     * Returns the stored retrieval reference for a customer's profile photo, fetched fresh
     * from DMS (the source of truth) by category+ownerId, newest first. Not served from the
     * local cache on CustomerEntity, since DMS may have a newer status (e.g. a malware-scan
     * result that finished after upload) than what was cached at upload time.
     */
    public ProfileImageResponse getProfileImage(String customerId) {
        findOrThrow(customerId);
        List<DmsDocumentResponse> documents = dmsServiceClient.listProfilePhotos(customerId);
        return documents.stream()
                .max(Comparator.comparing(DmsDocumentResponse::createdAt))
                .map(ProfileImageResponse::from)
                .orElseThrow(() -> new NotFoundException("No profile photo on file for customer: " + customerId));
    }

    private void validateProfileImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new CustomerServiceException("No file was supplied for upload.");
        }
        if (file.getSize() > CustomerConstants.MAX_PROFILE_IMAGE_SIZE_BYTES) {
            throw new CustomerServiceException("File exceeds the maximum allowed size of 10MB.");
        }
        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType) || !CustomerConstants.ALLOWED_PROFILE_IMAGE_CONTENT_TYPES.contains(contentType)) {
            throw new CustomerServiceException(
                    "Unsupported file type" + (StringUtils.hasText(contentType) ? " '" + contentType + "'" : "")
                            + ". Allowed types: PNG, JPEG, WEBP.");
        }
    }

    public List<Map<String, String>> getSavedPlaces(String customerId) {
        return readSavedPlaces(findOrThrow(customerId));
    }

    /**
     * Replaces the saved-places list wholesale. Per-place validation (label+address
     * required) and de-dupe-by-label-on-write are ported from
     * CustomerController#savePlace, applied here across the whole incoming list.
     */
    @Transactional
    public List<Map<String, String>> putSavedPlaces(String customerId, List<SavedPlace> places) {
        CustomerEntity customer = findOrThrow(customerId);

        List<Map<String, String>> result = new ArrayList<>();
        for (SavedPlace place : places == null ? List.<SavedPlace>of() : places) {
            if (place.label() == null || place.label().isBlank()
                    || place.address() == null || place.address().isBlank()) {
                throw new CustomerServiceException("Each saved place requires a label and address");
            }
            result.removeIf(p -> place.label().equalsIgnoreCase(p.get("label")));
            Map<String, String> entry = new java.util.LinkedHashMap<>();
            entry.put("label", place.label());
            entry.put("address", place.address());
            entry.put("landmark", place.landmark() == null ? "" : place.landmark());
            entry.put("latitude", place.latitude() == null ? "" : place.latitude());
            entry.put("longitude", place.longitude() == null ? "" : place.longitude());
            result.add(entry);
        }

        customer.setSavedPlacesJson(writeSavedPlaces(result));
        customer.setUpdatedAt(LocalDateTime.now());
        customerRepository.save(customer);
        return result;
    }

    /** Ported from CustomerController#saveSearchHistory: de-dupe by exact label, most-recent first. */
    @Transactional
    public void addSearchHistory(String customerId, String label) {
        if (label == null || label.isBlank()) {
            throw new CustomerServiceException("label is required");
        }
        findOrThrow(customerId);
        searchHistoryRepository.deleteByUserIdAndSearchItem(customerId, label);
        searchHistoryRepository.save(SearchHistoryEntity.builder()
                .id(UUID.randomUUID().toString())
                .userId(customerId)
                .searchItem(label)
                .createdAt(LocalDateTime.now())
                .build());
    }

    /** Ported from CustomerController#getSearchHistory: top 10, most-recent first. */
    public List<SearchHistoryItemResponse> getSearchHistory(String customerId) {
        findOrThrow(customerId);
        return searchHistoryRepository.findTop10ByUserIdOrderByCreatedAtDesc(customerId).stream()
                .map(h -> new SearchHistoryItemResponse(h.getSearchItem(),
                        h.getCreatedAt() != null ? h.getCreatedAt().toString() : null))
                .collect(Collectors.toList());
    }

    @Transactional
    public void addFcmToken(String customerId, String token) {
        CustomerEntity customer = findOrThrow(customerId);
        List<String> tokens = customer.getFcmTokens() == null ? new ArrayList<>() : new ArrayList<>(customer.getFcmTokens());
        if (!tokens.contains(token)) {
            tokens.add(token);
        }
        customer.setFcmTokens(tokens);
        customerRepository.save(customer);
    }

    @Transactional
    public void removeFcmToken(String customerId, String token) {
        CustomerEntity customer = findOrThrow(customerId);
        if (customer.getFcmTokens() != null) {
            List<String> tokens = new ArrayList<>(customer.getFcmTokens());
            tokens.remove(token);
            customer.setFcmTokens(tokens);
            customerRepository.save(customer);
        }
    }

    /**
     * Returns the customer's stored emergency contact for a trusted backend caller (the SOS flow).
     * The phone number is never logged.
     *
     * @throws NotFoundException when the customer does not exist or has no emergency contact phone
     */
    @Transactional(readOnly = true)
    public EmergencyContactLookupResponse getEmergencyContact(String customerId) {
        CustomerEntity customer = findOrThrow(customerId);
        EmergencyContactEmbeddable contact = customer.getEmergencyContact();
        if (contact == null || !StringUtils.hasText(contact.getPhone())) {
            throw new NotFoundException("No emergency contact on file for customer: " + customerId);
        }
        return new EmergencyContactLookupResponse(
                StringUtils.hasText(contact.getName()) ? contact.getName() : null, contact.getPhone());
    }

    private CustomerEntity findOrThrow(String customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Customer not found: " + customerId));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, String>> readSavedPlaces(CustomerEntity customer) {
        if (customer.getSavedPlacesJson() == null || customer.getSavedPlacesJson().isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(customer.getSavedPlacesJson(), new TypeReference<List<Map<String, String>>>() {});
        } catch (Exception e) {
            log.warn("Failed to parse savedPlacesJson for customer {}: {}", customer.getId(), e.getMessage());
            return List.of();
        }
    }

    private String writeSavedPlaces(List<Map<String, String>> places) {
        try {
            return objectMapper.writeValueAsString(places);
        } catch (Exception e) {
            throw new CustomerServiceException("Failed to serialize saved places");
        }
    }

    /** Ported field-for-field from CustomerController#toProfile, minus walletBalance/profileImage. */
    private CustomerProfileResponse toProfile(CustomerEntity user) {
        return new CustomerProfileResponse(
                user.getId() == null ? "" : user.getId(),
                user.getName() == null ? "" : user.getName(),
                user.getPhoneNumber() == null ? "" : user.getPhoneNumber(),
                user.getEmail() == null ? "" : user.getEmail(),
                user.getCity() == null ? "" : user.getCity(),
                user.getPreferredPaymentMethod() == null ? "Cash" : user.getPreferredPaymentMethod(),
                user.getEmergencyContact() != null && user.getEmergencyContact().getName() != null ? user.getEmergencyContact().getName() : "",
                user.getEmergencyContact() != null && user.getEmergencyContact().getPhone() != null ? user.getEmergencyContact().getPhone() : "",
                user.getEmergencyContact() == null || user.getEmergencyContact().getNotifyOnRideStart() == null
                        || user.getEmergencyContact().getNotifyOnRideStart(),
                user.getEmergencyContact() == null || user.getEmergencyContact().getNotifyOnRideEnd() == null
                        || user.getEmergencyContact().getNotifyOnRideEnd(),
                user.getNotificationsEnabled() == null || user.getNotificationsEnabled(),
                user.getLoginAlerts() == null || user.getLoginAlerts(),
                user.getPersonalizedOffers() == null || user.getPersonalizedOffers(),
                user.getUsageAnalytics() != null && user.getUsageAnalytics(),
                user.getLocationHistory() == null || user.getLocationHistory(),
                readSavedPlaces(user),
                user.getRidePreferences() == null ? List.of("AC cab", "Driver calls on arrival") : new ArrayList<>(user.getRidePreferences()),
                user.getOnboardingStatus() == null ? CustomerConstants.DEFAULT_ONBOARDING_STATUS : user.getOnboardingStatus(),
                user.getAlternatePhone() == null ? "" : user.getAlternatePhone(),
                user.getGender() == null ? "" : user.getGender(),
                user.getDateOfBirth() == null ? "" : user.getDateOfBirth()
        );
    }
}
