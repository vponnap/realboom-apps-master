package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.dto.franchise.FranchiseBiodataRequest;
import com.matrimonial.api.dto.franchise.FranchiseBiodataResponse;
import com.matrimonial.api.dto.franchise.FranchiseConsentRequest;
import com.matrimonial.api.exception.InvalidProposalException;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * The extra biodata of a franchise customer (land, job, family, horoscope) and their recorded consent to be shown. Only a
 * customer who belongs to a franchise has any; the caller must be able to reach that customer.
 */
@Service
@RequiredArgsConstructor
public class FranchiseBiodataService {

    private final FranchiseBiodataRepository biodataRepository;
    private final FranchiseCustomerAccess access;
    private final FranchiseMatrimonyMapper mapper;
    private final Clock clock;

    /** The biodata, or an empty one (no consent) when nothing has been filled in yet. */
    public FranchiseBiodataResponse get(String tenantId, String profileId) {
        FranchiseCustomerAccess.Customer customer = access.require(tenantId, profileId);
        return mapper.toResponse(profileId, customer.user().getFranchiseId(), biodataRepository.findByProfileId(profileId).orElse(null));
    }

    /** Replaces the biodata fields; consent is not touched. */
    public FranchiseBiodataResponse save(String tenantId, String profileId, FranchiseBiodataRequest request) {
        FranchiseBiodata biodata = existingOrNew(tenantId, profileId);
        biodata.setLandAcres(request.landAcres());
        biodata.setLandDetails(trim(request.landDetails()));
        biodata.setPropertyDetails(trim(request.propertyDetails()));
        biodata.setEmployer(trim(request.employer()));
        biodata.setJobSector(request.jobSector());
        biodata.setJobLocation(trim(request.jobLocation()));
        biodata.setFatherName(trim(request.fatherName()));
        biodata.setFatherOccupation(trim(request.fatherOccupation()));
        biodata.setMotherName(trim(request.motherName()));
        biodata.setMotherOccupation(trim(request.motherOccupation()));
        biodata.setSiblings(trim(request.siblings()));
        biodata.setNativePlace(trim(request.nativePlace()));
        biodata.setRelatives(trim(request.relatives()));
        biodata.setExpectations(trim(request.expectations()));
        biodata.setBirthTime(trim(request.birthTime()));
        biodata.setBirthPlace(trim(request.birthPlace()));
        biodata.setHoroscopeDocumentId(trim(request.horoscopeDocumentId()));
        return mapper.toResponse(profileId, biodata.getFranchiseId(), persist(biodata));
    }

    /** Points the biodata at the uploaded horoscope (a document in the document store); nothing else in it changes. */
    public void attachHoroscope(String tenantId, String profileId, String horoscopeDocumentId) {
        access.require(tenantId, profileId);
        FranchiseBiodata biodata = existingOrNew(tenantId, profileId);
        biodata.setHoroscopeDocumentId(trim(horoscopeDocumentId));
        persist(biodata);
    }

    /** Records that the customer agreed to be listed and shown, and how the agent captured it. */
    public FranchiseBiodataResponse recordConsent(String actorUserId, String tenantId, String profileId, FranchiseConsentRequest request) {
        String evidence = trim(request.evidenceDocumentId());
        if (request.mode() == ConsentMode.SIGNED_FORM && evidence == null) {
            throw new InvalidProposalException("A signed form needs the scanned form attached");
        }
        FranchiseBiodata biodata = existingOrNew(tenantId, profileId);
        biodata.setConsentAt(clock.instant());
        biodata.setConsentMode(request.mode());
        biodata.setConsentEvidenceDocumentId(evidence);
        biodata.setConsentRecordedBy(actorUserId);
        return mapper.toResponse(profileId, biodata.getFranchiseId(), persist(biodata));
    }

    private FranchiseBiodata existingOrNew(String tenantId, String profileId) {
        FranchiseCustomerAccess.Customer customer = access.require(tenantId, profileId);
        String franchiseId = customer.user().getFranchiseId();
        if (franchiseId == null || franchiseId.isBlank()) {
            throw new InvalidProposalException("Only a customer who belongs to a franchise has franchise biodata");
        }
        return biodataRepository.findByProfileId(profileId).orElseGet(() -> FranchiseBiodata.builder()
                .profileId(profileId)
                .tenantId(tenantId)
                .franchiseId(franchiseId)
                .createdAt(clock.instant())
                .build());
    }

    private FranchiseBiodata persist(FranchiseBiodata biodata) {
        Instant now = clock.instant();
        biodata.setUpdatedAt(now);
        if (biodata.getCreatedAt() == null) {
            biodata.setCreatedAt(now);
        }
        return biodataRepository.save(biodata);
    }

    private static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
