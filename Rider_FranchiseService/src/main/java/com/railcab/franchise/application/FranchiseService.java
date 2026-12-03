package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.ApplicationPlaceRule;
import com.railcab.franchise.domain.FranchiseCodes;
import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.AddAgentCommand;
import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;
import com.railcab.franchise.domain.FranchiseNotifier;
import com.railcab.franchise.domain.FranchiseRoleCodes;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.PhoneText;
import com.railcab.franchise.domain.PlaceHold;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.UamAccess.SubscriptionStatus;
import com.railcab.franchise.domain.UamAccess.UamUser;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.onboarding.OnboardingConstants;
import com.railcab.franchise.domain.onboarding.OnboardingSettings;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.application.FranchisePackageApplier.Resolved;

/**
 * Opens franchises and onboards their agents. A franchise has an owner, and its applications carry a fee and a number of
 * agent places each; its agents are the people placed in it, each working for one application. A place is checked while
 * the franchise's row is locked, so two parallel adds cannot both take the last one. No transaction is held open across a
 * call to UAM: the place is reserved first in a short transaction (a PENDING member that expires), then the login is
 * made, then the reservation is confirmed; any failure releases it and removes a login made for it.
 *
 * <p>Taking an application never subscribes the organization to it and never gives anyone access to it: the organization must
 * already be subscribed (409 otherwise), and an administrator grants people access deliberately in Access management. The
 * owner and agent logins and the fixed per-application roles are still made here. An application may come with a package
 * template and/or explicit commission and referral values; those become the franchise's own plans in the same transaction
 * (see {@link FranchisePackageApplier}).
 */
@Service
public class FranchiseService implements FranchiseUseCase {
    private static final Logger log = LoggerFactory.getLogger(FranchiseService.class);

    private final FranchiseStore franchises;
    private final UamAccess uam;
    private final FranchiseSettings settings;
    private final TransactionTemplate transaction;
    private final FranchiseNotifier notifier;
    private final MeterRegistry metrics;
    private final FranchiseRoleProvisioner roleProvisioner;
    private final FranchisePackageApplier packages;
    private final LocationStore places;
    /** Records each new agent's share of the franchise's wallet allocation; null in tests of the plain flows. */
    private final AgentWalletService agentWallet;
    /** Whether a suspended or closed franchise is refused new agents; null (tests of the plain flows) never refuses. */
    private final OnboardingSettings onboarding;
    /** Which applications must name a place; null (tests of the plain flows) requires none. */
    private final ApplicationPlaceRule placeRule;

    /** A service whose applications cannot carry package templates or money rules (used by tests of the plain flows). */
    public FranchiseService(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, TransactionTemplate transaction,
                            FranchiseNotifier notifier, MeterRegistry metrics) {
        this(franchises, uam, settings, transaction, notifier, metrics, null, null);
    }

    /** A service that cannot allocate places (a place in the terms is refused). */
    public FranchiseService(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, TransactionTemplate transaction,
                            FranchiseNotifier notifier, MeterRegistry metrics, FranchisePackageApplier packages) {
        this(franchises, uam, settings, transaction, notifier, metrics, packages, null);
    }

    /** A service that gives new agents no wallet allocation. */
    public FranchiseService(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, TransactionTemplate transaction,
                            FranchiseNotifier notifier, MeterRegistry metrics, FranchisePackageApplier packages, LocationStore places) {
        this(franchises, uam, settings, transaction, notifier, metrics, packages, places, null);
    }

    /** A service without the onboarding gate: a franchise that is still ONBOARDING can add agents (tests of the plain flows). */
    public FranchiseService(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, TransactionTemplate transaction,
                            FranchiseNotifier notifier, MeterRegistry metrics, FranchisePackageApplier packages, LocationStore places,
                            AgentWalletService agentWallet) {
        this(franchises, uam, settings, transaction, notifier, metrics, packages, places, agentWallet, null);
    }

