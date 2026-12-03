package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnswerChannel;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnsweredBy;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.Side;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.franchise.FranchiseProposalConfirmRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalCreateRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalDetailResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalStepRequest;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.DuplicateProposalException;
import com.matrimonial.api.exception.InvalidProposalException;
import com.matrimonial.api.exception.ProposalConsentRequiredException;
import com.matrimonial.api.exception.ProposalNotFoundException;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import com.matrimonial.api.repository.FranchiseProposalEventRepository;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The agent's proposal flow: pairing two consenting customers of one franchise and recording every step honestly. */
class FranchiseProposalServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-03T10:00:00Z");
    private static final String TENANT = "org-a";
    private static final String AGENT = "agent-1";

    private FranchiseProposalRepository proposals;
    private FranchiseProposalEventRepository events;
    private FranchiseBiodataRepository biodata;
    private ProfileRepository profiles;
    private FranchiseCustomerAccess access;
    private FranchiseCommissionService commission;
    private FranchiseModelGuard modelGuard;
    private FranchiseProposalService service;

    @BeforeEach
    void setUp() {
        proposals = mock(FranchiseProposalRepository.class);
        events = mock(FranchiseProposalEventRepository.class);
        biodata = mock(FranchiseBiodataRepository.class);
        profiles = mock(ProfileRepository.class);
        access = mock(FranchiseCustomerAccess.class);
        commission = mock(FranchiseCommissionService.class);
        modelGuard = mock(FranchiseModelGuard.class);
        service = new FranchiseProposalService(proposals, events, biodata, profiles, access, new FranchiseMatrimonyMapper(), commission, mock(com.matrimonial.api.service.engagement.ProposalStageNotifier.class), new com.matrimonial.api.config.FranchiseMatrimonyProperties(), Clock.fixed(NOW, ZoneOffset.UTC), modelGuard, mock(com.matrimonial.api.service.engagement.CustomerAgentDirectory.class));
        when(proposals.save(any())).thenAnswer(call -> {
            FranchiseProposal p = call.getArgument(0);
            if (p.getId() == null) {
                p.setId("prop-1");
            }
            return p;
        });
        when(events.save(any())).thenAnswer(call -> call.getArgument(0));
        when(proposals.findBetween(any(), any(), any())).thenReturn(List.of());
        when(access.allowsAnyFranchise(any(), any())).thenReturn(true);
        customer("pa", "fr-1");
        customer("pb", "fr-1");
        consent("pa", true);
        consent("pb", true);
        when(profiles.findById("pa")).thenReturn(Optional.of(Profile.builder().id("pa").fullName("Anil").city("Warangal").build()));
        when(profiles.findById("pb")).thenReturn(Optional.of(Profile.builder().id("pb").fullName("Sita").city("Hyderabad").build()));
    }

    private void customer(String profileId, String franchiseId) {
        when(access.lookupInTenant(TENANT, profileId)).thenReturn(new FranchiseCustomerAccess.Customer(
                Profile.builder().id(profileId).userId("u-" + profileId).build(),
                User.builder().id("u-" + profileId).tenantId(TENANT).franchiseId(franchiseId).build()));
    }

    private void consent(String profileId, boolean given) {
        when(biodata.findByProfileId(profileId)).thenReturn(Optional.of(
                FranchiseBiodata.builder().profileId(profileId).consentAt(given ? NOW.minusSeconds(3600) : null).build()));
    }

    private static FranchiseProposal at(ProposalStage stage) {
        return FranchiseProposal.builder().id("prop-1").tenantId(TENANT).franchiseId("fr-1").profileAId("pa").profileBId("pb").stage(stage)
                .createdBy(AGENT).createdAt(NOW.minusSeconds(86400)).updatedAt(NOW.minusSeconds(86400)).version(0L).build();
    }

    private void existing(ProposalStage stage) {
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(at(stage)));
    }

    private static FranchiseProposalStepRequest step(ProposalStage stage) {
        return new FranchiseProposalStepRequest(stage, AnsweredBy.CUSTOMER, AnswerChannel.PHONE, null, null, null, null, null);
    }

    // ---- creating

    @Test
    void anOrganizationThatDoesNotRunThroughFranchisesStartsNoProposal() {
        org.mockito.Mockito.doThrow(new com.matrimonial.api.exception.FranchiseModelNotInUseException())
                .when(modelGuard).requireFranchiseModel(TENANT);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb")))
                .isInstanceOf(com.matrimonial.api.exception.FranchiseModelNotInUseException.class);
        verify(proposals, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void createsAProposalBetweenTwoConsentingCustomersOfTheSameFranchise() {
        FranchiseProposalDetailResponse response = service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"));

        ArgumentCaptor<FranchiseProposal> saved = ArgumentCaptor.forClass(FranchiseProposal.class);
        verify(proposals).save(saved.capture());
        assertThat(saved.getValue().getStage()).isEqualTo(ProposalStage.SHARED);
        assertThat(saved.getValue().getFranchiseId()).isEqualTo("fr-1");
        assertThat(saved.getValue().getTenantId()).isEqualTo(TENANT);
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(AGENT);
        ArgumentCaptor<FranchiseProposalEvent> event = ArgumentCaptor.forClass(FranchiseProposalEvent.class);
        verify(events).save(event.capture());
        assertThat(event.getValue().getFromStage()).isNull();
        assertThat(event.getValue().getToStage()).isEqualTo(ProposalStage.SHARED);
        assertThat(event.getValue().getActorUserId()).isEqualTo(AGENT);
        assertThat(response.proposal().sideA().fullName()).isEqualTo("Anil");
        assertThat(response.proposal().sideB().city()).isEqualTo("Hyderabad");
        assertThat(response.allowedNext()).contains(ProposalStage.A_LIKED, ProposalStage.A_DECLINED);
    }

    @Test
    void refusesTheSameCustomerOnBothSides() {
        assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pa"))).isInstanceOf(InvalidProposalException.class);
        verify(proposals, never()).save(any());
    }

    @Test
    void createsAProposalBetweenCustomersOfDifferentFranchisesSoBothAgentsSeeIt() {
        customer("pb", "fr-2");

        service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"));

        verify(proposals).save(org.mockito.ArgumentMatchers.argThat(p -> "fr-1".equals(p.getFranchiseId()) && "fr-2".equals(p.getFranchiseBId())));
    }

    @Test
    void aCustomerServedByTheOrganizationHasNoFranchiseOnTheProposal() {
        customer("pa", null);
        customer("pb", null);

        service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"));

        verify(proposals).save(org.mockito.ArgumentMatchers.argThat(p -> p.getFranchiseId() == null && p.getFranchiseBId() == null));
    }

    @Test
    void refusesWhenTheCallerReachesNeitherCustomer() {
        customer("pb", "fr-2");
        when(access.allowsAnyFranchise(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"))).isInstanceOf(CustomerNotFoundException.class);
        verify(proposals, never()).save(any());
    }

    @Test
    void aCustomerTheCallerCannotReachIsNotFound() {
        when(access.lookupInTenant(TENANT, "pb")).thenThrow(new CustomerNotFoundException());

        assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"))).isInstanceOf(CustomerNotFoundException.class);
        verify(proposals, never()).save(any());
    }

    @Test
    void needsConsentFromBothSides() {
        consent("pb", false);
        assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"))).isInstanceOf(ProposalConsentRequiredException.class);

        consent("pb", true);
        when(biodata.findByProfileId("pa")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"))).isInstanceOf(ProposalConsentRequiredException.class);
        verify(proposals, never()).save(any());
    }

    @Test
    void refusesASecondOpenProposalForTheSamePairInEitherOrder() {
        when(proposals.findBetween(TENANT, "pa", "pb")).thenReturn(List.of(at(ProposalStage.A_LIKED)));

        assertThatThrownBy(() -> service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb"))).isInstanceOf(DuplicateProposalException.class);
    }

    @Test
    void aFinishedProposalDoesNotBlockANewOne() {
        when(proposals.findBetween(TENANT, "pa", "pb")).thenReturn(List.of(at(ProposalStage.B_DECLINED), at(ProposalStage.WITHDRAWN)));

        assertThat(service.create(AGENT, TENANT, new FranchiseProposalCreateRequest("pa", "pb")).proposal().stage()).isEqualTo(ProposalStage.SHARED);
    }

    // ---- stepping

    @Test
    void recordsAnAnswerWithWhoGaveItAndHow() {
        existing(ProposalStage.SHARED);

        FranchiseProposalDetailResponse response = service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.A_LIKED, AnsweredBy.PARENT, AnswerChannel.IN_PERSON, null, " liked the land and job ", null, null, null));

        assertThat(response.proposal().stage()).isEqualTo(ProposalStage.A_LIKED);
        ArgumentCaptor<FranchiseProposalEvent> event = ArgumentCaptor.forClass(FranchiseProposalEvent.class);
        verify(events).save(event.capture());
        assertThat(event.getValue().getFromStage()).isEqualTo(ProposalStage.SHARED);
        assertThat(event.getValue().getToStage()).isEqualTo(ProposalStage.A_LIKED);
        assertThat(event.getValue().getAnsweredBy()).isEqualTo(AnsweredBy.PARENT);
        assertThat(event.getValue().getChannel()).isEqualTo(AnswerChannel.IN_PERSON);
        assertThat(event.getValue().getNote()).isEqualTo("liked the land and job");
        assertThat(event.getValue().getAt()).isEqualTo(NOW);
    }

    @Test
    void walksTheWholeWayToAFixedMarriage() {
        FranchiseProposal proposal = at(ProposalStage.SHARED);
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));
        Instant meeting = NOW.plusSeconds(86400 * 3);

        service.recordStep(AGENT, TENANT, "prop-1", step(ProposalStage.A_LIKED));
        service.recordStep(AGENT, TENANT, "prop-1", new FranchiseProposalStepRequest(ProposalStage.SHOWN_TO_B, null, null, null, null, null, null, null));
        service.recordStep(AGENT, TENANT, "prop-1", step(ProposalStage.B_LIKED));
        service.recordStep(AGENT, TENANT, "prop-1", new FranchiseProposalStepRequest(ProposalStage.MEETING_SET, null, null, null, null, meeting, " Hotel Haritha ", null));
        service.recordStep(AGENT, TENANT, "prop-1", new FranchiseProposalStepRequest(ProposalStage.MET, null, null, null, "went well", null, null, null));
        service.recordStep(AGENT, TENANT, "prop-1", new FranchiseProposalStepRequest(ProposalStage.FAMILY_TALKS, null, null, null, null, null, null, null));
        service.recordStep(AGENT, TENANT, "prop-1", new FranchiseProposalStepRequest(ProposalStage.FAMILIES_AGREED, AnsweredBy.FAMILY, AnswerChannel.IN_PERSON, null, null, null, null, null));
        FranchiseProposalDetailResponse last = service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.MARRIAGE_FIXED, null, null, null, null, null, null, LocalDate.of(2027, 2, 14)));

        assertThat(proposal.getStage()).isEqualTo(ProposalStage.MARRIAGE_FIXED);
        assertThat(proposal.getMeetingAt()).isEqualTo(meeting);
        assertThat(proposal.getMeetingVenue()).isEqualTo("Hotel Haritha");
        assertThat(proposal.getWeddingDate()).isEqualTo(LocalDate.of(2027, 2, 14));
        // Once the marriage is fixed the only move left to record is withdrawing it; CONFIRMED comes from both families confirming.
        assertThat(last.allowedNext()).containsExactly(ProposalStage.WITHDRAWN);
        verify(events, org.mockito.Mockito.times(8)).save(any());
    }

    @Test
    void aMeetingCanBeRescheduled() {
        FranchiseProposal proposal = at(ProposalStage.MEETING_SET);
        proposal.setMeetingAt(NOW.plusSeconds(1000));
        proposal.setMeetingVenue("Old place");
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));

        service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.MEETING_SET, null, null, null, null, NOW.plusSeconds(5000), "New place", null));

        assertThat(proposal.getMeetingVenue()).isEqualTo("New place");
        assertThat(proposal.getMeetingAt()).isEqualTo(NOW.plusSeconds(5000));
    }

    @Test
    void refusesAStageThatCannotFollow() {
        existing(ProposalStage.SHARED);

        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1", step(ProposalStage.B_LIKED)))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("SHARED").hasMessageContaining("B_LIKED");
        verify(proposals, never()).save(any());
        verify(events, never()).save(any());
    }

    @Test
    void anEndedProposalCannotBeChanged() {
        existing(ProposalStage.B_DECLINED);

        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1", step(ProposalStage.B_LIKED))).isInstanceOf(InvalidProposalException.class);
        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.WITHDRAWN, null, null, "late", null, null, null, null))).isInstanceOf(InvalidProposalException.class);
    }

    @Test
    void anAnswerSaysWhoGaveIt() {
        existing(ProposalStage.SHARED);

        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.A_LIKED, null, AnswerChannel.PHONE, null, null, null, null, null)))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("who");
    }

    @Test
    void aDeclineNeedsAReasonAndKeepsIt() {
        existing(ProposalStage.SHARED);
        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.A_DECLINED, AnsweredBy.CUSTOMER, AnswerChannel.PHONE, "  ", null, null, null, null)))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("reason");

        FranchiseProposal proposal = at(ProposalStage.SHARED);
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));
        service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.A_DECLINED, AnsweredBy.PARENT, AnswerChannel.PHONE, " horoscope does not match ", null, null, null, null));

        assertThat(proposal.getStage()).isEqualTo(ProposalStage.A_DECLINED);
        assertThat(proposal.getDeclineReason()).isEqualTo("horoscope does not match");
    }

    @Test
    void anyOpenProposalCanBeWithdrawnWithAReason() {
        FranchiseProposal proposal = at(ProposalStage.FAMILY_TALKS);
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));

        service.recordStep(AGENT, TENANT, "prop-1", new FranchiseProposalStepRequest(ProposalStage.WITHDRAWN, null, null, "customer moved abroad", null, null, null, null));

        assertThat(proposal.getStage()).isEqualTo(ProposalStage.WITHDRAWN);
        assertThat(proposal.getDeclineReason()).isEqualTo("customer moved abroad");
    }

    @Test
    void aMeetingNeedsAPlaceAndATimeInTheFuture() {
        existing(ProposalStage.B_LIKED);

        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.MEETING_SET, null, null, null, null, null, "Place", null))).isInstanceOf(InvalidProposalException.class);
        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.MEETING_SET, null, null, null, null, NOW.plusSeconds(60), " ", null))).isInstanceOf(InvalidProposalException.class);
        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.MEETING_SET, null, null, null, null, NOW.minusSeconds(60), "Place", null)))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("past");
    }

    @Test
    void theWeddingDateCannotBeInThePast() {
        existing(ProposalStage.FAMILIES_AGREED);

        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1",
                new FranchiseProposalStepRequest(ProposalStage.MARRIAGE_FIXED, null, null, null, null, null, null, LocalDate.of(2026, 11, 2))))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("past");
    }

    // ---- confirming

    private static FranchiseProposalConfirmRequest confirmation(Side side, ConsentMode mode, String evidence) {
        return new FranchiseProposalConfirmRequest(side, AnsweredBy.FAMILY, AnswerChannel.IN_PERSON, mode, evidence);
    }

    @Test
    void oneFamilyConfirmingDoesNotConfirmTheMarriageOrBookAnything() {
        FranchiseProposal proposal = at(ProposalStage.MARRIAGE_FIXED);
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));

        FranchiseProposalDetailResponse response = service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.A, ConsentMode.OTP, null));

        assertThat(proposal.getStage()).isEqualTo(ProposalStage.MARRIAGE_FIXED);
        assertThat(proposal.getConfirmedAAt()).isEqualTo(NOW);
        assertThat(proposal.getConfirmedAMode()).isEqualTo(ConsentMode.OTP);
        assertThat(proposal.getConfirmedBAt()).isNull();
        assertThat(response.proposal().confirmedAAt()).isEqualTo(NOW);
        verify(commission, never()).book(any());
        ArgumentCaptor<FranchiseProposalEvent> event = ArgumentCaptor.forClass(FranchiseProposalEvent.class);
        verify(events).save(event.capture());
        assertThat(event.getValue().getToStage()).isEqualTo(ProposalStage.MARRIAGE_FIXED);
        assertThat(event.getValue().getNote()).isEqualTo("Side A confirmed");
    }

    @Test
    void bothFamiliesConfirmingConfirmsTheMarriageAndBooksTheSuccessFee() {
        FranchiseProposal proposal = at(ProposalStage.MARRIAGE_FIXED);
        proposal.setConfirmedAAt(NOW.minusSeconds(60));
        proposal.setConfirmedAMode(ConsentMode.OTP);
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));
        org.mockito.Mockito.doAnswer(call -> {
            FranchiseProposal p = call.getArgument(0);
            p.setCommissionStatus(CommissionStatus.POSTED);
            p.setCommissionPostedAt(NOW);
            return null;
        }).when(commission).book(any());

        FranchiseProposalDetailResponse response = service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.B, ConsentMode.SIGNED_FORM, " scan-2 "));

        assertThat(proposal.getStage()).isEqualTo(ProposalStage.CONFIRMED);
        assertThat(proposal.getConfirmedBEvidence()).isEqualTo("scan-2");
        verify(commission).book(proposal);
        assertThat(response.proposal().commissionStatus()).isEqualTo(CommissionStatus.POSTED);
        assertThat(response.allowedNext()).isEmpty();
        ArgumentCaptor<FranchiseProposalEvent> event = ArgumentCaptor.forClass(FranchiseProposalEvent.class);
        verify(events).save(event.capture());
        assertThat(event.getValue().getFromStage()).isEqualTo(ProposalStage.MARRIAGE_FIXED);
        assertThat(event.getValue().getToStage()).isEqualTo(ProposalStage.CONFIRMED);
    }

    @Test
    void theMarriageStaysConfirmedWhenTheLedgerBookingFailsAndIsLeftPending() {
        FranchiseProposal proposal = at(ProposalStage.MARRIAGE_FIXED);
        proposal.setConfirmedAAt(NOW.minusSeconds(60));
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));
        org.mockito.Mockito.doAnswer(call -> {
            FranchiseProposal p = call.getArgument(0);
            p.setCommissionStatus(CommissionStatus.PENDING);
            p.setCommissionError("franchise-ledger unavailable");
            return null;
        }).when(commission).book(any());

        FranchiseProposalDetailResponse response = service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.B, ConsentMode.VERBAL_RECORDED, null));

        assertThat(response.proposal().stage()).isEqualTo(ProposalStage.CONFIRMED);
        assertThat(response.proposal().commissionStatus()).isEqualTo(CommissionStatus.PENDING);
        assertThat(response.proposal().commissionError()).isEqualTo("franchise-ledger unavailable");
    }

    @Test
    void aSideCannotConfirmTwice() {
        FranchiseProposal proposal = at(ProposalStage.MARRIAGE_FIXED);
        proposal.setConfirmedAAt(NOW.minusSeconds(60));
        when(proposals.findByIdAndTenantId("prop-1", TENANT)).thenReturn(Optional.of(proposal));

        assertThatThrownBy(() -> service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.A, ConsentMode.OTP, null)))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("already");
        verify(proposals, never()).save(any());
    }

    @Test
    void onlyAFixedMarriageCanBeConfirmed() {
        existing(ProposalStage.FAMILIES_AGREED);

        assertThatThrownBy(() -> service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.A, ConsentMode.OTP, null)))
                .isInstanceOf(InvalidProposalException.class);
        verify(commission, never()).book(any());
    }

    @Test
    void aSignedFormNeedsTheScannedForm() {
        existing(ProposalStage.MARRIAGE_FIXED);

        assertThatThrownBy(() -> service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.A, ConsentMode.SIGNED_FORM, "  ")))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("scanned");
    }

    @Test
    void aConfirmationOfAProposalTheCallerCannotReachIsNotFound() {
        existing(ProposalStage.MARRIAGE_FIXED);
        when(access.allowsAnyFranchise(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.confirm(AGENT, TENANT, "prop-1", confirmation(Side.A, ConsentMode.OTP, null)))
                .isInstanceOf(ProposalNotFoundException.class);
    }

    @Test
    void confirmedCannotBeReachedByRecordingAStep() {
        existing(ProposalStage.MARRIAGE_FIXED);

        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1", step(ProposalStage.CONFIRMED)))
                .isInstanceOf(InvalidProposalException.class).hasMessageContaining("separately");
    }

    // ---- reading

    @Test
    void aProposalOfAnotherOrganizationOrFranchiseIsNotFound() {
        when(proposals.findByIdAndTenantId("prop-1", "org-b")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("org-b", "prop-1")).isInstanceOf(ProposalNotFoundException.class);

        existing(ProposalStage.SHARED);
        when(access.allowsAnyFranchise(any(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.get(TENANT, "prop-1")).isInstanceOf(ProposalNotFoundException.class);
        assertThatThrownBy(() -> service.recordStep(AGENT, TENANT, "prop-1", step(ProposalStage.A_LIKED))).isInstanceOf(ProposalNotFoundException.class);
        verify(proposals, never()).save(any());
    }

    @Test
    void showsAProposalWithItsStepsAndWhatCanHappenNext() {
        existing(ProposalStage.A_LIKED);
        when(events.findByProposalIdOrderByAtAsc("prop-1")).thenReturn(List.of(
                FranchiseProposalEvent.builder().toStage(ProposalStage.SHARED).actorUserId(AGENT).at(NOW.minusSeconds(100)).build(),
                FranchiseProposalEvent.builder().fromStage(ProposalStage.SHARED).toStage(ProposalStage.A_LIKED).actorUserId(AGENT).at(NOW.minusSeconds(50)).build()));

        FranchiseProposalDetailResponse detail = service.get(TENANT, "prop-1");

        assertThat(detail.events()).hasSize(2);
        assertThat(detail.events().get(1).toStage()).isEqualTo(ProposalStage.A_LIKED);
        assertThat(detail.allowedNext()).containsExactly(ProposalStage.SHOWN_TO_B, ProposalStage.WITHDRAWN);
    }

    @Test
    void listsOnlyTheCallersFranchisesWithACappedPage() {
        when(access.callerFranchises()).thenReturn(List.of("fr-1"));
        when(proposals.search(eq(TENANT), eq(List.of("fr-1")), eq("pa"), eq(ProposalStage.MET), any()))
                .thenReturn(new PageImpl<>(List.of(at(ProposalStage.MET))));

        Page<FranchiseProposalResponse> page = service.list(TENANT, "pa", ProposalStage.MET, PageRequest.of(0, 5000));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).stage()).isEqualTo(ProposalStage.MET);
        ArgumentCaptor<org.springframework.data.domain.Pageable> pageable = ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(proposals).search(eq(TENANT), eq(List.of("fr-1")), eq("pa"), eq(ProposalStage.MET), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(FranchiseMatrimonyConstants.MAX_PAGE_SIZE);
    }

    @Test
    void aProfileThatNoLongerExistsStillListsWithoutItsName() {
        when(profiles.findById("pb")).thenReturn(Optional.empty());
        existing(ProposalStage.SHARED);

        FranchiseProposalDetailResponse detail = service.get(TENANT, "prop-1");

        assertThat(detail.proposal().sideB().fullName()).isNull();
        assertThat(detail.proposal().sideB().profileId()).isEqualTo("pb");
    }
}
