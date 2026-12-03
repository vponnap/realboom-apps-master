package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchiseLegalProfileService;
import com.railcab.franchise.application.FranchiseOnboardingService;
import com.railcab.franchise.application.FranchiseOnboardingUseCase;
import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.AddAgentCommand;
import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.legal.LegalProfileDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.AddressDraft;
import com.railcab.franchise.domain.onboarding.AgreementDraft;
import com.railcab.franchise.domain.onboarding.BankAccountDraft;
import com.railcab.franchise.domain.onboarding.ChecklistState;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.MoneyAmount;
import com.railcab.franchise.domain.onboarding.OnboardingConstants;
import com.railcab.franchise.domain.onboarding.OnboardingIncompleteException;
import com.railcab.franchise.domain.onboarding.OnboardingSettings;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.domain.onboarding.OnboardingView;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/**
 * Franchise onboarding on a real PostgreSQL with the real stores, the real legal profile use case and the real franchise use case:
 * a franchise opened now starts ONBOARDING and may add agents meanwhile, but not while suspended or closed (owner or administrator), the whole
 * onboarding cycle, the gate switched off, and organization isolation (organization A's onboarding data is invisible to B).
 */
class OnboardingOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String ADMIN = "admin-1";
    private static final String MATRI = "MATRIMONY";
    private static final String DMS = "0b6f3c1e-1a2b-4c3d-9e8f-001122334455";

    private PostgresTestDatabase db;
    private JdbcFranchiseStore franchises;
    private FakeUamAccess uam;
    private RecordingAudit audit;
    private FranchiseLegalProfileService legal;
    private FranchiseOnboardingUseCase onboarding;

    /** Sends nothing. */
    static class SilentNotifier implements FranchiseNotifier {
        @Override
        public void welcome(FranchiseWelcome welcome) {
            // nothing to send in this test
        }

        @Override
        public boolean moreAgentsRequested(MoreAgentsRequest request) {
            return true;
        }
    }

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        uam = new FakeUamAccess();
        audit = new RecordingAudit();
        legal = new FranchiseLegalProfileService(franchises, new JdbcLegalProfileStore(db.jdbc()), audit, db.transaction(),
                PostgresTestDatabase.CLOCK);
        onboarding = new FranchiseOnboardingService(franchises, new JdbcOnboardingStore(db.jdbc()), legal, audit, db.transaction(),
                PostgresTestDatabase.CLOCK);
    }

    private FranchiseService franchiseService(boolean enforce) {
        return new FranchiseService(franchises, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), new SilentNotifier(), new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, null, null,
                new OnboardingSettings(enforce));
    }

    private static FranchiseView open(FranchiseService service, String tenant, String ownerEmail) {
        return service.create(tenant, ADMIN, new CreateFranchiseCommand(List.of(new ApplicationTerms(MATRI, 5, new BigDecimal("1000"))),
                null, ownerEmail, "Owner", "9999999999"));
    }

    private static AddAgentCommand agent(String email) {
        return new AddAgentCommand(MATRI, "Agent " + email, email, null);
    }

    /** Everything an administrator needs before activating: legal profile, two verified proofs, a verified account, the agreement. */
    private void completeOnboarding(String tenant, String franchiseId, String owner) {
        legal.updateMine(tenant, owner, franchiseId, new LegalProfileDraft("PRIVATE_COMPANY", "Acme Pvt Ltd", null, null, "IN", false, List.of(),
                List.of(new AddressDraft("REGISTERED", "12 MG Road", null, "Bengaluru", "Karnataka", "560001", "IN")), null));
        onboarding.submitDocumentMine(tenant, owner, franchiseId, new KycDocumentDraft("IDENTITY_PROOF", "ABCDE1234F", DMS, "pan.pdf", null));
        onboarding.submitDocumentMine(tenant, owner, franchiseId, new KycDocumentDraft("ADDRESS_PROOF", null, DMS, "bill.pdf", null));
        for (KycDocument d : onboarding.get(tenant, franchiseId).kycDocuments()) {
            onboarding.reviewDocument(tenant, ADMIN, franchiseId, d.id(), "VERIFY", null);
        }
        onboarding.saveBankAccountMine(tenant, owner, franchiseId, new BankAccountDraft("Acme Pvt Ltd", "IN", "INR", "HDFC Bank",
                "50100012345678", null, "HDFC0001234", DMS, "cheque.jpg", null));
        onboarding.reviewBankAccount(tenant, ADMIN, franchiseId, "VERIFY", null);
        onboarding.recordAgreement(tenant, ADMIN, franchiseId, new AgreementDraft("FA-2026-001", "2026-10-01", "2026-10-01", null,
                "BY_NOTICE", true, new MoneyAmount("INR", new BigDecimal("50000")), DMS, "agreement.pdf", null));
    }

    private static void assertNotOpen(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(FranchiseException.class, e -> {
            assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
            assertThat(e.getMessage()).isEqualTo(OnboardingConstants.NOT_OPEN);
        });
    }

    private static void assertNotFound(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(FranchiseException.class,
                e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }

    @Test
    void aNewFranchiseAddsAgentsWhileOnboardingButNotWhileSuspended() {
        FranchiseService service = franchiseService(true);
        FranchiseView franchise = open(service, A, "owner@x.co");
        String owner = franchise.ownerUserId();

        assertThat(franchise.onboardingStatus()).isEqualTo("ONBOARDING");
        assertThat(service.get(A, franchise.unitId()).onboardingStatus()).isEqualTo("ONBOARDING");
        // Decision D4: agents are set up during onboarding (the franchise still receives no sales until it is activated).
        AgentView byOwner = service.addAgent(A, owner, franchise.unitId(), agent("asha@x.co"));
        assertThat(byOwner.userId()).isNotBlank();

        // A suspended (or closed) franchise adds no agents, whoever asks: it is not found among the active ones.
        assertThat(service.setStatus(A, ADMIN, franchise.unitId(), "SUSPENDED").status()).isEqualTo("SUSPENDED");
        assertNotFound(() -> service.addAgent(A, owner, franchise.unitId(), agent("bina@x.co")));
        assertNotFound(() -> service.addAgentAsAdmin(A, ADMIN, franchise.unitId(), agent("bina@x.co")));
        assertThat(uam.createdLogins).as("no login made for the refused agent").containsExactly("owner@x.co", "asha@x.co");
        service.setStatus(A, ADMIN, franchise.unitId(), "ACTIVE");

        assertThatThrownBy(() -> onboarding.activate(A, ADMIN, franchise.unitId())).isInstanceOfSatisfying(OnboardingIncompleteException.class,
                e -> assertThat(e.missing()).containsExactly("legalProfile", "kyc", "bankAccount", "agreement"));

        completeOnboarding(A, franchise.unitId(), owner);
        OnboardingView ready = onboarding.get(A, franchise.unitId());
        assertThat(ready.checklist().legalProfile()).isEqualTo(ChecklistState.DONE);
        assertThat(ready.checklist().kyc()).isEqualTo(ChecklistState.VERIFIED);
        assertThat(ready.checklist().bankAccount()).isEqualTo(ChecklistState.VERIFIED);
        assertThat(ready.checklist().agreement()).isEqualTo(ChecklistState.DONE);
        assertThat(ready.canActivate()).isTrue();
        assertThat(ready.missing()).isEmpty();

        OnboardingView active = onboarding.activate(A, ADMIN, franchise.unitId());
        assertThat(active.onboardingStatus()).isEqualTo(OnboardingStatus.ONBOARDED);
        assertThat(active.activatedAt()).isEqualTo(PostgresTestDatabase.NOW);
        assertThat(active.activatedBy()).isEqualTo(ADMIN);
        assertThat(active.canActivate()).isFalse();
        assertThat(service.listMine(A, owner)).singleElement().satisfies(f -> assertThat(f.onboardingStatus()).isEqualTo("ONBOARDED"));
        assertThatThrownBy(() -> onboarding.activate(A, ADMIN, franchise.unitId())).isInstanceOfSatisfying(FranchiseException.class,
                e -> assertThat(e.getMessage()).isEqualTo(OnboardingConstants.ALREADY_ACTIVE));

        AgentView byAdmin = service.addAgentAsAdmin(A, ADMIN, franchise.unitId(), agent("bina@x.co"));
        assertThat(service.agents(A, owner, franchise.unitId())).extracting(AgentView::employeeId)
                .containsExactlyInAnyOrder(byOwner.employeeId(), byAdmin.employeeId());
        assertThat(audit.actions()).contains(OnboardingConstants.AUDIT_DOCUMENT_SUBMITTED, OnboardingConstants.AUDIT_DOCUMENT_REVIEWED,
                OnboardingConstants.AUDIT_BANK_ACCOUNT_SAVED, OnboardingConstants.AUDIT_BANK_ACCOUNT_REVIEWED,
                OnboardingConstants.AUDIT_AGREEMENT_RECORDED, OnboardingConstants.AUDIT_FRANCHISE_ACTIVATED);
    }

    @Test
    void theGateRefusesASuspendedOrClosedFranchiseEvenWhenTheLookupReturnsIt() {
        com.railcab.franchise.domain.FranchiseStore store = org.mockito.Mockito.mock(com.railcab.franchise.domain.FranchiseStore.class);
        for (String status : List.of("SUSPENDED", "CLOSED")) {
            org.mockito.Mockito.when(store.find(A, "f-" + status)).thenReturn(java.util.Optional.of(new FranchiseView("f-" + status, "RBM-1", "RBM-1",
                    "owner-1", status, 5, 0, List.of(new com.railcab.franchise.domain.FranchiseModels.ApplicationView(MATRI, 5, 0, BigDecimal.TEN, "INR")))));
        }
        FranchiseService service = new FranchiseService(store, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), new SilentNotifier(), new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), null, null, null,
                new OnboardingSettings(true));

        assertNotOpen(() -> service.addAgentAsAdmin(A, ADMIN, "f-SUSPENDED", agent("asha@x.co")));
        assertNotOpen(() -> service.addAgentAsAdmin(A, ADMIN, "f-CLOSED", agent("asha@x.co")));
        assertThat(uam.createdLogins).isEmpty();
    }

    @Test
    void withTheGateOffAnOnboardingFranchiseCanAddAgents() {
        FranchiseService service = franchiseService(false);
        FranchiseView franchise = open(service, A, "owner@x.co");

        assertThat(franchise.onboardingStatus()).isEqualTo("ONBOARDING");
        assertThat(service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), agent("asha@x.co")).userId()).isNotBlank();
    }

    @Test
    void aFranchiseThatExistedBeforeOnboardingKeepsAddingAgents() {
        FranchiseService service = franchiseService(true);
        uam.user("owner-old", "Old Owner", "old@x.co", "FRANCHISE_OWNER_MATRIMONY");
        uam.member(A, "owner-old");
        franchises.insert(A, "f-old", "RBM-00009", "owner-old");
        franchises.addApplication(A, "f-old", MATRI, 5, BigDecimal.TEN, "INR");

        assertThat(service.get(A, "f-old").onboardingStatus()).isEqualTo("ONBOARDED");
        assertThat(service.addAgent(A, "owner-old", "f-old", agent("asha@x.co")).userId()).isNotBlank();
    }

    @Test
    void organizationAsOnboardingDataIsInvisibleToOrganizationB() {
        FranchiseService service = franchiseService(true);
        FranchiseView franchise = open(service, A, "owner@x.co");
        String id = franchise.unitId();
        String owner = franchise.ownerUserId();
        completeOnboarding(A, id, owner);
        String documentId = onboarding.get(A, id).kycDocuments().get(0).id();

        // B's administrator, and A's owner signed in to B, see no franchise at all.
        assertNotFound(() -> onboarding.get(B, id));
        assertNotFound(() -> onboarding.getMine(B, owner, id));
        assertNotFound(() -> onboarding.submitDocument(B, "admin-b", id, new KycDocumentDraft("OTHER", null, DMS, "x.pdf", null)));
        assertNotFound(() -> onboarding.withdrawDocumentMine(B, owner, id, documentId));
        assertNotFound(() -> onboarding.reviewDocument(B, "admin-b", id, documentId, "REJECT", "B was here"));
        assertNotFound(() -> onboarding.saveBankAccount(B, "admin-b", id, new BankAccountDraft("B", "IN", "INR", null, "123456", null,
                "HDFC0001234", DMS, "c.jpg", 1L)));
        assertNotFound(() -> onboarding.reviewBankAccount(B, "admin-b", id, "REJECT", "B was here"));
        assertNotFound(() -> onboarding.recordAgreement(B, "admin-b", id, new AgreementDraft("B-1", "2026-10-01", "2026-10-01", null, "NONE",
                false, null, DMS, "b.pdf", 1L)));
        assertNotFound(() -> onboarding.activate(B, "admin-b", id));

        // A franchise of B with the same code shows none of A's data.
        FranchiseView other = open(service, B, "owner-b@x.co");
        OnboardingView bView = onboarding.get(B, other.unitId());
        assertThat(bView.kycDocuments()).isEmpty();
        assertThat(bView.bankAccount()).isNull();
        assertThat(bView.agreement()).isNull();
        assertThat(bView.checklist().legalProfile()).isEqualTo(ChecklistState.MISSING);
        assertNotFound(() -> onboarding.withdrawDocumentMine(B, other.ownerUserId(), other.unitId(), documentId));

        // A's data is unchanged.
        OnboardingView aView = onboarding.get(A, id);
        assertThat(aView.kycDocuments()).hasSize(2);
        assertThat(aView.bankAccount().holderName()).isEqualTo("Acme Pvt Ltd");
        assertThat(aView.agreement().agreementNumber()).isEqualTo("FA-2026-001");
        assertThat(aView.onboardingStatus()).isEqualTo(OnboardingStatus.ONBOARDING);
    }

    @Test
    void theOwnerSeesAMaskedAccountAndCannotWithdrawAVerifiedDocument() {
        FranchiseService service = franchiseService(true);
        FranchiseView franchise = open(service, A, "owner@x.co");
        completeOnboarding(A, franchise.unitId(), franchise.ownerUserId());

        OnboardingView mine = onboarding.getMine(A, franchise.ownerUserId(), franchise.unitId());
        assertThat(mine.bankAccount().accountNumber()).isEqualTo("XXXXXXXXXX5678");
        assertThat(onboarding.get(A, franchise.unitId()).bankAccount().accountNumber()).isEqualTo("50100012345678");
        assertThat(mine.kycDocuments()).extracting(KycDocument::number).contains("XXXX234F");
        assertThatThrownBy(() -> onboarding.withdrawDocumentMine(A, franchise.ownerUserId(), franchise.unitId(), mine.kycDocuments().get(0).id()))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.getMessage()).isEqualTo(OnboardingConstants.DOCUMENT_VERIFIED));
        assertNotFound(() -> onboarding.getMine(A, "someone-else", franchise.unitId()));
    }
}