    /** A service that requires no place for any application. */
    public FranchiseService(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, TransactionTemplate transaction,
                            FranchiseNotifier notifier, MeterRegistry metrics, FranchisePackageApplier packages, LocationStore places,
                            AgentWalletService agentWallet, OnboardingSettings onboarding) {
        this(franchises, uam, settings, transaction, notifier, metrics, packages, places, agentWallet, onboarding, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public FranchiseService(FranchiseStore franchises, UamAccess uam, FranchiseSettings settings, TransactionTemplate transaction,
                            FranchiseNotifier notifier, MeterRegistry metrics, FranchisePackageApplier packages, LocationStore places,
                            AgentWalletService agentWallet, OnboardingSettings onboarding, ApplicationPlaceRule placeRule) {
        this.placeRule = placeRule;
        this.onboarding = onboarding;
        this.agentWallet = agentWallet;
        this.packages = packages;
        this.places = places;
        this.metrics = metrics;
        this.franchises = franchises;
        this.uam = uam;
        this.settings = settings;
        this.transaction = transaction;
        this.notifier = notifier;
        this.roleProvisioner = new FranchiseRoleProvisioner(uam, settings);
    }

    // ---- opening and changing a franchise (administrator) ---------------------------------------

    @Override
    public FranchiseView create(String tenantId, String actor, CreateFranchiseCommand command) {
        List<ApplicationTerms> terms = requireTerms(tenantId, command.applications());
        // Everything is checked before anything is created: the subscriptions, then the money rules and the caller's right to set them.
        terms.forEach(term -> requireSubscribed(tenantId, term.applicationCode()));
        terms.forEach(term -> requirePlaceGiven(term.applicationCode(), term.locationId()));
        terms.forEach(this::requirePlaceUsable);
        // A first look before anything is made (the owner's login included); the one that counts is made under the lock when saving.
        terms.forEach(term -> requirePlaceFree(tenantId, term.applicationCode(), term.locationId(), null));
        List<Resolved> plans = resolvePlans(tenantId, actor, terms);
        terms.forEach(term -> ensureApplicationRoles(tenantId, term.applicationCode()));
        // The franchise's own plans start on the organization's today, read now (UAM), not inside the transaction below.
        LocalDate plansFrom = plansFrom(tenantId, plans);
        Owner owner = resolveOwner(tenantId, actor, command, terms);
        String ownerUserId = owner.userId();

        FranchiseView created = null;
        try {
            for (int attempt = 0; attempt < FranchiseConstants.MAX_CODE_ATTEMPTS && created == null; attempt++) {
                try {
                    created = transaction.execute(status -> createFranchise(tenantId, actor, terms, plans, ownerUserId, plansFrom));
                } catch (FranchiseException e) {
                    // Another create took the same generated number: the next try starts from what exists now.
                    if (e.kind() != FranchiseException.Kind.CONFLICT) {
                        throw e;
                    }
                    log.warn("Franchise code was taken by a parallel create (attempt {}), retrying", attempt + 1);
                }
            }
            if (created == null) {
                throw FranchiseException.conflict("Could not allocate a franchise code, please try again");
            }
        } catch (RuntimeException e) {
            // The franchise was not saved: a login made for this very call is removed, so a refused opening leaves no stray owner
            // (one that would otherwise be reused, with whatever roles this attempt gave it, by the next try with the same email).
            undoOwnerLogin(tenantId, owner);
            throw e;
        }
        for (ApplicationTerms term : terms) {
            giveOwnerRole(tenantId, ownerUserId, term.applicationCode());
        }
        log.info("Franchise {} opened with {} application(s) by {}", created.code(), terms.size(), actor);
        welcomeOwner(tenantId, actor, created, command, terms);
        return created;
    }

    /** Tells the owner (when their email is known) which applications they were given; a failure here never undoes the franchise. */
    private void welcomeOwner(String tenantId, String actor, FranchiseView franchise, CreateFranchiseCommand command, List<ApplicationTerms> terms) {
        if (command.ownerEmail() == null || command.ownerEmail().isBlank()) {
            return;
        }
        welcome(new FranchiseWelcome(tenantId, franchise.unitId(), franchise.code(), actor,
                blankToNull(command.ownerName()) == null ? command.ownerEmail().trim() : command.ownerName().trim(),
                command.ownerEmail().trim().toLowerCase(Locale.ROOT), blankToNull(command.ownerPhone()), true,
                terms.stream().map(ApplicationTerms::applicationCode).toList()));
    }

    private void welcome(FranchiseWelcome message) {
        try {
            notifier.welcome(message);
        } catch (RuntimeException e) {
            log.warn("Welcome message for franchise {} was not sent: {}", message.franchiseCode(), e.getMessage());
        }
    }

    private FranchiseView createFranchise(String tenantId, String actor, List<ApplicationTerms> terms, List<Resolved> plans, String ownerUserId,
                                          LocalDate plansFrom) {
        String stem = FranchiseCodes.stem(settings);
        long number = franchises.countCodesWithPrefix(tenantId, stem) + 1L;
        String code = FranchiseCodes.code(settings, number);
        while (franchises.codeExists(tenantId, code)) {
            code = FranchiseCodes.code(settings, ++number);
        }
        String franchiseId = UUID.randomUUID().toString();
        // A franchise opened now must finish onboarding (KYC, bank account, agreement) and be activated before it adds agents.
        franchises.insert(tenantId, franchiseId, code, ownerUserId, OnboardingStatus.ONBOARDING);
        for (ApplicationTerms term : terms) {
            requirePlaceFree(tenantId, term.applicationCode(), term.locationId(), null);
            franchises.addApplication(tenantId, franchiseId, term.applicationCode(), term.agentLimit(), term.fee(), term.currency(),
                    term.locationId());
        }
        // In this transaction: the franchise and its own plans exist together or not at all.
        plans.stream().filter(Resolved::hasPlans).forEach(plan -> packages.createPlans(tenantId, actor, franchiseId, plan, plansFrom));
        return franchises.find(tenantId, franchiseId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found after it was created"));
    }

    @Override
    public FranchiseView addApplication(String tenantId, String actor, String franchiseId, ApplicationTerms terms) {
        ApplicationTerms term = requireTerm(tenantId, terms);
        requireSubscribed(tenantId, term.applicationCode());
        requirePlaceGiven(term.applicationCode(), term.locationId());
        requirePlaceUsable(term);
        List<Resolved> plans = resolvePlans(tenantId, actor, List.of(term));
        LocalDate plansFrom = plansFrom(tenantId, plans);
        // The two roles of the application exist before it is attached, so the owner can be given theirs right after.
        ensureApplicationRoles(tenantId, term.applicationCode());
        FranchiseView updated = transaction.execute(status -> {
            FranchiseView franchise = franchises.findForUpdate(tenantId, franchiseId)
                    .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
            if (franchise.application(term.applicationCode()).isPresent()) {
                throw FranchiseException.conflict("This franchise already has " + term.applicationCode());
            }
            requirePlaceFree(tenantId, term.applicationCode(), term.locationId(), franchise.code());
            franchises.addApplication(tenantId, franchiseId, term.applicationCode(), term.agentLimit(), term.fee(), term.currency(),
                    term.locationId());
            plans.stream().filter(Resolved::hasPlans).forEach(plan -> packages.createPlans(tenantId, actor, franchiseId, plan, plansFrom));
            return franchises.find(tenantId, franchiseId).orElse(franchise);
        });
        giveOwnerRole(tenantId, updated.ownerUserId(), term.applicationCode());
        return updated;
    }

    @Override
    public FranchiseView updateApplication(String tenantId, String franchiseId, ApplicationTerms terms) {
        ApplicationTerms term = requireTerm(tenantId, terms);
        requirePlaceUsable(term);
        // Locked, so an add that is placing the last agent cannot slip past the new, lower number of places.
        return transaction.execute(status -> {
            FranchiseView franchise = franchises.findForUpdate(tenantId, franchiseId)
                    .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
            ApplicationView current = franchise.application(term.applicationCode()).orElseThrow(() -> FranchiseException
                    .notFound("This franchise does not have " + term.applicationCode()));
            // A franchise opened before places were required keeps its terms only once it is given a place.
            requirePlaceGiven(term.applicationCode(), term.locationId() != null ? term.locationId() : current.locationId());
            if (terms.currency() != null && current.currency() != null && !terms.currency().equalsIgnoreCase(current.currency())) {
                // only the fee changes here: an amount in another currency would be stored under the application's own one
                throw FranchiseException.invalid("The fee of " + current.applicationCode() + " must be in " + current.currency());
            }
            if (term.agentLimit() < current.agentCount()) {
                throw FranchiseException.conflict("This franchise already has " + current.agentCount() + " agents for "
                        + current.applicationCode() + ", so its limit cannot be lower than that");
            }
            franchises.updateApplication(tenantId, franchiseId, term.applicationCode(), term.agentLimit(), term.fee());
            if (term.locationId() != null && !term.locationId().equals(current.locationId())) {
                requirePlaceFree(tenantId, term.applicationCode(), term.locationId(), franchise.code());
                franchises.setApplicationLocation(tenantId, franchiseId, term.applicationCode(), term.locationId());
            }
            return franchises.find(tenantId, franchiseId).orElse(franchise);
        });
    }

    /** The owner role of the application; no access to the application itself is granted, an administrator does that in UAM. */
    private void giveOwnerRole(String tenantId, String ownerUserId, String applicationCode) {
        // The owner gets the owner role of every application of the franchise, added to what they already have, so someone
        // who owns several franchises collects the roles of each application and loses none.
        uam.addRoles(tenantId, ownerUserId, Set.of(FranchiseRoleCodes.ownerRole(settings, applicationCode)));
    }

    // ---- reading --------------------------------------------------------------------------------

    @Override
    public Optional<FranchiseView> byCode(String tenantId, String code) {
        return code == null || code.isBlank() ? Optional.empty() : franchises.findByCode(tenantId, code.trim());
    }

    @Override
    public Optional<FranchiseView> byId(String tenantId, String franchiseId) {
        return franchiseId == null || franchiseId.isBlank() ? Optional.empty() : franchises.find(tenantId, franchiseId.trim());
    }

    @Override
    public List<String> franchiseIdsOf(String tenantId, String userId) {
        return franchises.franchiseIdsOf(tenantId, requireText(userId, "User"));
    }

    @Override
    public com.railcab.franchise.domain.FranchiseRoleIds roleFranchiseIdsOf(String tenantId, String userId) {
        return franchises.roleFranchiseIdsOf(tenantId, requireText(userId, "User"));
    }

    @Override
    public List<FranchiseView> listAll(String tenantId) {
        return withOwners(tenantId, franchises.listAnyStatus(tenantId));
    }

    @Override
    public FranchiseView get(String tenantId, String franchiseId) {
        FranchiseView franchise = franchises.findAnyStatus(tenantId, requireText(franchiseId, "Franchise"))
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        return withOwners(tenantId, List.of(franchise)).get(0);
    }

    /** The franchises with their owners' names, from one UAM call; a franchise whose owner UAM cannot name is shown without a name. */
    private List<FranchiseView> withOwners(String tenantId, List<FranchiseView> list) {
        if (list.isEmpty()) {
            return list;
        }
        Map<String, UamUser> owners = uam.users(tenantId, list.stream().map(FranchiseView::ownerUserId).distinct().toList());
        return list.stream().map(f -> {
            UamUser owner = owners.get(f.ownerUserId());
            return owner == null ? f : f.withOwner(owner.displayName(), owner.email());
        }).toList();
    }

    @Override
    public FranchiseView setStatus(String tenantId, String actor, String franchiseId, String status) {
        String wanted = requireText(status, "Status").toUpperCase(Locale.ROOT);
        if (!List.of(FranchiseConstants.STATUS_ACTIVE, FranchiseConstants.STATUS_SUSPENDED, FranchiseConstants.STATUS_CLOSED).contains(wanted)) {
            throw FranchiseException.invalid("Status must be ACTIVE, SUSPENDED or CLOSED");
        }
        transaction.executeWithoutResult(tx -> {
            FranchiseView franchise = franchises.findAnyStatusForUpdate(tenantId, requireText(franchiseId, "Franchise"))
                    .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
            if (franchise.status().equals(wanted)) {
                return;
            }
            if (FranchiseConstants.STATUS_CLOSED.equals(franchise.status())) {
                throw FranchiseException.conflict("A closed franchise cannot be reopened; open a new one instead");
            }
            if (FranchiseConstants.STATUS_ACTIVE.equals(wanted)) {
                // Taking the places back: another franchise may have been given one while this one was suspended.
                franchise.applications().forEach(a -> requirePlaceFree(tenantId, a.applicationCode(), a.locationId(), franchise.code()));
            }
            franchises.setStatus(tenantId, franchise.unitId(), wanted);
            log.info("Franchise {} set to {} by {}", franchise.code(), wanted, actor);
        });
        return get(tenantId, franchiseId);
    }

    @Override
    public void removeAgent(String tenantId, String callerUserId, String franchiseId, String memberId) {
        takeOutAgent(requireOwned(tenantId, callerUserId, franchiseId, false), tenantId, callerUserId, memberId);
    }

    @Override
    public void removeAgentAsAdmin(String tenantId, String actor, String franchiseId, String memberId) {
        takeOutAgent(requireActive(tenantId, franchiseId, false), tenantId, actor, memberId);
    }

    private void takeOutAgent(FranchiseView franchise, String tenantId, String actor, String memberId) {
        if (!franchises.removeAgent(tenantId, franchise.unitId(), requireText(memberId, "Agent"))) {
            throw FranchiseException.notFound("Agent not found: " + memberId);
        }
        log.info("Agent {} removed from franchise {} by {}", memberId, franchise.code(), actor);
    }

    @Override
    public List<FranchiseView> listMine(String tenantId, String callerUserId) {
        return franchises.list(tenantId, requireText(callerUserId, "Caller"));
    }

    @Override
    public List<AgentView> agents(String tenantId, String callerUserId, String franchiseId) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId, false);
        return franchises.agents(tenantId, franchise.unitId(), FranchiseConstants.MAX_AGENTS_LISTED);
    }

    // ---- agents (owner) -------------------------------------------------------------------------

    @Override
    public AgentView addAgent(String tenantId, String actor, String franchiseId, AddAgentCommand command) {
        return onboardAgent(tenantId, actor, command, lock -> requireOwned(tenantId, actor, franchiseId, lock));
    }

    @Override
    public AgentView addAgentAsAdmin(String tenantId, String actor, String franchiseId, AddAgentCommand command) {
        return onboardAgent(tenantId, actor, command, lock -> requireActive(tenantId, franchiseId, lock));
    }

    /** How an add finds its franchise: the owner's own one, or any active one of the organization for an administrator. */
    @FunctionalInterface
    private interface FranchiseLookup {
        FranchiseView find(boolean lock);
    }

    /** Adds the agent to the franchise the lookup finds; the same checks, place reservation and clean-up for the owner and an administrator. */
    private AgentView onboardAgent(String tenantId, String actor, AddAgentCommand command, FranchiseLookup lookup) {
        String application = requireText(command.applicationCode(), "Application").toUpperCase(Locale.ROOT);
        String name = requireText(command.fullName(), "Name");
        String email = requireText(command.email(), "Email").toLowerCase(Locale.ROOT);
        // Kept in one form (+91...) however it was typed, so the agent list and the member list show every agent alike.
        String phone = PhoneText.toE164(command.phone(), FranchiseConstants.DEFAULT_PHONE_CALLING_CODE);

        // Checks first, outside any transaction: nothing is created for a request that cannot succeed.
        FranchiseView franchise = lookup.find(false);
        requireOpenForAgents(franchise);
        ApplicationView terms = franchise.application(application).orElseThrow(() -> FranchiseException
                .invalid("This franchise does not have the application " + application));
        requireFreePlace(terms);
        requireSubscribed(tenantId, terms.applicationCode());
        // The caller does not choose a role: an agent always gets the agent role of the application they were added for.
        String agentRoleCode = FranchiseRoleCodes.agentRole(settings, terms.applicationCode());

        // The same person can be an agent of several franchises and applications: each is its own membership and uses
        // one place of that franchise only. Their login is reused; anything else with this email is not theirs to take.
        Optional<UamUser> existing = uam.userByEmail(tenantId, email);
        String reusedUserId = null;
        if (existing.isPresent()) {
            reusedUserId = requireReusableAgent(tenantId, existing.get());
            if (franchises.hasAgent(tenantId, franchise.unitId(), terms.applicationCode(), reusedUserId)) {
                throw FranchiseException.conflict("This person is already an agent of this franchise for " + terms.applicationCode());
            }
        } else if (uam.emailInUse(tenantId, email)) {
            throw FranchiseException.conflict("Someone already has a login with this email that is not a franchise agent's, so it cannot be used here");
        }
        ensureApplicationRoles(tenantId, terms.applicationCode());

        // The place is reserved first, in a short transaction on the locked franchise row: the last place cannot be taken
        // twice, and nothing is created in UAM for a request that lost the race.
        String reservedFor = reusedUserId;
        AgentView reservation = transaction.execute(status -> {
            FranchiseView locked = lookup.find(true);
            ApplicationView lockedTerms = locked.application(application).orElseThrow(() -> FranchiseException
                    .invalid("This franchise does not have the application " + application));
            requireFreePlace(lockedTerms);
            if (reservedFor != null && franchises.hasAgent(tenantId, locked.unitId(), lockedTerms.applicationCode(), reservedFor)) {
                throw FranchiseException.conflict("This person is already an agent of this franchise for " + lockedTerms.applicationCode());
            }
            return franchises.reservePlace(tenantId, locked.unitId(), lockedTerms.applicationCode(), reservedFor, agentRoleCode, name, email,
                    phone, settings.reservationTtl());
        });

        String createdUserId = null;
        try {
            String userId = reusedUserId;
            if (userId == null) {
                createdUserId = uam.createLogin(tenantId, email, name, phone, List.of(agentRoleCode));
                userId = createdUserId;
            } else {
                uam.addRoles(tenantId, userId, Set.of(agentRoleCode));
            }
            // The membership and the agent's wallet share are stored together: a confirmed agent always has their share recorded.
            String confirmedUserId = userId;
            Boolean confirmed = transaction.execute(status -> {
                if (!franchises.confirmAgent(tenantId, reservation.employeeId(), confirmedUserId)) {
                    return false;
                }
                if (agentWallet != null) {
                    agentWallet.recordShare(tenantId, franchise.unitId(), terms, reservation.employeeId(), confirmedUserId);
                }
                return true;
            });
            if (!Boolean.TRUE.equals(confirmed)) {
                throw FranchiseException.conflict("The reserved place expired before the agent was set up; please try again");
            }
            AgentView agent = new AgentView(reservation.employeeId(), userId, name, email, phone, terms.applicationCode(), agentRoleCode);
            log.info("Agent {} added to franchise {} for {} by {}", userId, franchise.code(), terms.applicationCode(), actor);
            // After the commit: the agent exists whether or not the email goes out.
            welcome(new FranchiseWelcome(tenantId, franchise.unitId(), franchise.code(), actor, name, email, phone, false,
                    List.of(terms.applicationCode())));
            return agent;
        } catch (RuntimeException e) {
            undoOnboarding(tenantId, reservation, createdUserId);
            throw e;
        }
    }

    /**
     * The agent could not be set up: the reserved place is released and a login made for this very call is removed, so a failed
     * add leaves nothing behind. A failure of the clean-up is logged as an error and counted (the original error is what the
     * caller sees); repeating the add is safe, because a leftover login of an agent is reused and a leftover reservation expires.
     */
    private void undoOnboarding(String tenantId, AgentView reservation, String createdUserId) {
        try {
            franchises.discardAgent(tenantId, reservation.employeeId());
        } catch (RuntimeException cleanup) {
            cleanupFailed("reservation", reservation.employeeId(), cleanup);
        }
        if (createdUserId != null) {
            try {
                uam.deleteLogin(tenantId, createdUserId);
            } catch (RuntimeException cleanup) {
                cleanupFailed("login", createdUserId, cleanup);
            }
        }
    }

    private void cleanupFailed(String what, String id, RuntimeException cleanup) {
        metrics.counter(FranchiseConstants.CLEANUP_FAILURE_METRIC, "what", what).increment();
        log.error("Could not remove the {} {} after a failed onboarding; it needs a manual clean-up: {}", what, id, cleanup.getMessage());
    }

    /**
     * While the gate is on, a suspended or closed franchise adds no agents (and so allocates no agent wallet share). A franchise
     * still ONBOARDING may: its agents are set up during onboarding, while it receives no sales until activated (decision D4,
     * docs/FRANCHISE_PLAN.md; the sale resolver requires ONBOARDED).
     */
    private void requireOpenForAgents(FranchiseView franchise) {
        if (onboarding != null && onboarding.enforce()
                && (FranchiseConstants.STATUS_SUSPENDED.equals(franchise.status()) || FranchiseConstants.STATUS_CLOSED.equals(franchise.status()))) {
            throw FranchiseException.conflict(OnboardingConstants.NOT_OPEN);
        }
    }

    private static void requireFreePlace(ApplicationView terms) {
        if (terms.agentCount() >= terms.agentLimit()) {
            throw FranchiseException.conflict("This franchise already has its limit of " + terms.agentLimit()
                    + " agents for " + terms.applicationCode());
        }
    }

    @Override
    public void requestMoreAgents(String tenantId, String callerUserId, String franchiseId, String applicationCode, int agents, String note) {
        if (agents < 1 || agents > FranchiseConstants.MAX_AGENT_LIMIT) {
            throw FranchiseException.invalid("Ask for between 1 and " + FranchiseConstants.MAX_AGENT_LIMIT + " more agents");
        }
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId, false);
        ApplicationView terms = franchise.application(requireText(applicationCode, "Application")).orElseThrow(() -> FranchiseException
                .invalid("This franchise does not have the application " + applicationCode));
        Optional<UamUser> owner = uam.user(tenantId, callerUserId);
        String ownerName = owner.map(UamUser::displayName).filter(n -> n != null && !n.isBlank()).orElse(callerUserId);
        String ownerEmail = owner.map(UamUser::email).filter(e -> e != null && !e.isBlank()).orElse("");
        boolean told = notifier.moreAgentsRequested(new MoreAgentsRequest(tenantId, franchise.unitId(), franchise.code(), callerUserId,
                terms.applicationCode(), ownerName, ownerEmail, agents, terms.agentLimit(), blankToNull(note) == null ? "" : note.trim()));
        if (!told) {
            throw FranchiseException.conflict("No administrator email is set for this organization, so the request could not be sent. Please contact your administrator.");
        }
        log.info("Franchise {} asked for {} more agents for {}", franchise.code(), agents, terms.applicationCode());
    }

