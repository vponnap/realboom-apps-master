package com.railcab.franchise.domain;

import java.math.BigDecimal;
import java.util.List;

import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationRef;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanScope;

/** Plain value types of franchises. */
public final class FranchiseModels {
    private FranchiseModels() {
    }

    /**
     * One application of a franchise: its fee, its agent places and how many are used, and the place it covers
     * ({@code locationId} and its name, both null when no place was allocated).
     */
    public record ApplicationView(String applicationCode, int agentLimit, int agentCount, BigDecimal fee, String currency,
                                  String locationId, String locationName) {

        /** An application with no place allocated. */
        public ApplicationView(String applicationCode, int agentLimit, int agentCount, BigDecimal fee, String currency) {
            this(applicationCode, agentLimit, agentCount, fee, currency, null, null);
        }
    }

    /**
     * A franchise with its owner and the applications it has taken. The totals are the sum over the applications:
     * a franchise with 20 places for one and 30 for another has 50 in total. {@code onboardingStatus} is ONBOARDING for a franchise
     * that has not been activated yet (it cannot add agents while the onboarding gate is on) and ONBOARDED otherwise.
     */
    public record FranchiseView(String unitId, String code, String name, String ownerUserId, String status,
                                int totalAgentLimit, int totalAgentCount, List<ApplicationView> applications,
                                java.time.Instant createdAt, String ownerName, String ownerEmail, String onboardingStatus) {

        /** A franchise whose creation time and owner's name are not known (they are filled in when it is listed). */
        public FranchiseView(String unitId, String code, String name, String ownerUserId, String status,
                             int totalAgentLimit, int totalAgentCount, List<ApplicationView> applications) {
            this(unitId, code, name, ownerUserId, status, totalAgentLimit, totalAgentCount, applications, null, null, null);
        }

        /** A franchise that has finished onboarding (every franchise opened before onboarding existed). */
        public FranchiseView(String unitId, String code, String name, String ownerUserId, String status,
                             int totalAgentLimit, int totalAgentCount, List<ApplicationView> applications,
                             java.time.Instant createdAt, String ownerName, String ownerEmail) {
            this(unitId, code, name, ownerUserId, status, totalAgentLimit, totalAgentCount, applications, createdAt, ownerName, ownerEmail,
                    com.railcab.franchise.domain.onboarding.OnboardingStatus.ONBOARDED.name());
        }

        /** The same franchise with its owner's name and email, as UAM shows them. */
        public FranchiseView withOwner(String ownerName, String ownerEmail) {
            return new FranchiseView(unitId, code, name, ownerUserId, status, totalAgentLimit, totalAgentCount, applications, createdAt,
                    ownerName, ownerEmail, onboardingStatus);
        }

        /** The same franchise with the time it was opened. */
        public FranchiseView withCreatedAt(java.time.Instant createdAt) {
            return new FranchiseView(unitId, code, name, ownerUserId, status, totalAgentLimit, totalAgentCount, applications, createdAt,
                    ownerName, ownerEmail, onboardingStatus);
        }

        /** The same franchise with its onboarding status (ONBOARDING or ONBOARDED). */
        public FranchiseView withOnboardingStatus(String onboardingStatus) {
            return new FranchiseView(unitId, code, name, ownerUserId, status, totalAgentLimit, totalAgentCount, applications, createdAt,
                    ownerName, ownerEmail, onboardingStatus);
        }

        /** True when the franchise is ACTIVE (not suspended or closed). */
        public boolean active() {
            return FranchiseConstants.STATUS_ACTIVE.equalsIgnoreCase(status);
        }

        /** True while the franchise has not been activated (onboarding not finished). */
        public boolean onboarding() {
            return com.railcab.franchise.domain.onboarding.OnboardingStatus.ONBOARDING.name().equals(onboardingStatus);
        }

        public static FranchiseView of(String unitId, String code, String name, String ownerUserId, String status,
                                       List<ApplicationView> applications) {
            return new FranchiseView(unitId, code, name, ownerUserId, status,
                    applications.stream().mapToInt(ApplicationView::agentLimit).sum(),
                    applications.stream().mapToInt(ApplicationView::agentCount).sum(), List.copyOf(applications));
        }

        public java.util.Optional<ApplicationView> application(String applicationCode) {
            return applications.stream().filter(a -> a.applicationCode().equalsIgnoreCase(applicationCode)).findFirst();
        }
    }

