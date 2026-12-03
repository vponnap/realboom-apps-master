package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnswerChannel;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnsweredBy;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.JobSector;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.repository.mapper.FranchiseBiodataMapper;
import com.matrimonial.api.repository.mapper.FranchiseProposalEventMapper;
import com.matrimonial.api.repository.mapper.FranchiseProposalMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Both backends keep every field of the franchise matrimony records: nothing is dropped going to storage and back. */
class FranchiseMatrimonyMapperRoundTripTest {
    private static final Instant T = Instant.parse("2026-11-03T10:00:00Z");

    private static FranchiseBiodata biodata() {
        return FranchiseBiodata.builder().id("b1").profileId("p1").tenantId("org-a").franchiseId("fr-1").landAcres(new BigDecimal("4.50"))
                .landDetails("land").propertyDetails("house").employer("Bank").jobSector(JobSector.GOVERNMENT).jobLocation("Hanamkonda")
                .fatherName("F").fatherOccupation("Farmer").motherName("M").motherOccupation("Homemaker").siblings("one brother")
                .nativePlace("Parkal").relatives("uncle in Hyderabad").expectations("job holder").birthTime("05:30").birthPlace("Warangal")
                .horoscopeDocumentId("doc-1").consentAt(T).consentMode(ConsentMode.SIGNED_FORM).consentEvidenceDocumentId("scan-1")
                .consentRecordedBy("agent-1").createdAt(T).updatedAt(T).version(3L).build();
    }

    private static FranchiseProposal proposal() {
        return FranchiseProposal.builder().id("pr1").tenantId("org-a").franchiseId("fr-1").profileAId("pa").profileBId("pb")
                .stage(ProposalStage.MEETING_SET).meetingAt(T).meetingVenue("Hotel").weddingDate(LocalDate.of(2027, 2, 14)).declineReason("r")
                .confirmedAAt(T).confirmedAMode(ConsentMode.OTP).confirmedAEvidence("e-a").confirmedBAt(T).confirmedBMode(ConsentMode.SIGNED_FORM).confirmedBEvidence("e-b")
                .commissionStatus(com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus.PENDING).commissionError("down").commissionPostedAt(T)
                .createdBy("agent-1").createdAt(T).updatedAt(T).version(1L).build();
    }

    private static FranchiseProposalEvent event() {
        return FranchiseProposalEvent.builder().id("e1").proposalId("pr1").tenantId("org-a").fromStage(ProposalStage.SHARED)
                .toStage(ProposalStage.A_LIKED).actorUserId("agent-1").answeredBy(AnsweredBy.PARENT).channel(AnswerChannel.PHONE)
                .reason("reason").note("note").at(T).build();
    }

    @Test
    void biodataSurvivesJpa() {
        FranchiseBiodataEntityMapper mapper = new FranchiseBiodataEntityMapper();

        assertThat(mapper.toDomain(mapper.toEntity(biodata()))).usingRecursiveComparison().isEqualTo(biodata());
        assertThat(mapper.toEntity(null)).isNull();
        assertThat(mapper.toDomain(null)).isNull();
    }

    @Test
    void proposalSurvivesJpa() {
        FranchiseProposalEntityMapper mapper = new FranchiseProposalEntityMapper();

        assertThat(mapper.toDomain(mapper.toEntity(proposal()))).usingRecursiveComparison().isEqualTo(proposal());
        assertThat(mapper.toEntity(null)).isNull();
    }

    @Test
    void eventSurvivesJpa() {
        FranchiseProposalEventEntityMapper mapper = new FranchiseProposalEventEntityMapper();

        assertThat(mapper.toDomain(mapper.toEntity(event()))).usingRecursiveComparison().isEqualTo(event());
        assertThat(mapper.toDomain(null)).isNull();
    }

    @Test
    void entityGeneratesAnIdWhenNoneIsGiven() {
        FranchiseProposalEntity entity = new FranchiseProposalEntityMapper().toEntity(FranchiseProposal.builder().tenantId("t").build());

        entity.ensureId();

        assertThat(entity.getId()).isNotBlank();
    }

    @Test
    void biodataSurvivesMongo() {
        FranchiseBiodataMapper mapper = new FranchiseBiodataMapper();

        assertThat(mapper.toDomain(mapper.toDocument(biodata()))).usingRecursiveComparison().isEqualTo(biodata());
        assertThat(mapper.toDocument(null)).isNull();
        assertThat(mapper.toDomain(null)).isNull();
    }

    @Test
    void proposalSurvivesMongo() {
        FranchiseProposalMapper mapper = new FranchiseProposalMapper();

        assertThat(mapper.toDomain(mapper.toDocument(proposal()))).usingRecursiveComparison().isEqualTo(proposal());
    }

    @Test
    void eventSurvivesMongo() {
        FranchiseProposalEventMapper mapper = new FranchiseProposalEventMapper();

        assertThat(mapper.toDomain(mapper.toDocument(event()))).usingRecursiveComparison().isEqualTo(event());
    }
}