    // ---- helpers --------------------------------------------------------------------------------

    /** A login that may take another agent place: it exists in this organization and already works as a franchise agent. */
    private String requireReusableAgent(String tenantId, UamUser user) {
        if (!uam.isActiveMember(tenantId, user.userId()) || !FranchiseRoleCodes.isAgent(settings, user)) {
            throw FranchiseException.conflict("Someone already has a login with this email that is not a franchise agent's, so it cannot be used here");
        }
        return user.userId();
    }

    /** The franchise, only when the caller owns it; a missing one and one owned by someone else are answered alike, so ids cannot be probed. */
    private FranchiseView requireOwned(String tenantId, String callerUserId, String franchiseId, boolean lock) {
        Optional<FranchiseView> found = lock ? franchises.findForUpdate(tenantId, franchiseId) : franchises.find(tenantId, franchiseId);
        FranchiseView franchise = found.orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        if (callerUserId == null || !callerUserId.equals(franchise.ownerUserId())) {
            throw FranchiseException.notFound("Franchise not found: " + franchiseId);
        }
        return franchise;
    }

    /** Any active franchise of the organization, for an administrator; one that does not exist (or is another organization's) is a 404. */
    private FranchiseView requireActive(String tenantId, String franchiseId, boolean lock) {
        String id = requireText(franchiseId, "Franchise");
        Optional<FranchiseView> found = lock ? franchises.findForUpdate(tenantId, id) : franchises.find(tenantId, id);
        return found.orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
    }