    /** A person placed in a franchise, and the application they work for. {@code employeeId} is the id of the franchise member (kept under its old name for the web apps). */
    public record AgentView(String employeeId, String userId, String fullName, String email, String phone, String applicationCode,
                            String roleCode) {

        /** An agent without a recorded role (agents of the first release). */
        public AgentView(String employeeId, String userId, String fullName, String email, String phone, String applicationCode) {
            this(employeeId, userId, fullName, email, phone, applicationCode, null);
        }
    }

    /** One member of a franchise as listed on the members screen. */
    public record MemberRow(String memberId, String userId, String fullName, String email, String phone, String applicationCode,
                            String memberType, String status, String roleCode, java.time.Instant onboardedAt) {
    }

    /**
     * How the money rules of one application are chosen when a franchise takes it: a saved package template and/or explicit values.
     * What is given explicitly wins over the template, part by part: {@code commissionLines} (null or empty: the template's lines)
     * and {@code referral} (null: the template's referral). With neither, the platform's own plan applies.
     *
     * @param templateId             a package template of the organization for this application, or null
     * @param commissionLines        explicit commission lines, or null
     * @param referral               an explicit referral rate, or null
     * @param maxReferralsPerMember  the explicit referral's limit per member, or null
     */
    public record PackageChoice(String templateId, List<PlanLine> commissionLines, ReferralRate referral, Integer maxReferralsPerMember) {

        public PackageChoice {
            commissionLines = commissionLines == null ? List.of() : List.copyOf(commissionLines);
        }

        /** True when nothing is chosen. */
        public boolean isEmpty() {
            return (templateId == null || templateId.isBlank()) && commissionLines.isEmpty() && referral == null;
        }
    }

    /**
     * What a franchise takes for one application: the fee charged for it (in {@code currency}, or the platform's default
     * when that is null), the number of agent places, and how its money rules are chosen ({@code packageChoice}, null for none).
     * With a template, a missing {@code agentLimit}, {@code fee} or {@code currency} is taken from it.
     * {@code locationId} is the place the franchise covers for this application (null: none); only one active franchise
     * of an organization may hold a place for an application.
     */
    public record ApplicationTerms(String applicationCode, Integer agentLimit, BigDecimal fee, String currency, PackageChoice packageChoice,
                                   String locationId) {

        /** Terms for no particular place. */
        public ApplicationTerms(String applicationCode, Integer agentLimit, BigDecimal fee, String currency, PackageChoice packageChoice) {
            this(applicationCode, agentLimit, fee, currency, packageChoice, null);
        }

        /** Terms with no package choice. */
        public ApplicationTerms(String applicationCode, Integer agentLimit, BigDecimal fee, String currency) {
            this(applicationCode, agentLimit, fee, currency, null, null);
        }

        /** Terms in the platform's default currency. */
        public ApplicationTerms(String applicationCode, Integer agentLimit, BigDecimal fee) {
            this(applicationCode, agentLimit, fee, null, null, null);
        }

        /** The same terms for another place (null: none). */
        public ApplicationTerms withLocation(String newLocationId) {
            return new ApplicationTerms(applicationCode, agentLimit, fee, currency, packageChoice, newLocationId);
        }
    }

