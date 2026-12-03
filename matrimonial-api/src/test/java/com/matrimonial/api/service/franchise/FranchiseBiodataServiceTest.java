package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.JobSector;
import com.matrimonial.api.dto.franchise.FranchiseBiodataRequest;
import com.matrimonial.api.dto.franchise.FranchiseBiodataResponse;
import com.matrimonial.api.dto.franchise.FranchiseConsentRequest;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.InvalidProposalException;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FranchiseBiodataServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-03T10:00:00Z");
    private static final String TENANT = "org-a";

    private FranchiseBiodataRepository repository;
    private FranchiseCustomerAccess access;
    private FranchiseBiodataService service;

    @BeforeEach
    void setUp() {
        repository = mock(FranchiseBiodataRepository.class);
        access = mock(FranchiseCustomerAccess.class);
        service = new FranchiseBiodataService(repository, access, new FranchiseMatrimonyMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(repository.findByProfileId("p1")).thenReturn(Optional.empty());
        customer("p1", "fr-1");
    }

    private void customer(String profileId, String franchiseId) {
        when(access.require(TENANT, profileId)).thenReturn(new FranchiseCustomerAccess.Customer(
                Profile.builder().id(profileId).userId("u-" + profileId).build(),
                User.builder().id("u-" + profileId).tenantId(TENANT).franchiseId(franchiseId).build()));
    }

    private static FranchiseBiodataRequest request() {
        return new FranchiseBiodataRequest(new BigDecimal("4.50"), " 4 acres wet land near Warangal ", "Own house", "State Bank", JobSector.GOVERNMENT,
                "Hanamkonda", "Ramesh", "Farmer", "Lakshmi", "Homemaker", "One younger brother", "Parkal", null, "Government job holder",
                "05:30", "Warangal", "doc-1");
    }

    @Test
    void anEmptyBiodataWithNoConsentIsReturnedBeforeAnythingIsFilledIn() {
        FranchiseBiodataResponse response = service.get(TENANT, "p1");

        assertThat(response.profileId()).isEqualTo("p1");
        assertThat(response.franchiseId()).isEqualTo("fr-1");
        assertThat(response.consentGiven()).isFalse();
        assertThat(response.landAcres()).isNull();
    }

    @Test
    void savesTheBiodataOfTheCustomerWithTheirTenantAndFranchise() {
        FranchiseBiodataResponse response = service.save(TENANT, "p1", request());

        ArgumentCaptor<FranchiseBiodata> saved = ArgumentCaptor.forClass(FranchiseBiodata.class);
        verify(repository).save(saved.capture());
        FranchiseBiodata biodata = saved.getValue();
        assertThat(biodata.getTenantId()).isEqualTo(TENANT);
        assertThat(biodata.getFranchiseId()).isEqualTo("fr-1");
        assertThat(biodata.getLandDetails()).isEqualTo("4 acres wet land near Warangal");
        assertThat(biodata.getSiblings()).isEqualTo("One younger brother");
        assertThat(biodata.getRelatives()).isNull();
        assertThat(biodata.getCreatedAt()).isEqualTo(NOW);
        assertThat(biodata.getUpdatedAt()).isEqualTo(NOW);
        assertThat(response.landAcres()).isEqualByComparingTo("4.50");
        assertThat(response.jobSector()).isEqualTo(JobSector.GOVERNMENT);
    }

    @Test
    void savingBiodataKeepsAnEarlierConsent() {
        FranchiseBiodata existing = FranchiseBiodata.builder().id("b1").profileId("p1").tenantId(TENANT).franchiseId("fr-1")
                .consentAt(NOW.minusSeconds(60)).consentMode(ConsentMode.OTP).createdAt(NOW.minusSeconds(120)).version(2L).build();
        when(repository.findByProfileId("p1")).thenReturn(Optional.of(existing));

        FranchiseBiodataResponse response = service.save(TENANT, "p1", request());

        assertThat(response.consentGiven()).isTrue();
        assertThat(response.consentMode()).isEqualTo(ConsentMode.OTP);
        assertThat(existing.getCreatedAt()).isEqualTo(NOW.minusSeconds(120));
        assertThat(existing.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void recordsConsentWithWhoRecordedIt() {
        FranchiseBiodataResponse response = service.recordConsent("agent-1", TENANT, "p1", new FranchiseConsentRequest(ConsentMode.VERBAL_RECORDED, null));

        ArgumentCaptor<FranchiseBiodata> saved = ArgumentCaptor.forClass(FranchiseBiodata.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getConsentRecordedBy()).isEqualTo("agent-1");
        assertThat(saved.getValue().getConsentAt()).isEqualTo(NOW);
        assertThat(response.consentGiven()).isTrue();
    }

    @Test
    void aSignedFormNeedsTheScannedForm() {
        assertThatThrownBy(() -> service.recordConsent("agent-1", TENANT, "p1", new FranchiseConsentRequest(ConsentMode.SIGNED_FORM, "  ")))
                .isInstanceOf(InvalidProposalException.class);
        verify(repository, never()).save(any());

        FranchiseBiodataResponse response = service.recordConsent("agent-1", TENANT, "p1", new FranchiseConsentRequest(ConsentMode.SIGNED_FORM, "scan-9"));

        assertThat(response.consentEvidenceDocumentId()).isEqualTo("scan-9");
    }

    @Test
    void onlyAFranchiseCustomerHasFranchiseBiodata() {
        customer("p2", null);

        assertThatThrownBy(() -> service.save(TENANT, "p2", request())).isInstanceOf(InvalidProposalException.class);
        assertThatThrownBy(() -> service.recordConsent("a", TENANT, "p2", new FranchiseConsentRequest(ConsentMode.OTP, null)))
                .isInstanceOf(InvalidProposalException.class);
    }

    @Test
    void aCustomerTheCallerCannotReachIsNotFound() {
        when(access.require(TENANT, "hidden")).thenThrow(new CustomerNotFoundException());

        assertThatThrownBy(() -> service.get(TENANT, "hidden")).isInstanceOf(CustomerNotFoundException.class);
        assertThatThrownBy(() -> service.save(TENANT, "hidden", request())).isInstanceOf(CustomerNotFoundException.class);
        verify(repository, never()).save(any());
    }
}