    /**
     * The organization already uses the application; this service never subscribes it.
     *
     * @throws FranchiseException (CONFLICT) with a message that tells an administrator where to subscribe it
     */
    private void requireSubscribed(String tenantId, String applicationCode) {
        SubscriptionStatus status = uam.subscription(tenantId, applicationCode);
        if (!status.subscribed()) {
            String organization = status.organizationName() == null ? "this organization" : status.organizationName();
            String application = status.applicationName() == null ? applicationCode : status.applicationName();
            throw FranchiseException.conflict("Subscribe " + organization + " to " + application + " first in Access management > Organizations");
        }
    }

    /** The money rules each application gets, checked, and the caller's right to create them (nothing is created yet). */
    private List<Resolved> resolvePlans(String tenantId, String actor, List<ApplicationTerms> terms) {
        if (packages == null) {
            if (terms.stream().anyMatch(t -> t.packageChoice() != null && !t.packageChoice().isEmpty())) {
                throw FranchiseException.invalid("Package templates and commission values are not available in this setup");
            }
            return terms.stream().map(t -> new Resolved(t, List.of(), null, null)).toList();
        }
        List<Resolved> resolved = terms.stream().map(term -> packages.resolve(tenantId, term)).toList();
        packages.requireAllowed(tenantId, actor, resolved);
        return resolved;
    }