    /**
     * A franchise plan: the agent places and fee suggested when a franchise is opened for an application. It has one of four scopes:
     * the application's general plan (no country), a whole country, one place ({@code locationId}), or a type default
     * ({@code scopeType} under {@code scopeLocationId}, or country-wide), which covers every place of that type below.
     *
     * <p>The country, state, city and district fields are the first release's description of the area, kept filled for older
     * clients (deprecated); {@code chain} is the place's path from the top, which new clients use.
     *
     * @param locationType    type of the place the plan is for (scope PLACE only)
     * @param scopeType       the place type a type default covers (scope TYPE_DEFAULT only)
     * @param scopeLocationId the place a type default is under; null for a country-wide type default
     * @param chain           the path of the plan's place (its own place, or the place a type default is under), top first
     */
    public record FranchisePlan(String id, String applicationCode, String countryCode, String countryName, String stateCode,
                                String stateName, String city, String districtCode, int agentLimit, BigDecimal fee, String currency,
                                PlanScope scope, String locationId, LocationType locationType, LocationLevel locationLevel,
                                LocationType scopeType, String scopeLocationId, String districtName, List<LocationRef> chain) {

        public FranchisePlan {
            chain = chain == null ? List.of() : List.copyOf(chain);
        }

        /** A first-release plan described by its area text only; the scope follows from which parts are filled. */
        public FranchisePlan(String id, String applicationCode, String countryCode, String countryName, String stateCode,
                             String stateName, String city, String districtCode, int agentLimit, BigDecimal fee, String currency) {
            this(id, applicationCode, countryCode, countryName, stateCode, stateName, city, districtCode, agentLimit, fee, currency,
                    countryCode == null || countryCode.isEmpty() ? PlanScope.GENERAL
                            : (isBlank(stateCode) && isBlank(city) ? PlanScope.COUNTRY : PlanScope.PLACE),
                    null, null, null, null, null, "", List.of());
        }

        /** A plan whose place has no district code (a whole country or state, or a place typed by hand). */
        public FranchisePlan(String id, String applicationCode, String countryCode, String countryName, String stateCode,
                             String stateName, String city, int agentLimit, BigDecimal fee, String currency) {
            this(id, applicationCode, countryCode, countryName, stateCode, stateName, city, "", agentLimit, fee, currency);
        }

        private static boolean isBlank(String value) {
            return value == null || value.isBlank();
        }

        /** The same plan with a new id. */
        public FranchisePlan withId(String newId) {
            return new FranchisePlan(newId, applicationCode, countryCode, countryName, stateCode, stateName, city, districtCode, agentLimit,
                    fee, currency, scope, locationId, locationType, locationLevel, scopeType, scopeLocationId, districtName, chain);
        }

        /**
         * The plan described by the places of its path: the state and district and the city are taken from the path, so a renamed
         * place shows its new name on every plan.
         */
        public FranchisePlan describedBy(List<LocationRef> path) {
            String state = stateCode;
            String stateLabel = stateName;
            String district = districtCode;
            String districtLabel = districtName;
            for (LocationRef ref : path) {
                if (ref.type() == LocationType.STATE) {
                    state = ref.code();
                    stateLabel = ref.name();
                } else if (ref.type() == LocationType.DISTRICT) {
                    district = ref.code();
                    districtLabel = ref.name();
                }
            }
            if (district != null && state != null && !state.isEmpty() && district.startsWith(state + "-")) {
                // Districts are coded "<state>-<district code>" (district codes repeat between states); the old field shows the district's own code.
                district = district.substring(state.length() + 1);
            }
            String place = scope == PlanScope.PLACE && locationType != LocationType.STATE && !path.isEmpty()
                    ? path.get(path.size() - 1).name() : "";
            return new FranchisePlan(id, applicationCode, countryCode, countryName, state, stateLabel, place, district, agentLimit, fee,
                    currency, scope, locationId, locationType, locationLevel, scopeType, scopeLocationId,
                    districtLabel == null ? "" : districtLabel, path);
        }
    }

