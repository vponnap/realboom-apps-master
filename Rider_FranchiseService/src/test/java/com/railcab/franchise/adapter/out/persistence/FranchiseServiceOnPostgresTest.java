package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.domain.FranchiseConstants;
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
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.resilient.DownstreamUnavailableException;

/**
 * The franchise use cases on a real PostgreSQL (so the row lock, the unique keys and the transactions are the real ones) with
 * a fake Rider_UAM and a recording notifier.
 */
class FranchiseServiceOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String ADMIN = "admin-1";
    private static final String MATRI = "MATRIMONY";
    private static final String RIDE = "RIDE";

    private PostgresTestDatabase db;
    private FailableStore store;
    private FakeUamAccess uam;
    private RecordingNotifier notifier;
    private FranchiseService service;
    private final io.micrometer.core.instrument.simple.SimpleMeterRegistry meters = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();

    /** The real store, with a switch that makes confirming an agent fail like an outage (the step after the login exists). */
    static class FailableStore extends JdbcFranchiseStore {
        boolean failConfirm;

        FailableStore(org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc, java.time.Clock clock) {
            super(jdbc, clock);
        }

        @Override
        public boolean confirmAgent(String tenantId, String memberId, String userId) {
            if (failConfirm) {
                throw new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.TIMEOUT, null);
            }
            return super.confirmAgent(tenantId, memberId, userId);
        }
    }

    /** Records the messages instead of sending them. */
    static class RecordingNotifier implements FranchiseNotifier {
        final List<FranchiseWelcome> welcomes = new CopyOnWriteArrayList<>();
        final List<MoreAgentsRequest> requests = new CopyOnWriteArrayList<>();
        boolean someoneToTell = true;
        boolean failWelcome;

        @Override
        public void welcome(FranchiseWelcome welcome) {
            if (failWelcome) {
                throw new IllegalStateException("mail is down");
            }
            welcomes.add(welcome);
        }

        @Override
        public boolean moreAgentsRequested(MoreAgentsRequest request) {
            if (someoneToTell) {
                requests.add(request);
            }
            return someoneToTell;
        }
    }

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new FailableStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        uam = new FakeUamAccess();
        notifier = new RecordingNotifier();
        FranchiseSettings settings = new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR");
        service = new FranchiseService(store, uam, settings, db.transaction(), notifier, meters);
    }

    private static ApplicationTerms terms(String app, int limit) {
        return new ApplicationTerms(app, limit, new BigDecimal("100000"));
    }

    private FranchiseView open(String tenant, String ownerEmail, ApplicationTerms... terms) {
        return service.create(tenant, ADMIN, new CreateFranchiseCommand(List.of(terms), null, ownerEmail, "Owner " + ownerEmail, "9999"));
    }

    // ---- opening ------------------------------------------------------------------------------

    @Test
    void openingAFranchiseGeneratesTheCodeCreatesTheOwnerLinksTheApplicationsAndWelcomesTheOwner() {
        FranchiseView franchise = open(A, "Owner@X.co", terms(MATRI, 20), terms(RIDE, 30));

        assertThat(franchise.code()).isEqualTo("RBM-00001");
        assertThat(franchise.totalAgentLimit()).isEqualTo(50);
        assertThat(franchise.unitId()).hasSize(36);
        assertThat(franchise.application(MATRI).orElseThrow().fee()).isEqualByComparingTo("100000.00");
        assertThat(franchise.application(MATRI).orElseThrow().currency()).isEqualTo("INR");
        assertThat(uam.roles).containsExactlyInAnyOrder("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_AGENT_MATRIMONY",
                "FRANCHISE_OWNER_RIDE", "FRANCHISE_AGENT_RIDE");
        assertThat(uam.usersById.get(franchise.ownerUserId()).roles()).containsExactlyInAnyOrder("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_OWNER_RIDE");
        assertThat(uam.createdLogins).containsExactly("owner@x.co");
        // The organization was already subscribed (the fake says so); taking an application subscribes and grants nothing.
        assertThat(uam.subscriptions).isEmpty();
        assertThat(notifier.welcomes).singleElement().satisfies(w -> {
            assertThat(w.owner()).isTrue();
            assertThat(w.email()).isEqualTo("owner@x.co");
            assertThat(w.franchiseCode()).isEqualTo("RBM-00001");
            assertThat(w.franchiseId()).isEqualTo(franchise.unitId());
            assertThat(w.triggeringUserId()).isEqualTo(ADMIN);
            assertThat(w.tenantId()).isEqualTo(A);
            assertThat(w.applicationCodes()).containsExactly(MATRI, RIDE);
            assertThat(w.phone()).isEqualTo("9999");
        });
    }

    @Test
    void theNextFranchiseGetsTheNextNumberAndAnotherOrganizationStartsAtOneAgain() {
        open(A, "o1@x.co", terms(MATRI, 5));
        FranchiseView second = open(A, "o2@x.co", terms(MATRI, 5));
        FranchiseView otherOrg = open(B, "o3@x.co", terms(MATRI, 5));

        assertThat(second.code()).isEqualTo("RBM-00002");
        assertThat(otherOrg.code()).isEqualTo("RBM-00001");
        assertThat(service.listAll(A)).extracting(FranchiseView::code).containsExactly("RBM-00001", "RBM-00002");
        assertThat(service.listAll(B)).extracting(FranchiseView::code).containsExactly("RBM-00001");
    }

    @Test
    void aTakenGeneratedNumberIsSkippedAndTwoParallelOpensGetDifferentCodes() throws Exception {
        store.insert(A, "legacy", "RBM-00002", "someone");
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<String> codes = new CopyOnWriteArrayList<>();
        try {
            List<Callable<Void>> calls = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String email = "p" + i + "@x.co";
                calls.add(() -> {
                    codes.add(open(A, email, terms(MATRI, 5)).code());
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(calls)) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(codes).doesNotHaveDuplicates().hasSize(4).doesNotContain("RBM-00002");
    }

    @Test
    void anExistingLoginWithTheOwnersEmailIsReusedAndGivenTheOwnerRole() {
        uam.user("u-9", "Known", "known@x.co", "CUSTOMER");
        uam.member(A, "u-9");

        FranchiseView franchise = open(A, "known@x.co", terms(MATRI, 5));

        assertThat(franchise.ownerUserId()).isEqualTo("u-9");
        assertThat(uam.createdLogins).isEmpty();
        assertThat(uam.members).contains(A + ":u-9");
        assertThat(uam.addedRoles.get("u-9")).containsExactly("FRANCHISE_OWNER_MATRIMONY");
    }

    @Test
    void anExistingOwnerCanBeChosenByIdOnlyWhenTheyAreAMemberAndHoldTheOwnerRole() {
        uam.user("owner-1", "Owner", "o@x.co", "FRANCHISE_OWNER");
        uam.user("agent-1", "Agent", "a@x.co", "FRANCHISE_AGENT");
        uam.member(A, "owner-1");
        uam.member(A, "agent-1");
        uam.user("outsider", "Out", "out@x.co", "FRANCHISE_OWNER");

        FranchiseView ok = service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), "owner-1", null, null, null));

        assertThat(ok.ownerUserId()).isEqualTo("owner-1");
        assertThat(notifier.welcomes).isEmpty();
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), "agent-1", null, null, null)))
                .hasMessageContaining("not a franchise owner yet");
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), "outsider", null, null, null)))
                .hasMessageContaining("not a member");
    }

    @Test
    void eachApplicationGetsExactlyTwoFixedRolesWithReadableNamesAndTheSamePrivilegesAsBefore() {
        uam.applicationInfo.put(MATRI, new com.railcab.franchise.domain.UamAccess.ApplicationInfo(MATRI, "Matrimony", null, null));

        open(A, "o@x.co", terms(MATRI, 5));

        assertThat(uam.roles).containsExactlyInAnyOrder("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_AGENT_MATRIMONY");
        assertThat(uam.ensuredRoles.get("FRANCHISE_OWNER_MATRIMONY")).isEqualTo(FranchiseConstants.OWNER_ROLE_PRIVILEGES)
                .doesNotContain("FRANCHISE_AGENT_ROLE_MINE_LIST");
        assertThat(uam.ensuredRoles.get("FRANCHISE_AGENT_MATRIMONY")).isEqualTo(FranchiseConstants.AGENT_ROLE_PRIVILEGES)
                .isNotEmpty();
        assertThat(uam.ensuredNames.get("FRANCHISE_OWNER_MATRIMONY")).isEqualTo("Franchise owner - Matrimony");
        assertThat(uam.ensuredNames.get("FRANCHISE_AGENT_MATRIMONY")).isEqualTo("Franchise agent - Matrimony");
    }

    @Test
    void rolesAreEnsuredIdempotentlyAndEveryFranchiseOfAnApplicationSharesTheSameTwo() {
        open(A, "o1@x.co", terms(MATRI, 5));
        open(A, "o2@x.co", terms(MATRI, 5));

        assertThat(uam.roles).containsExactlyInAnyOrder("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_AGENT_MATRIMONY");
    }

    @Test
    void anOwnerWhoOwnsSeveralFranchisesCollectsTheOwnerRoleOfEachApplicationAndLosesNone() {
        uam.user("u-9", "Known", "known@x.co", "CUSTOMER");
        uam.member(A, "u-9");
        open(A, "known@x.co", terms(MATRI, 5));
        open(A, "known@x.co", terms(RIDE, 5));

        assertThat(uam.usersById.get("u-9").roles()).containsExactlyInAnyOrder("CUSTOMER", "FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_OWNER_RIDE");
    }

    @Test
    void anApplicationWhoseRoleWouldLookLikeAnAdministratorRoleIsRefused() {
        uam.applications.add("SALES_ADMIN");
        uam.applications.add("ADMIN");

        assertThatThrownBy(() -> open(A, "o@x.co", terms("SALES_ADMIN", 5))).hasMessageContaining("cannot take the application");
        assertThatThrownBy(() -> open(A, "o@x.co", terms("ADMIN", 5))).hasMessageContaining("cannot take the application");
        assertThat(uam.roles).isEmpty();
    }

    @Test
    void ifUamDoesNotKnowTheRolesAfterEnsuringThemOpeningIsRefused() {
        FakeUamAccess lying = new FakeUamAccess() {
            @Override
            public void ensureRole(String roleCode, String name, String description, java.util.Set<String> privileges) {
                // UAM accepted the call but did not create the role
            }
        };
        FranchiseService noRoles = new FranchiseService(store, lying, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), notifier, meters);

        assertThatThrownBy(() -> noRoles.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), null, "o@x.co", "O", null)))
                .hasMessageContaining("FRANCHISE_OWNER_MATRIMONY does not exist");
        assertThat(store.list(A, null)).isEmpty();
    }

    @Test
    void ownersOfTheFirstReleaseWithTheGenericRoleKeepItAndCanStillOwnNewFranchises() {
        uam.user("legacy", "Legacy", "legacy@x.co", "FRANCHISE_OWNER");
        uam.member(A, "legacy");

        FranchiseView franchise = service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), "legacy", null, null, null));

        assertThat(franchise.ownerUserId()).isEqualTo("legacy");
        assertThat(uam.usersById.get("legacy").roles()).containsExactlyInAnyOrder("FRANCHISE_OWNER", "FRANCHISE_OWNER_MATRIMONY");
    }

    @Test
    void anApplicationScopedOwnerRoleCountsAsAnOwnerButALookAlikeRoleDoesNot() {
        uam.user("scoped", "Scoped", "s@x.co", "FRANCHISE_OWNER_RIDE");
        uam.user("lookalike", "Look", "l@x.co", "FRANCHISE_OWNERSHIP_AUDITOR");
        uam.member(A, "scoped");
        uam.member(A, "lookalike");

        assertThat(service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), "scoped", null, null, null)).ownerUserId())
                .isEqualTo("scoped");
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), "lookalike", null, null, null)))
                .hasMessageContaining("not a franchise owner yet");
    }

    @Test
    void aFailedWelcomeNeverUndoesTheFranchise() {
        notifier.failWelcome = true;

        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5));

        assertThat(service.listAll(A)).extracting(FranchiseView::unitId).containsExactly(franchise.unitId());
    }

    @Test
    void openingIsRefusedForBadTermsUnknownApplicationsAndMissingOwnerDetails() {
        assertThatThrownBy(() -> open(A, "o@x.co")).hasMessageContaining("at least one application");
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(null, null, "o@x.co", "O", null))).hasMessageContaining("at least one");
        assertThatThrownBy(() -> open(A, "o@x.co", terms("NOPE", 5))).hasMessageContaining("Unknown application: NOPE");
        assertThatThrownBy(() -> open(A, "o@x.co", terms(MATRI, 0))).hasMessageContaining("between 1 and");
        assertThatThrownBy(() -> open(A, "o@x.co", new ApplicationTerms(MATRI, 5, new BigDecimal("-1")))).hasMessageContaining("zero or more");
        assertThatThrownBy(() -> open(A, "o@x.co", new ApplicationTerms(MATRI, 5, null))).hasMessageContaining("zero or more");
        assertThatThrownBy(() -> open(A, "o@x.co", new ApplicationTerms(MATRI, 5, BigDecimal.TEN, "ZZZ9"))).hasMessageContaining("Unknown currency");
        assertThatThrownBy(() -> open(A, "o@x.co", terms(MATRI, 5), terms("matrimony", 6))).hasMessageContaining("listed twice");
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), null, " ", "O", null))).hasMessageContaining("Owner email is required");
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(terms(MATRI, 5)), null, "n@x.co", " ", null))).hasMessageContaining("Owner name is required");
        List<ApplicationTerms> tooMany = java.util.stream.IntStream.range(0, 21).mapToObj(i -> terms("A" + i, 1)).toList();
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(tooMany, null, "o@x.co", "O", null))).hasMessageContaining("at most 20");
        assertThatThrownBy(() -> service.create(A, ADMIN, new CreateFranchiseCommand(java.util.Arrays.asList((ApplicationTerms) null), null, "o@x.co", "O", null)))
                .hasMessageContaining("Application is required");
        assertThat(service.listAll(A)).isEmpty();
    }

    @Test
    void aCurrencyNamedInTheTermsIsKeptUpperCased() {
        FranchiseView franchise = open(A, "o@x.co", new ApplicationTerms(MATRI, 5, BigDecimal.TEN, "usd"));

        assertThat(franchise.application(MATRI).orElseThrow().currency()).isEqualTo("USD");
    }

    @Test
    void whenUamIsDownOpeningFailsWithTheOutageAndCreatesNothing() {
        uam.down = true;

        assertThatThrownBy(() -> open(A, "o@x.co", terms(MATRI, 5))).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(store.list(A, null)).isEmpty();
    }

    // ---- applications ---------------------------------------------------------------------------

    @Test
    void anApplicationCanBeAddedOnceAndItsLimitAndFeeChangedButNotBelowThePlacesInUse() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        String owner = franchise.ownerUserId();

        FranchiseView withRide = service.addApplication(A, ADMIN, franchise.unitId(), terms("ride", 10));
        assertThat(withRide.applications()).extracting(a -> a.applicationCode()).containsExactly(MATRI, RIDE);
        assertThat(uam.roles).contains("FRANCHISE_OWNER_RIDE", "FRANCHISE_AGENT_RIDE");
        assertThat(uam.usersById.get(owner).roles()).containsExactlyInAnyOrder("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_OWNER_RIDE");
        assertThatThrownBy(() -> service.addApplication(A, ADMIN, franchise.unitId(), terms(RIDE, 3))).hasMessageContaining("already has RIDE");
        assertThatThrownBy(() -> service.addApplication(A, ADMIN, "missing", terms(RIDE, 3))).hasMessageContaining("Franchise not found");

        service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Bina", "bina@x.co", null));
        assertThatThrownBy(() -> service.updateApplication(A, franchise.unitId(), new ApplicationTerms(MATRI, 1, BigDecimal.TEN)))
                .hasMessageContaining("cannot be lower than that");
        FranchiseView raised = service.updateApplication(A, franchise.unitId(), new ApplicationTerms(MATRI, 4, new BigDecimal("5")));
        assertThat(raised.application(MATRI).orElseThrow().agentLimit()).isEqualTo(4);
        assertThat(raised.application(MATRI).orElseThrow().fee()).isEqualByComparingTo("5.00");
        assertThatThrownBy(() -> service.updateApplication(A, franchise.unitId(), new ApplicationTerms("FOOD", 4, BigDecimal.TEN)))
                .hasMessageContaining("does not have FOOD");
        assertThatThrownBy(() -> service.updateApplication(A, "missing", new ApplicationTerms(MATRI, 4, BigDecimal.TEN))).hasMessageContaining("Franchise not found");
    }

    @Test
    void anotherOrganizationCannotChangeAFranchise() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));

        assertThatThrownBy(() -> service.updateApplication(B, franchise.unitId(), new ApplicationTerms(MATRI, 9, BigDecimal.TEN)))
                .hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.addApplication(B, ADMIN, franchise.unitId(), terms(RIDE, 9))).hasMessageContaining("Franchise not found");
        assertThat(store.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().agentLimit()).isEqualTo(2);
    }

    // ---- reading ----------------------------------------------------------------------------------

    @Test
    void myFranchisesAreTheOnesIOwnAndAFranchiseIsFoundByItsCodeInItsOwnOrganizationOnly() {
        FranchiseView mine = open(A, "o1@x.co", terms(MATRI, 2));
        open(A, "o2@x.co", terms(MATRI, 2));

        assertThat(service.listMine(A, mine.ownerUserId())).extracting(FranchiseView::unitId).containsExactly(mine.unitId());
        assertThat(service.byCode(A, " rbm-00001 ")).map(FranchiseView::unitId).contains(mine.unitId());
        assertThat(service.byCode(B, "RBM-00001")).isEmpty();
        assertThat(service.byCode(A, " ")).isEmpty();
        assertThat(service.byCode(A, null)).isEmpty();
        assertThatThrownBy(() -> service.listMine(A, " ")).hasMessageContaining("Caller is required");
    }

    @Test
    void theClaimOfAUserIsTheirOwnedFranchisesPlusTheOnesTheyWorkForOfThatOrganizationOnly() {
        FranchiseView first = open(A, "o1@x.co", terms(MATRI, 2));
        FranchiseView second = open(A, "o2@x.co", terms(MATRI, 2));
        service.addAgent(A, second.ownerUserId(), second.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        String agent = service.agents(A, second.ownerUserId(), second.unitId()).get(0).userId();

        assertThat(service.franchiseIdsOf(A, first.ownerUserId())).containsExactly(first.unitId());
        assertThat(service.franchiseIdsOf(A, agent)).containsExactly(second.unitId());
        assertThat(service.franchiseIdsOf(B, agent)).isEmpty();
        assertThatThrownBy(() -> service.franchiseIdsOf(A, null)).hasMessageContaining("User is required");
    }

    // ---- agent wallet allocation --------------------------------------------------------------------

    /** Records the wallet calls instead of making them; fails the next N calls when asked to. */
    private static final class RecordingWallet implements com.railcab.franchise.domain.commission.WalletPosting {
        final List<String> credited = new java.util.ArrayList<>();
        int failNext;

        @Override
        public void creditShares(String tenantId, String appCode, String franchiseId, String eventId, List<Share> shares) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void creditAgentAllocation(String tenantId, String appCode, String franchiseId, String memberId, String agentUserId, BigDecimal amount) {
            if (failNext > 0) {
                failNext--;
                throw new IllegalStateException("wallet down");
            }
            credited.add(tenantId + "|" + appCode + "|" + memberId + "|" + agentUserId + "|" + amount.toPlainString());
        }
    }

    private com.railcab.franchise.application.AgentWalletService agentWallet(RecordingWallet wallet, java.time.Clock clock) {
        return new com.railcab.franchise.application.AgentWalletService(new JdbcAgentWalletAllocationStore(db.jdbc()), wallet,
                com.railcab.franchise.domain.wallet.AgentWalletPolicy.DEFAULT, clock);
    }

    private FranchiseService withWallet(com.railcab.franchise.application.AgentWalletService allocations) {
        return new FranchiseService(store, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), db.transaction(),
                notifier, meters, null, null, allocations);
    }

    private List<java.util.Map<String, Object>> allocations() {
        return db.jdbc().getJdbcTemplate().queryForList(
                "select tenant_id, member_id, agent_user_id, application_code, amount, currency, status, attempts from agent_wallet_allocation order by created_at, id");
    }

    @Test
    void aNewAgentGetsTwiceTheFeeSharedOverThePlacesRecordedWithTheMembershipThenCreditedOnce() {
        RecordingWallet wallet = new RecordingWallet();
        var allocations = agentWallet(wallet, PostgresTestDatabase.CLOCK);
        FranchiseService withWallet = withWallet(allocations);
        FranchiseView franchise = open(A, "o@x.co", new ApplicationTerms(MATRI, 3, new BigDecimal("100000")));

        AgentView agent = withWallet.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThat(allocations()).singleElement().satisfies(row -> {
            assertThat(row).containsEntry("member_id", agent.employeeId()).containsEntry("agent_user_id", agent.userId())
                    .containsEntry("application_code", MATRI).containsEntry("currency", "INR").containsEntry("status", "PENDING");
            assertThat((BigDecimal) row.get("amount")).as("200000 / 3 places, rounded down to the paisa").isEqualByComparingTo("66666.66");
        });

        assertThat(allocations.deliverDue(10, java.time.Duration.ofMinutes(1))).isEqualTo(1);
        assertThat(wallet.credited).containsExactly(A + "|" + MATRI + "|" + agent.employeeId() + "|" + agent.userId() + "|66666.66");
        assertThat(allocations()).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "CREDITED"));
        assertThat(allocations.deliverDue(10, java.time.Duration.ofMinutes(1))).as("never credited twice").isZero();
    }

    @Test
    void anAdministratorsAddGetsTheShareTooAndAFailedCreditStaysPendingAndIsRetriedLater() {
        RecordingWallet wallet = new RecordingWallet();
        wallet.failNext = 1;
        java.time.Instant start = PostgresTestDatabase.CLOCK.instant();
        java.util.concurrent.atomic.AtomicReference<java.time.Instant> now = new java.util.concurrent.atomic.AtomicReference<>(start);
        java.time.Clock moving = new java.time.Clock() {
            @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public java.time.Instant instant() { return now.get(); }
        };
        var allocations = agentWallet(wallet, moving);
        FranchiseView franchise = open(A, "o@x.co", new ApplicationTerms(MATRI, 4, new BigDecimal("1000")));
        withWallet(allocations).addAgentAsAdmin(A, ADMIN, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThat(allocations.deliverDue(10, java.time.Duration.ofMinutes(1))).isZero();
        assertThat(allocations()).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "PENDING").containsEntry("attempts", 1));
        assertThat(allocations.deliverDue(10, java.time.Duration.ofMinutes(1))).as("not due again yet").isZero();

        now.set(start.plus(java.time.Duration.ofMinutes(2)));
        assertThat(allocations.deliverDue(10, java.time.Duration.ofMinutes(1))).isEqualTo(1);
        assertThat(wallet.credited).singleElement().satisfies(line -> assertThat(line).endsWith("|500.00"));
    }

    @Test
    void noShareIsRecordedWithoutAFeeAndEachOrganizationKeepsItsOwnAllocations() {
        RecordingWallet wallet = new RecordingWallet();
        var allocations = agentWallet(wallet, PostgresTestDatabase.CLOCK);
        FranchiseService withWallet = withWallet(allocations);
        FranchiseView free = open(A, "free@x.co", new ApplicationTerms(MATRI, 2, BigDecimal.ZERO));
        withWallet.addAgent(A, free.ownerUserId(), free.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        assertThat(allocations()).as("a franchise with no fee gives no wallet money").isEmpty();

        FranchiseView inA = open(A, "a@x.co", new ApplicationTerms(MATRI, 1, new BigDecimal("10")));
        FranchiseView inB = open(B, "b@x.co", new ApplicationTerms(MATRI, 1, new BigDecimal("30")));
        withWallet.addAgent(A, inA.ownerUserId(), inA.unitId(), new AddAgentCommand(MATRI, "Ravi", "ravi@x.co", null));
        withWallet.addAgent(B, inB.ownerUserId(), inB.unitId(), new AddAgentCommand(MATRI, "Bina", "bina@x.co", null));

        assertThat(allocations()).extracting(row -> row.get("tenant_id") + ":" + ((BigDecimal) row.get("amount")).toPlainString())
                .containsExactlyInAnyOrder(A + ":20.00", B + ":60.00");
        allocations.deliverDue(10, java.time.Duration.ofMinutes(1));
        assertThat(wallet.credited).extracting(line -> line.substring(0, line.indexOf('|')) + line.substring(line.lastIndexOf('|')))
                .as("each credit goes to its own organization's wallet").containsExactlyInAnyOrder(A + "|20.00", B + "|60.00");
    }

    @Test
    void theStoreKeepsOneAllocationPerMembershipAndAClaimIsLeasedToOneInstance() {
        JdbcAgentWalletAllocationStore allocationStore = new JdbcAgentWalletAllocationStore(db.jdbc());
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 3));
        java.time.Instant now = PostgresTestDatabase.CLOCK.instant();
        var allocation = new com.railcab.franchise.domain.wallet.AgentWalletAllocationStore.Allocation("al-1", A, franchise.unitId(), "m-1", "u-1",
                MATRI, new BigDecimal("10.00"), "INR", 0);
        allocationStore.record(allocation, now);
        allocationStore.record(new com.railcab.franchise.domain.wallet.AgentWalletAllocationStore.Allocation("al-2", A, franchise.unitId(), "m-1", "u-1",
                MATRI, new BigDecimal("99.00"), "INR", 0), now);
        assertThat(allocations()).as("a second allocation for the same membership is ignored").singleElement()
                .satisfies(row -> assertThat((BigDecimal) row.get("amount")).isEqualByComparingTo("10.00"));

        assertThat(allocationStore.claimDue(10, now, java.time.Duration.ofMinutes(1))).extracting(a -> a.id()).containsExactly("al-1");
        assertThat(allocationStore.claimDue(10, now, java.time.Duration.ofMinutes(1))).as("leased to the first claimer").isEmpty();
        assertThat(allocationStore.claimDue(10, now.plus(java.time.Duration.ofMinutes(2)), java.time.Duration.ofMinutes(1)))
                .as("free again once the lease runs out").hasSize(1);

        allocationStore.markCredited(B, "al-1", now);
        assertThat(allocations()).as("another organization cannot mark it").singleElement().satisfies(row -> assertThat(row).containsEntry("status", "PENDING"));
        allocationStore.markCredited(A, "al-1", now);
        assertThat(allocations()).singleElement().satisfies(row -> assertThat(row).containsEntry("status", "CREDITED"));
    }

    // ---- agents -------------------------------------------------------------------------------------

    @Test
    void anOwnerAddsAnAgentWhoGetsALoginTheApplicationAndAWelcome() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        String owner = franchise.ownerUserId();

        AgentView agent = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand("matrimony", "  Asha ", " Asha@X.co ", "98"));

        assertThat(agent.fullName()).isEqualTo("Asha");
        assertThat(agent.email()).isEqualTo("asha@x.co");
        assertThat(agent.phone()).isEqualTo("98");
        assertThat(agent.applicationCode()).isEqualTo(MATRI);
        assertThat(agent.roleCode()).isEqualTo("FRANCHISE_AGENT_MATRIMONY");
        assertThat(uam.usersById.get(agent.userId()).roles()).containsExactly("FRANCHISE_AGENT_MATRIMONY");
        assertThat(service.agents(A, owner, franchise.unitId())).extracting(AgentView::userId).containsExactly(agent.userId());
        assertThat(store.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().agentCount()).isEqualTo(1);
        assertThat(notifier.welcomes).hasSize(2);
        assertThat(notifier.welcomes.get(1)).satisfies(w -> {
            assertThat(w.owner()).isFalse();
            assertThat(w.email()).isEqualTo("asha@x.co");
            assertThat(w.applicationCodes()).containsExactly(MATRI);
            assertThat(w.triggeringUserId()).isEqualTo(owner);
        });
    }

    @Test
    void onlyTheOwnerCanSeeOrAddAgents() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));

        assertThatThrownBy(() -> service.addAgent(A, "intruder", franchise.unitId(), new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .isInstanceOf(FranchiseException.class).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        assertThatThrownBy(() -> service.agents(A, "intruder", franchise.unitId())).hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.agents(A, null, franchise.unitId())).hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.agents(A, franchise.ownerUserId(), "missing")).hasMessageContaining("Franchise not found");
        assertThat(uam.createdLogins).containsExactly("o@x.co");
    }

    // ---- status, admin read, removing agents ----------------------------------------------------

    private static FranchiseException.Kind kindOf(Throwable e) {
        return ((FranchiseException) e).kind();
    }

    @Test
    void theAdministratorListSeesEveryStatusWithTheOwnerNameAndOpeningTimeAndNoOtherOrganization() {
        FranchiseView active = open(A, "o1@x.co", terms(MATRI, 2));
        FranchiseView suspended = open(A, "o2@x.co", terms(MATRI, 2));
        open(B, "o3@x.co", terms(MATRI, 2));
        service.setStatus(A, ADMIN, suspended.unitId(), "suspended");

        List<FranchiseView> all = service.listAll(A);

        assertThat(all).extracting(FranchiseView::status).containsExactly("ACTIVE", "SUSPENDED");
        assertThat(all).extracting(FranchiseView::ownerName).containsExactly("Owner o1@x.co", "Owner o2@x.co");
        assertThat(all).extracting(FranchiseView::ownerEmail).containsExactly("o1@x.co", "o2@x.co");
        assertThat(all).extracting(FranchiseView::createdAt).containsOnly(PostgresTestDatabase.NOW);
        assertThat(service.listMine(A, suspended.ownerUserId())).as("a suspended franchise is not the owner's active one").isEmpty();
        assertThat(service.listMine(A, active.ownerUserId())).hasSize(1);
    }

    @Test
    void anAdministratorGetsAnyFranchiseOfTheOrganizationButNotAnotherOrganizationsOrAMissingOne() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        service.setStatus(A, ADMIN, franchise.unitId(), "CLOSED");

        assertThat(service.get(A, franchise.unitId())).satisfies(f -> {
            assertThat(f.status()).isEqualTo("CLOSED");
            assertThat(f.ownerName()).isEqualTo("Owner o@x.co");
        });
        assertThatThrownBy(() -> service.get(B, franchise.unitId())).satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> service.get(A, "missing")).satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }

    @Test
    void aFranchiseCanBeSuspendedAndReactivatedButNeverReopenedOnceClosed() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        String owner = franchise.ownerUserId();

        assertThat(service.setStatus(A, ADMIN, franchise.unitId(), "suspended").status()).isEqualTo("SUSPENDED");
        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .as("a suspended franchise adds no agents").satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThat(service.franchiseIdsOf(A, owner)).isEmpty();
        assertThat(service.setStatus(A, ADMIN, franchise.unitId(), "Active").status()).isEqualTo("ACTIVE");
        assertThat(service.setStatus(A, ADMIN, franchise.unitId(), "ACTIVE").status()).as("the same status again changes nothing").isEqualTo("ACTIVE");
        assertThat(service.setStatus(A, ADMIN, franchise.unitId(), "CLOSED").status()).isEqualTo("CLOSED");
        assertThatThrownBy(() -> service.setStatus(A, ADMIN, franchise.unitId(), "ACTIVE")).satisfies(e -> {
            assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.CONFLICT);
            assertThat(e).hasMessageContaining("cannot be reopened");
        });
        assertThat(service.setStatus(A, ADMIN, franchise.unitId(), "closed").status()).as("closing a closed one is not an error").isEqualTo("CLOSED");
    }

    @Test
    void aBadStatusAnOtherOrganizationAndAMissingFranchiseAreRefusedAndNothingChanges() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));

        assertThatThrownBy(() -> service.setStatus(A, ADMIN, franchise.unitId(), "DELETED")).satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> service.setStatus(A, ADMIN, franchise.unitId(), " ")).satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> service.setStatus(B, ADMIN, franchise.unitId(), "SUSPENDED")).satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> service.setStatus(A, ADMIN, "missing", "SUSPENDED")).satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThat(service.get(A, franchise.unitId()).status()).isEqualTo("ACTIVE");
    }

    @Test
    void anOwnerRemovesAnAgentWhichFreesThePlaceAndTheSamePersonCanBePlacedAgain() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();
        AgentView agent = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Ravi", "ravi@x.co", null)))
                .hasMessageContaining("limit of 1");

        service.removeAgent(A, owner, franchise.unitId(), agent.employeeId());

        assertThat(service.agents(A, owner, franchise.unitId())).isEmpty();
        assertThat(store.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().agentCount()).isZero();
        assertThat(store.hasAgent(A, franchise.unitId(), MATRI, agent.userId())).isFalse();
        assertThat(store.wasPlacedIn(A, franchise.unitId(), agent.userId())).as("what they earned stays payable").isTrue();
        AgentView again = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        assertThat(again.userId()).isEqualTo(agent.userId());
        assertThat(service.agents(A, owner, franchise.unitId())).hasSize(1);
    }

    @Test
    void onlyTheOwnerCanRemoveAnAgentAndOnlyAnActiveAgentOfThatFranchise() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 3));
        FranchiseView other = open(A, "p@x.co", terms(MATRI, 3));
        String owner = franchise.ownerUserId();
        AgentView agent = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThatThrownBy(() -> service.removeAgent(A, "intruder", franchise.unitId(), agent.employeeId())).hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.removeAgent(A, other.ownerUserId(), other.unitId(), agent.employeeId()))
                .as("an agent of another franchise").hasMessageContaining("Agent not found");
        assertThatThrownBy(() -> service.removeAgent(B, owner, franchise.unitId(), agent.employeeId())).hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.removeAgent(A, owner, franchise.unitId(), "missing")).hasMessageContaining("Agent not found");
        service.removeAgent(A, owner, franchise.unitId(), agent.employeeId());
        assertThatThrownBy(() -> service.removeAgent(A, owner, franchise.unitId(), agent.employeeId())).as("already removed").hasMessageContaining("Agent not found");
    }

    @Test
    void anAdministratorAddsAndRemovesAnAgentOfAnyFranchiseOfTheOrganization() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();

        AgentView agent = service.addAgentAsAdmin(A, ADMIN, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "Asha@X.co", null));

        assertThat(agent.email()).isEqualTo("asha@x.co");
        assertThat(agent.roleCode()).isEqualTo("FRANCHISE_AGENT_MATRIMONY");
        assertThat(service.agents(A, owner, franchise.unitId())).as("the owner sees the agent the administrator added")
                .extracting(AgentView::userId).containsExactly(agent.userId());
        assertThat(notifier.welcomes.get(notifier.welcomes.size() - 1).triggeringUserId()).as("traced to the administrator").isEqualTo(ADMIN);
        assertThatThrownBy(() -> service.addAgentAsAdmin(A, ADMIN, franchise.unitId(), new AddAgentCommand(MATRI, "Ravi", "ravi@x.co", null)))
                .as("the place limit holds for an administrator too").hasMessageContaining("limit of 1");

        service.removeAgentAsAdmin(A, ADMIN, franchise.unitId(), agent.employeeId());

        assertThat(service.agents(A, owner, franchise.unitId())).isEmpty();
        assertThat(store.wasPlacedIn(A, franchise.unitId(), agent.userId())).as("what they earned stays payable").isTrue();
        assertThatThrownBy(() -> service.removeAgentAsAdmin(A, ADMIN, franchise.unitId(), agent.employeeId()))
                .as("already removed").hasMessageContaining("Agent not found");
    }

    @Test
    void anAdministratorCannotReachAnotherOrganizationsOrAClosedOrAMissingFranchise() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 3));
        AgentView agent = service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThatThrownBy(() -> service.addAgentAsAdmin(B, "admin-b", franchise.unitId(), new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .as("organization B cannot add to A's franchise").satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> service.removeAgentAsAdmin(B, "admin-b", franchise.unitId(), agent.employeeId()))
                .as("organization B cannot remove A's agent").hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.addAgentAsAdmin(A, ADMIN, "missing", new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.addAgentAsAdmin(A, ADMIN, " ", new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .hasMessageContaining("Franchise is required");
        assertThatThrownBy(() -> service.addAgentAsAdmin(A, ADMIN, franchise.unitId(), new AddAgentCommand(RIDE, "X", "x@x.co", null)))
                .hasMessageContaining("does not have the application");

        service.setStatus(A, ADMIN, franchise.unitId(), "CLOSED");
        assertThatThrownBy(() -> service.addAgentAsAdmin(A, ADMIN, franchise.unitId(), new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .as("a closed franchise takes no agents").hasMessageContaining("Franchise not found");
        assertThat(uam.createdLogins).doesNotContain("x@x.co");
    }

    @Test
    void anAdministratorSeesTheMembersOfASuspendedFranchiseAndNotOfAnotherOrganizations() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 3));
        service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        service.setStatus(A, ADMIN, franchise.unitId(), "SUSPENDED");
        var members = new com.railcab.franchise.application.MemberQueryService(store);

        var list = members.membersAsAdmin(A, franchise.unitId(), "matrimony", new com.railcab.franchise.domain.Paging.Query(0, 20));

        assertThat(list.members().items()).extracting(m -> m.fullName()).contains("Asha");
        assertThat(list.applications()).hasSize(1);
        assertThatThrownBy(() -> members.membersAsAdmin(B, franchise.unitId(), null, new com.railcab.franchise.domain.Paging.Query(0, 20)))
                .satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> members.members(A, franchise.ownerUserId(), franchise.unitId(), null, new com.railcab.franchise.domain.Paging.Query(0, 20)))
                .as("the owner's own list still needs an active franchise").satisfies(e -> assertThat(kindOf(e)).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }

    @Test
    void anOwnerOfAnotherOrganizationCannotReachTheFranchise() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));

        assertThatThrownBy(() -> service.agents(B, franchise.ownerUserId(), franchise.unitId())).hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.addAgent(B, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                .hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.requestMoreAgents(B, franchise.ownerUserId(), franchise.unitId(), MATRI, 1, null)).hasMessageContaining("Franchise not found");
    }

    @Test
    void theLastPlaceCannotBeTakenTwiceByParallelAdds() throws Exception {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 3));
        String owner = franchise.ownerUserId();
        int callers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        try {
            List<Callable<Void>> calls = new ArrayList<>();
            for (int i = 0; i < callers; i++) {
                String email = "agent" + i + "@x.co";
                calls.add(() -> {
                    go.await();
                    try {
                        service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Agent", email, null));
                        accepted.incrementAndGet();
                    } catch (FranchiseException e) {
                        assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
                        refused.incrementAndGet();
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = new ArrayList<>();
            for (Callable<Void> call : calls) {
                futures.add(pool.submit(call));
            }
            go.countDown();
            for (Future<Void> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(accepted.get()).isEqualTo(3);
        assertThat(refused.get()).isEqualTo(callers - 3);
        assertThat(service.agents(A, owner, franchise.unitId())).hasSize(3);
        assertThat(store.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().agentCount()).isEqualTo(3);
    }

    @Test
    void whenTheLimitIsReachedTheNextAgentIsRefusedBeforeAnyLoginIsMadeAndRemovingNothingFreesNoPlace() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();
        service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        int loginsBefore = uam.createdLogins.size();

        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Bina", "bina@x.co", null)))
                .hasMessageContaining("limit of 1 agents for MATRIMONY");
        assertThat(uam.createdLogins).hasSize(loginsBefore);
    }

    @Test
    void aPersonCanWorkForSeveralApplicationsOfTheSameFranchiseUsingOnePlaceOfEach() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1), terms(RIDE, 1));
        String owner = franchise.ownerUserId();

        AgentView one = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        AgentView two = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(RIDE, "Asha", "asha@x.co", null));

        assertThat(two.userId()).isEqualTo(one.userId());
        assertThat(uam.createdLogins.stream().filter("asha@x.co"::equals)).hasSize(1);
        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(RIDE, "Asha", "asha@x.co", null)))
                .hasMessageContaining("limit of 1");
    }

    @Test
    void thePersonAlreadyAnAgentForThatApplicationIsRefusedEvenWithFreePlaces() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5));
        String owner = franchise.ownerUserId();
        service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .hasMessageContaining("already an agent of this franchise for MATRIMONY");
    }

    @Test
    void aLoginThatBelongsToSomeoneWhoIsNotAFranchiseAgentCannotBeTakenOver() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5));
        String owner = franchise.ownerUserId();
        uam.user("cust-1", "Customer", "cust@x.co", "CUSTOMER");
        uam.member(A, "cust-1");
        uam.emailsInUse.add("hidden@x.co");

        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "C", "cust@x.co", null)))
                .hasMessageContaining("not a franchise agent's");
        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "H", "hidden@x.co", null)))
                .hasMessageContaining("not a franchise agent's");
        uam.user("agent-x", "Agent X", "agentx@x.co", "FRANCHISE_AGENT");
        uam.emailsInUse.add("agentx@x.co"); // an agent of another organization: invisible to this one, but the email is taken
        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "AX", "agentx@x.co", null)))
                .hasMessageContaining("not a franchise agent's");
    }

    @Test
    void anAgentOfAnotherFranchiseOfTheSameOrganizationIsReusedWithoutANewLogin() {
        FranchiseView first = open(A, "o1@x.co", terms(MATRI, 5));
        FranchiseView second = open(A, "o2@x.co", terms(MATRI, 5));
        AgentView agent = service.addAgent(A, first.ownerUserId(), first.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        AgentView again = service.addAgent(A, second.ownerUserId(), second.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThat(again.userId()).isEqualTo(agent.userId());
        assertThat(service.franchiseIdsOf(A, agent.userId())).containsExactlyInAnyOrder(first.unitId(), second.unitId());
    }

    @Test
    void anAgentGetsTheAgentRoleOfTheApplicationTheyWereAddedForAndAReusedLoginGetsTheNextOne() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5), terms(RIDE, 5));
        String owner = franchise.ownerUserId();

        AgentView matri = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "A", "a@x.co", null));
        AgentView ride = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(RIDE, "A", "a@x.co", null));

        assertThat(matri.roleCode()).isEqualTo("FRANCHISE_AGENT_MATRIMONY");
        assertThat(ride.roleCode()).isEqualTo("FRANCHISE_AGENT_RIDE");
        assertThat(ride.userId()).isEqualTo(matri.userId());
        assertThat(uam.usersById.get(matri.userId()).roles()).containsExactlyInAnyOrder("FRANCHISE_AGENT_MATRIMONY", "FRANCHISE_AGENT_RIDE");
    }

    @Test
    void anAgentOfTheFirstReleaseWithTheGenericRoleCanBeReusedAndKeepsIt() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5));
        uam.user("old-agent", "Old", "old@x.co", "FRANCHISE_AGENT");
        uam.member(A, "old-agent");

        AgentView agent = service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Old", "old@x.co", null));

        assertThat(agent.userId()).isEqualTo("old-agent");
        assertThat(uam.usersById.get("old-agent").roles()).containsExactlyInAnyOrder("FRANCHISE_AGENT", "FRANCHISE_AGENT_MATRIMONY");
        assertThat(uam.createdLogins).containsExactly("o@x.co");
    }

    @Test
    void aLoginWithOnlyALookAlikeRoleIsNotTakenAsAnAgent() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5));
        uam.user("la", "Look", "la@x.co", "FRANCHISE_AGENTS_AUDITOR");
        uam.member(A, "la");

        assertThatThrownBy(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "L", "la@x.co", null)))
                .hasMessageContaining("not a franchise agent's");
    }

    @Test
    void anAgentForAnApplicationTheFranchiseDoesNotHaveIsRefused() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 5));

        assertThatThrownBy(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(RIDE, "A", "a@x.co", null)))
                .hasMessageContaining("does not have the application RIDE");
        assertThatThrownBy(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(" ", "A", "a@x.co", null)))
                .hasMessageContaining("Application is required");
        assertThatThrownBy(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, " ", "a@x.co", null)))
                .hasMessageContaining("Name is required");
        assertThatThrownBy(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "A", null, null)))
                .hasMessageContaining("Email is required");
    }

    @Test
    void ifAccessCannotBeGrantedTheAgentDoesNotKeepAPlaceAndTheErrorIsTheOutage() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();
        store.failConfirm = true;

        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .isInstanceOf(DownstreamUnavailableException.class);

        assertThat(service.agents(A, owner, franchise.unitId())).isEmpty();
        store.failConfirm = false;
        // the place is free again and the login made for the failed attempt was removed, so the same person is added with a fresh one
        AgentView retry = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        assertThat(retry.applicationCode()).isEqualTo(MATRI);
        assertThat(uam.deletedLogins).hasSize(1);
        assertThat(uam.usersById.values().stream().filter(u -> "asha@x.co".equals(u.email()))).hasSize(1);
        assertThat(notifier.welcomes.stream().filter(w -> !w.owner())).hasSize(1);
    }

    @Test
    void aFailedWelcomeToAnAgentKeepsTheAgent() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        notifier.failWelcome = true;

        AgentView agent = service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThat(service.agents(A, franchise.ownerUserId(), franchise.unitId())).extracting(AgentView::userId).containsExactly(agent.userId());
    }

    // ---- more agents ----------------------------------------------------------------------------------

    @Test
    void anOwnerAsksForMorePlacesAndTheAdministratorIsToldWithTheCurrentLimit() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        uam.user(franchise.ownerUserId(), "Owner Name", "o@x.co");

        service.requestMoreAgents(A, franchise.ownerUserId(), franchise.unitId(), "matrimony", 5, "  busy season ");

        assertThat(notifier.requests).singleElement().satisfies(r -> {
            assertThat(r.franchiseCode()).isEqualTo("RBM-00001");
            assertThat(r.franchiseId()).isEqualTo(franchise.unitId());
            assertThat(r.applicationCode()).isEqualTo(MATRI);
            assertThat(r.requestedAgents()).isEqualTo(5);
            assertThat(r.currentLimit()).isEqualTo(2);
            assertThat(r.note()).isEqualTo("busy season");
            assertThat(r.ownerName()).isEqualTo("Owner Name");
            assertThat(r.ownerEmail()).isEqualTo("o@x.co");
            assertThat(r.triggeringUserId()).isEqualTo(franchise.ownerUserId());
            assertThat(r.tenantId()).isEqualTo(A);
        });
    }

    @Test
    void theRequestFallsBackToTheUserIdWhenUamKnowsNoNameAndIsRefusedWhenThereIsNobodyToTell() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        uam.usersById.remove(franchise.ownerUserId());

        service.requestMoreAgents(A, franchise.ownerUserId(), franchise.unitId(), MATRI, 1, null);
        assertThat(notifier.requests.get(0).ownerName()).isEqualTo(franchise.ownerUserId());
        assertThat(notifier.requests.get(0).ownerEmail()).isEmpty();
        assertThat(notifier.requests.get(0).note()).isEmpty();

        notifier.someoneToTell = false;
        assertThatThrownBy(() -> service.requestMoreAgents(A, franchise.ownerUserId(), franchise.unitId(), MATRI, 1, null))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("No administrator email");
    }

    @Test
    void theRequestIsCheckedForSizeOwnerAndApplication() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));
        String owner = franchise.ownerUserId();

        assertThatThrownBy(() -> service.requestMoreAgents(A, owner, franchise.unitId(), MATRI, 0, null)).hasMessageContaining("between 1 and");
        assertThatThrownBy(() -> service.requestMoreAgents(A, owner, franchise.unitId(), MATRI, 100_001, null)).hasMessageContaining("between 1 and");
        assertThatThrownBy(() -> service.requestMoreAgents(A, "intruder", franchise.unitId(), MATRI, 1, null)).hasMessageContaining("Franchise not found");
        assertThatThrownBy(() -> service.requestMoreAgents(A, owner, franchise.unitId(), RIDE, 1, null)).hasMessageContaining("does not have the application RIDE");
        assertThatThrownBy(() -> service.requestMoreAgents(A, owner, franchise.unitId(), null, 1, null)).hasMessageContaining("Application is required");
        assertThat(notifier.requests).isEmpty();
    }

    // ---- reservation: no orphan logins ----------------------------------------------------------------

    private int rows(String status) {
        Integer count = db.jdbc().getJdbcTemplate().queryForObject("select count(*) from franchise_member where status = ?", Integer.class, status);
        return count == null ? 0 : count;
    }

    private boolean loginExistsFor(String email) {
        return uam.usersById.values().stream().anyMatch(u -> email.equalsIgnoreCase(u.email()));
    }

    @Test
    void parallelAddsForTheLastPlacesSucceedExactlyForTheFreePlacesAndTheLosersLeaveNoLoginBehind() throws Exception {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 3));
        String owner = franchise.ownerUserId();
        service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "First", "first@x.co", null));
        int contenders = 8;
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<AgentView>> results = new ArrayList<>();
        int won = 0;
        try {
            for (int i = 0; i < contenders; i++) {
                String email = "racer" + i + "@x.co";
                results.add(pool.submit(() -> {
                    go.await();
                    return service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Racer", email, null));
                }));
            }
            go.countDown();
            for (Future<AgentView> result : results) {
                try {
                    result.get();
                    won++;
                } catch (java.util.concurrent.ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(FranchiseException.class).hasMessageContaining("limit of 3");
                }
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(won).isEqualTo(2);
        assertThat(service.agents(A, owner, franchise.unitId())).hasSize(3);
        assertThat(rows("PENDING")).isZero();
        assertThat(uam.loginsCreated.get()).as("owner, first agent and the two winners; the losers never reached UAM").isEqualTo(4);
        assertThat(uam.usersById.values().stream().filter(u -> u.email().startsWith("racer"))).hasSize(2);
    }

    @Test
    void whenGrantingAccessFailsThePlaceIsGivenBackAndTheLoginMadeForThisCallIsRemoved() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();
        store.failConfirm = true;

        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .isInstanceOf(DownstreamUnavailableException.class);

        assertThat(loginExistsFor("asha@x.co")).as("no orphan login").isFalse();
        assertThat(uam.deletedLogins).hasSize(1);
        assertThat(rows("PENDING")).isZero();
        assertThat(store.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().agentCount()).isZero();
        store.failConfirm = false;
        assertThat(service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)).email()).isEqualTo("asha@x.co");
        assertThat(meters.find("franchise_onboarding_cleanup_failures_total").counters()).isEmpty();
    }

    @Test
    void whenCreatingTheLoginFailsThePlaceIsGivenBackAndNothingIsDeleted() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        uam.failCreates = true;

        assertThatThrownBy(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .isInstanceOf(DownstreamUnavailableException.class);

        assertThat(rows("PENDING")).isZero();
        assertThat(uam.deletedLogins).isEmpty();
    }

    @Test
    void aFailedCleanupIsLoggedCountedAndRepeatingTheAddReusesTheLeftoverLogin() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();
        store.failConfirm = true;
        uam.failDeletes = true;

        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .as("the caller still sees the original error").isInstanceOf(DownstreamUnavailableException.class);

        assertThat(meters.find("franchise_onboarding_cleanup_failures_total").tag("what", "login").counter().count()).isEqualTo(1.0);
        assertThat(rows("PENDING")).isZero();
        assertThat(loginExistsFor("asha@x.co")).isTrue();
        store.failConfirm = false;
        uam.failDeletes = false;
        int created = uam.loginsCreated.get();

        AgentView retried = service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThat(uam.loginsCreated.get()).as("the leftover login is reused, not duplicated").isEqualTo(created);
        assertThat(service.agents(A, owner, franchise.unitId())).extracting(AgentView::userId).containsExactly(retried.userId());
    }

    @Test
    void aFailureReleasingTheReservationIsCountedToo() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        store.failConfirm = true;
        JdbcFranchiseStore broken = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK) {
            @Override
            public boolean discardAgent(String tenantId, String memberId) {
                throw new IllegalStateException("database gone");
            }

            @Override
            public boolean confirmAgent(String tenantId, String memberId, String userId) {
                throw new DownstreamUnavailableException("uam-service", DownstreamUnavailableException.Reason.TIMEOUT, null);
            }
        };
        FranchiseService withBrokenStore = new FranchiseService(broken, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), notifier, meters);

        assertThatThrownBy(() -> withBrokenStore.addAgent(A, franchise.ownerUserId(), franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .isInstanceOf(DownstreamUnavailableException.class);

        assertThat(meters.find("franchise_onboarding_cleanup_failures_total").tag("what", "reservation").counter().count()).isEqualTo(1.0);
        assertThat(loginExistsFor("asha@x.co")).as("the login is still removed").isFalse();
    }

    @Test
    void aReusedLoginIsNeverDeletedWhenTheAddFails() {
        FranchiseView first = open(A, "o1@x.co", terms(MATRI, 5));
        FranchiseView second = open(A, "o2@x.co", terms(MATRI, 5));
        AgentView agent = service.addAgent(A, first.ownerUserId(), first.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));
        store.failConfirm = true;

        assertThatThrownBy(() -> service.addAgent(A, second.ownerUserId(), second.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .isInstanceOf(DownstreamUnavailableException.class);

        assertThat(uam.deletedLogins).isEmpty();
        assertThat(uam.usersById).containsKey(agent.userId());
        assertThat(rows("PENDING")).isZero();
    }

    @Test
    void aPendingReservationHoldsThePlaceUntilItExpiresAndThenStopsCounting() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 1));
        String owner = franchise.ownerUserId();
        store.reservePlace(A, franchise.unitId(), MATRI, null, null, "Stuck", "stuck@x.co", null, java.time.Duration.ofMinutes(15));

        assertThat(service.agents(A, owner, franchise.unitId())).as("a reservation is not an agent").isEmpty();
        assertThatThrownBy(() -> service.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)))
                .hasMessageContaining("limit of 1");
        assertThat(uam.createdLogins).containsExactly("o@x.co");

        JdbcFranchiseStore later = new JdbcFranchiseStore(db.jdbc(), java.time.Clock.offset(PostgresTestDatabase.CLOCK, java.time.Duration.ofMinutes(16)));
        FranchiseService afterExpiry = new FranchiseService(later, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), notifier, meters);
        assertThat(later.find(A, franchise.unitId()).orElseThrow().application(MATRI).orElseThrow().agentCount()).isZero();

        AgentView agent = afterExpiry.addAgent(A, owner, franchise.unitId(), new AddAgentCommand(MATRI, "Asha", "asha@x.co", null));

        assertThat(agent.email()).isEqualTo("asha@x.co");
        assertThat(rows("PENDING")).as("the expired reservation was removed").isZero();
    }

    @Test
    void anotherOwnersFranchiseIsAsMissingAsAnUnknownOne() {
        FranchiseView franchise = open(A, "o@x.co", terms(MATRI, 2));

        for (String id : List.of(franchise.unitId(), "missing")) {
            assertThatThrownBy(() -> service.agents(A, "intruder", id)).isInstanceOf(FranchiseException.class)
                    .hasMessage("Franchise not found: " + id).extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
            assertThatThrownBy(() -> service.addAgent(A, "intruder", id, new AddAgentCommand(MATRI, "X", "x@x.co", null)))
                    .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        }
    }
}