    /** The organization's today when any application gets its own plans (null otherwise: nothing to date). */
    private LocalDate plansFrom(String tenantId, List<Resolved> plans) {
        return packages != null && plans.stream().anyMatch(Resolved::hasPlans) ? packages.organizationToday(tenantId) : null;
    }

    private List<ApplicationTerms> requireTerms(String tenantId, List<ApplicationTerms> terms) {
        if (terms == null || terms.isEmpty()) {
            throw FranchiseException.invalid("A franchise needs at least one application");
        }
        if (terms.size() > FranchiseConstants.MAX_APPLICATIONS) {
            throw FranchiseException.invalid("A franchise can take at most " + FranchiseConstants.MAX_APPLICATIONS + " applications");
        }
        Set<String> seen = new HashSet<>();
        List<ApplicationTerms> checked = terms.stream().map(term -> requireTerm(tenantId, term)).toList();
        for (ApplicationTerms term : checked) {
            if (!seen.add(term.applicationCode())) {
                throw FranchiseException.invalid("The application " + term.applicationCode() + " is listed twice");
            }
        }
        return checked;
    }

    /** One application's terms, normalized: the application exists, the places are 1 or more and the fee is not negative. */
    private ApplicationTerms requireTerm(String tenantId, ApplicationTerms given) {
        ApplicationTerms term = given == null || packages == null ? given : packages.fillFromTemplate(tenantId, given);
        String application = requireText(term == null ? null : term.applicationCode(), "Application").toUpperCase(Locale.ROOT);
        if (!uam.applicationExists(application)) {
            throw FranchiseException.invalid("Unknown application: " + application);
        }
        Integer limit = term.agentLimit();
        if (limit == null || limit < 1 || limit > FranchiseConstants.MAX_AGENT_LIMIT) {
            throw FranchiseException.invalid("The agent limit must be between 1 and " + FranchiseConstants.MAX_AGENT_LIMIT);
        }
        BigDecimal fee = term.fee();
        if (fee == null || fee.signum() < 0) {
            throw FranchiseException.invalid("The franchise fee for " + application + " must be zero or more");
        }
        if (FranchiseRoleCodes.ownerRole(settings, application).endsWith(FranchiseConstants.ADMIN_ROLE_SUFFIX)
                || FranchiseRoleCodes.agentRole(settings, application).endsWith(FranchiseConstants.ADMIN_ROLE_SUFFIX)) {
            throw FranchiseException.invalid("A franchise cannot take the application " + application);
        }
        return new ApplicationTerms(application, limit, fee.setScale(2, RoundingMode.HALF_UP), requireCurrency(term.currency()), term.packageChoice(),
                blankToNull(term.locationId()));
    }