    /**
     * What an administrator gives to add or change a plan. A place is given by {@code locationId}; a type default by
     * {@code scopeType} (with {@code scopeLocationId}, or with {@code countryCode} alone for the whole country). The area text
     * (country, state, city, district) is the deprecated first-release way and still works when none of these is given.
     */
    public record PlanCommand(String applicationCode, String countryCode, String countryName, String stateCode, String stateName,
                              String city, String districtCode, Integer agentLimit, BigDecimal fee, String currency,
                              String locationId, String scopeType, String scopeLocationId) {

        /** A command described by area text only. */
        public PlanCommand(String applicationCode, String countryCode, String countryName, String stateCode, String stateName,
                           String city, String districtCode, Integer agentLimit, BigDecimal fee, String currency) {
            this(applicationCode, countryCode, countryName, stateCode, stateName, city, districtCode, agentLimit, fee, currency,
                    null, null, null);
        }

        /** A command whose place has no district code. */
        public PlanCommand(String applicationCode, String countryCode, String countryName, String stateCode, String stateName,
                           String city, Integer agentLimit, BigDecimal fee, String currency) {
            this(applicationCode, countryCode, countryName, stateCode, stateName, city, "", agentLimit, fee, currency);
        }
    }

    /**
     * The plans the administrator can choose from, the currency used when a plan names none, and the countries plans may be set for
     * (empty: any). {@code page}, {@code size} and {@code totalElements} describe the page when the list was paged; an unpaged
     * list reports page 0 and all plans. {@code agentWalletMultiplier} is how many times its fee a franchise is given to share
     * between its agents (shown beside each plan, read-only).
     */
    public record FranchisePlans(String defaultCurrency, List<FranchisePlan> plans, List<String> countries, int page, int size,
                                 long totalElements, java.math.BigDecimal agentWalletMultiplier) {

        /** A page of plans with the default wallet multiplier. */
        public FranchisePlans(String defaultCurrency, List<FranchisePlan> plans, List<String> countries, int page, int size, long totalElements) {
            this(defaultCurrency, plans, countries, page, size, totalElements,
                    com.railcab.franchise.domain.wallet.AgentWalletConstants.DEFAULT_MULTIPLIER);
        }

        /** An unpaged list of all plans. */
        public FranchisePlans(String defaultCurrency, List<FranchisePlan> plans, List<String> countries) {
            this(defaultCurrency, plans, countries, 0, plans.size(), plans.size());
        }

        /** Plans with no limit on the countries. */
        public FranchisePlans(String defaultCurrency, List<FranchisePlan> plans) {
            this(defaultCurrency, plans, List.of());
        }
    }

    /**
     * What an administrator gives to open a franchise: the applications with their terms, and the owner, either an
     * existing owner's {@code ownerUserId} or the name and email of a new one (an existing login with that email is reused).
     */
    public record CreateFranchiseCommand(List<ApplicationTerms> applications, String ownerUserId, String ownerEmail,
                                         String ownerName, String ownerPhone) {
    }

    /**
     * Who was just given a place in a franchise, and which applications: the facts the welcome message is made from.
     * {@code franchiseId} and {@code triggeringUserId} (who opened the franchise or added the agent) are the message's origin.
     */
    public record FranchiseWelcome(String tenantId, String franchiseId, String franchiseCode, String triggeringUserId, String personName,
                                   String email, String phone, boolean owner, List<String> applicationCodes) {
    }

    /** An owner's request for more agent places in one application, as the administrator is told of it. */
    public record MoreAgentsRequest(String tenantId, String franchiseId, String franchiseCode, String triggeringUserId, String applicationCode,
                                    String ownerName, String ownerEmail, int requestedAgents, int currentLimit, String note) {
    }

    /** A new agent for one of a franchise's applications. */
    public record AddAgentCommand(String applicationCode, String fullName, String email, String phone) {
    }
}
