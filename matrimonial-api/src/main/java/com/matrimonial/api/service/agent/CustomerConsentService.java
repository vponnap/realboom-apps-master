package com.matrimonial.api.service.agent;

import com.matrimonial.api.config.CustomerConsentProperties;
import com.matrimonial.api.domain.ConsentMethod;
import com.matrimonial.api.domain.ConsentPurpose;
import com.matrimonial.api.domain.CustomerConsent;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.exception.ConsentNotFoundException;
import com.matrimonial.api.exception.InvalidPhoneNumberException;
import com.matrimonial.api.repository.CustomerConsentRepository;
import com.matrimonial.api.service.account.PhoneVerificationService;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Records a customer's consent to what an agent does on their behalf (DPDP Act 2023). Consent is proved either by a code texted
 * to the customer's own mobile and read back to the agent, or by a signed form scanned into the document store. The mobile the code
 * goes to is the one stored on the customer's account when the agent created it; the agent cannot supply a different number here.
 * Every call is limited to the caller's organization and franchises.
 */
@Service
@RequiredArgsConstructor
public class CustomerConsentService {

    /** What an OTP or a signed form covers when the agent names no purposes. */
    private static final Set<ConsentPurpose> DEFAULT_PURPOSES = Set.of(ConsentPurpose.PROFILE_CREATE, ConsentPurpose.PROFILE_PUBLISH,
            ConsentPurpose.CONTACT_VIA_AGENT);

    private final CustomerConsentRepository consents;
    private final FranchiseCustomerAccess access;
    private final PhoneVerificationService phoneVerification;
    private final CustomerConsentProperties properties;

    /** Texts a code to the customer's own mobile. */
    public void sendOtp(String tenantId, String customerUserId) {
        User customer = access.requireUser(tenantId, customerUserId);
        if (customer.getPhoneNumber() == null || customer.getPhoneNumber().isBlank()) {
            throw new InvalidPhoneNumberException();
        }
        phoneVerification.sendOtp(customerUserId, customer.getPhoneNumber());
    }

    /** Checks the code the customer read out and, when right, records the consent (and the verified mobile). */
    public List<CustomerConsent> verifyOtpAndRecord(String tenantId, String actorUserId, String customerUserId, String code,
                                                    Set<ConsentPurpose> purposes) {
        access.requireUser(tenantId, customerUserId);
        phoneVerification.verifyOtp(customerUserId, code);
        Instant now = Instant.now();
        return record(tenantId, actorUserId, customerUserId, purposes, ConsentMethod.OTP, null, now);
    }

    /** Records consent evidenced by a signed form that is already in the document store. */
    public List<CustomerConsent> recordSignedForm(String tenantId, String actorUserId, String customerUserId,
                                                  String evidenceDocumentId, Set<ConsentPurpose> purposes) {
        access.requireUser(tenantId, customerUserId);
        // The request DTO requires it (@NotBlank); a null here is a programming error, not a user mistake.
        String evidence = java.util.Objects.requireNonNull(evidenceDocumentId, "evidenceDocumentId").trim();
        return record(tenantId, actorUserId, customerUserId, purposes, ConsentMethod.SIGNED_FORM, evidence, null);
    }

    public List<CustomerConsent> list(String tenantId, String customerUserId) {
        access.requireUser(tenantId, customerUserId);
        return consents.findByCustomerUserId(customerUserId);
    }

    /** Withdraws one consent; the record stays, marked withdrawn. */
    public CustomerConsent withdraw(String tenantId, String customerUserId, ConsentPurpose purpose) {
        access.requireUser(tenantId, customerUserId);
        CustomerConsent consent = consents.findByCustomerUserIdAndPurpose(customerUserId, purpose)
                .filter(c -> c.getWithdrawnAt() == null)
                .orElseThrow(ConsentNotFoundException::new);
        consent.setWithdrawnAt(Instant.now());
        return consents.save(consent);
    }

    /** True when the customer has an active (not withdrawn) consent for the purpose. */
    public boolean hasActive(String customerUserId, ConsentPurpose purpose) {
        return consents.findByCustomerUserIdAndPurpose(customerUserId, purpose).filter(c -> c.getWithdrawnAt() == null).isPresent();
    }

    /** True when activating an agent-created customer must wait for their recorded consent to publish. */
    public boolean blocksActivation(User customer) {
        return properties.isRequiredForActivation()
                && customer.getRegistrationSource() == com.matrimonial.api.domain.DomainEnums.RegistrationSource.AGENT
                && !hasActive(customer.getId(), ConsentPurpose.PROFILE_PUBLISH);
    }

    /** Whether agent-created customers must have consent before activation (the setting, whatever the customer's state). */
    public boolean activationNeedsConsent() {
        return properties.isRequiredForActivation();
    }

    private List<CustomerConsent> record(String tenantId, String actorUserId, String customerUserId, Set<ConsentPurpose> purposes,
                                         ConsentMethod method, String evidenceDocumentId, Instant otpVerifiedAt) {
        Set<ConsentPurpose> granted = purposes == null || purposes.isEmpty() ? DEFAULT_PURPOSES : purposes;
        Instant now = Instant.now();
        return granted.stream().map(purpose -> {
            CustomerConsent consent = consents.findByCustomerUserIdAndPurpose(customerUserId, purpose)
                    .orElseGet(() -> CustomerConsent.builder().customerUserId(customerUserId).purpose(purpose).build());
            consent.setTenantId(tenantId != null && !tenantId.isBlank() ? tenantId : CustomerAssignmentConstants.LEGACY_TENANT);
            consent.setNoticeVersion(properties.getNoticeVersion());
            consent.setMethod(method);
            consent.setEvidenceDocumentId(evidenceDocumentId);
            consent.setOtpVerifiedAt(otpVerifiedAt);
            consent.setGrantedAt(now);
            consent.setRecordedByUserId(actorUserId);
            consent.setWithdrawnAt(null);
            return consents.save(consent);
        }).toList();
    }
}