    /**
     * A location-based application (Best Ride, Royal Food) needs a place: without one the resolver can never route a sale to the
     * franchise (docs/FRANCHISE_AUDIT.md section 2, cause 1).
     */
    private void requirePlaceGiven(String applicationCode, String locationId) {
        if (locationId == null && placeRule != null && placeRule.isLocationBased(applicationCode)) {
            throw FranchiseException.invalid(String.format(FranchiseConstants.PLACE_REQUIRED_MESSAGE, applicationCode));
        }
    }

    /** The place of the terms, when they have one, exists and is active together with every place above it. */
    private void requirePlaceUsable(ApplicationTerms term) {
        if (term.locationId() == null) {
            return;
        }
        if (places == null) {
            throw FranchiseException.invalid("Places are not available, so a franchise cannot be given one");
        }
        if (places.find(term.locationId()).isEmpty()) {
            throw FranchiseException.notFound("Place not found: " + term.locationId());
        }
        if (!places.usable(term.locationId())) {
            throw FranchiseException.invalid("This place, or a place above it, is inactive, so it cannot be given to a franchise");
        }
    }

    /**
     * Refuses a place that another ACTIVE franchise of the organization already covers for the application, whether it holds that
     * very place, a place that contains it (a state when a district is claimed) or a place inside it (a district when the state is
     * claimed). A closed or suspended franchise has released it. Runs inside the transaction that saves the claim: the place and the
     * places above it are locked until then, so two parallel claims cannot both succeed. {@code ownCode} is the franchise asking
     * (its own holdings do not count), or null.
     */
    private void requirePlaceFree(String tenantId, String applicationCode, String locationId, String ownCode) {
        if (locationId == null) {
            return;
        }
        franchises.overlappingHolderForUpdate(tenantId, applicationCode, locationId, ownCode).ifPresent(hold -> {
            throw FranchiseException.conflict(overlapMessage(hold, applicationCode));
        });
    }

    /** What to tell the administrator: who holds what, and how it overlaps the place being claimed. */
    private static String overlapMessage(PlaceHold hold, String applicationCode) {
        String release = " It can be given to another franchise once that one is closed or inactive.";
        return switch (hold.relation()) {
            case SAME -> "This place is already allocated to franchise " + hold.franchiseCode() + " for " + applicationCode + "." + release;
            case CONTAINS_CLAIMED -> "This place lies inside " + hold.placeName() + ", which franchise " + hold.franchiseCode()
                    + " already covers for " + applicationCode + "." + release;
            case INSIDE_CLAIMED -> hold.placeName() + ", which lies inside this place, is already covered by franchise "
                    + hold.franchiseCode() + " for " + applicationCode + "." + release;
        };
    }

    /** The currency fees are kept in: the one given (a real ISO code, upper-cased) or the platform's default. */
    private String requireCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return settings.currency();
        }
        String code = currency.trim().toUpperCase(Locale.ROOT);
        try {
            java.util.Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            throw FranchiseException.invalid("Unknown currency: " + currency);
        }
        return code;
    }

    /**
     * The two fixed roles of an application (owner and agent) exist, with their full privilege sets, from the moment a franchise
     * takes it: UAM creates them when missing and adds any privilege they lack (never removing one, never changing the name or
     * flags), so what an administrator added is kept and a role an older release made empty is repaired. Runs whenever a
     * franchise is opened, an application is added or an agent is added.
     */
    private void ensureApplicationRoles(String tenantId, String applicationCode) {
        String ownerRole = FranchiseRoleCodes.ownerRole(settings, applicationCode);
        String agentRole = FranchiseRoleCodes.agentRole(settings, applicationCode);
        roleProvisioner.ensure(applicationCode);
        Set<String> known = uam.roleCodes(tenantId);
        for (String role : List.of(ownerRole, agentRole)) {
            if (!known.contains(role)) {
                throw FranchiseException.invalid("The role " + role + " does not exist yet; create it first in Access management");
            }
        }
    }

    /** An existing owner by id or email, else a new login for the name and email given. */
    /** The person who will own a franchise, and whether this very call made their login (so a failed opening can remove it again). */
    private record Owner(String userId, boolean createdHere) {
    }

    /** Removes a login made for an opening that then failed; a failure of the clean-up is logged and counted, the original error is what the caller sees. */
    private void undoOwnerLogin(String tenantId, Owner owner) {
        if (!owner.createdHere()) {
            return;
        }
        try {
            uam.deleteLogin(tenantId, owner.userId());
        } catch (RuntimeException cleanup) {
            cleanupFailed("login", owner.userId(), cleanup);
        }
    }

    private Owner resolveOwner(String tenantId, String actor, CreateFranchiseCommand command, List<ApplicationTerms> terms) {
        List<String> ownerRoles = terms.stream().map(term -> FranchiseRoleCodes.ownerRole(settings, term.applicationCode())).toList();
        if (command.ownerUserId() != null && !command.ownerUserId().isBlank()) {
            return new Owner(requireOwner(tenantId, command.ownerUserId().trim()), false);
        }
        String email = requireText(command.ownerEmail(), "Owner email").toLowerCase(Locale.ROOT);
        Optional<UamUser> existing = uam.userByEmail(tenantId, email);
        if (existing.isPresent()) {
            // Someone who already has a login here (for example an agent or a customer) becomes an owner when an administrator names their email.
            UamUser user = existing.get();
            // An account of another organization joins this one: one login may belong to several organizations.
            if (!uam.isActiveMember(tenantId, user.userId())) {
                uam.addMember(tenantId, user.userId(), actor);
            }
            // The owner role of each application is added when the application is linked, right after the franchise is saved.
            return new Owner(user.userId(), false);
        }
        // A new login needs a phone number (it is how the person signs in and is reached); say so as a plain validation error before
        // anything is made, not as the conflict UAM would answer with.
        String userId = uam.createLogin(tenantId, email, requireText(command.ownerName(), "Owner name"),
                requireText(command.ownerPhone(), "Owner phone"), ownerRoles);
        return new Owner(userId, true);
    }

    private String requireOwner(String tenantId, String userId) {
        if (!uam.isActiveMember(tenantId, userId)) {
            throw FranchiseException.invalid("That person is not a member of this organization");
        }
        Optional<UamUser> user = uam.user(tenantId, userId);
        if (user.isEmpty() || !FranchiseRoleCodes.isOwner(settings, user.get())) {
            throw FranchiseException.invalid("That person is not a franchise owner yet; give their name and email to create the owner login");
        }
        return userId;
    }

    private static String requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
