package com.railcab.franchise.adapter.in.web;


import com.railcab.franchise.common.money.Money;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.FranchiseRequests.AddAgentRequest;
import com.railcab.franchise.adapter.in.web.FranchiseRequests.ApplicationTermsRequest;
import com.railcab.franchise.adapter.in.web.FranchiseRequests.CreateFranchiseRequest;
import com.railcab.franchise.adapter.in.web.FranchiseRequests.FranchiseStatusRequest;
import com.railcab.franchise.adapter.in.web.FranchiseRequests.MoreAgentsRequestBody;
import com.railcab.franchise.adapter.in.web.FranchiseRequests.PlanRequest;
import com.railcab.franchise.adapter.in.web.FranchiseRequests.UpdateApplicationRequest;
import com.railcab.franchise.application.DirectOrganizationUseCase;
import com.railcab.franchise.application.FranchisePlanUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationLevel;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.domain.FranchiseModels.AddAgentCommand;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Franchises: opened and priced by administrators, run by their owner, who onboards the agents. The organization and
 * the caller always come from the token. Who may call each endpoint is decided by the gateway's privilege catalogue;
 * an owner only ever reaches their own franchises, which the service checks.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchises", description = "Franchises with their applications, fees, agent limits and agents.")
public class FranchiseController {

    private final FranchiseUseCase useCase;
    private final FranchisePlanUseCase planUseCase;
    private final CommonRequestMapper requestMapper;
    /** Whether the organization is DIRECT while franchises are still active; null leaves that flag false (tests of other endpoints). */
    private final DirectOrganizationUseCase directOrganization;

    public FranchiseController(FranchiseUseCase useCase, FranchisePlanUseCase planUseCase,
                               CommonRequestMapper requestMapper) {
        this(useCase, planUseCase, requestMapper, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public FranchiseController(FranchiseUseCase useCase, FranchisePlanUseCase planUseCase,
                               CommonRequestMapper requestMapper, DirectOrganizationUseCase directOrganization) {
        this.useCase = useCase;
        this.planUseCase = planUseCase;
        this.requestMapper = requestMapper;
        this.directOrganization = directOrganization;
    }

    @Operation(summary = "Open a franchise", description = "Administrator. Generates the code (for example RBM-00001), creates or reuses the owner and links the applications, each with its fee and agent limit, and optionally a package template and commission/referral values that become the franchise's own plans in the same transaction. The organization must already be subscribed to every application (409 otherwise); nobody is given access to an application here. Payload is a CreateFranchiseRequest.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject body) {
        CreateFranchiseRequest request = requestMapper.requireRequestObject(body, CreateFranchiseRequest.class);
        String tenant = CallerContext.tenant();
        FranchiseView created = useCase.create(tenant, CallerContext.userId(), new CreateFranchiseCommand(
                request.applications().stream().map(FranchiseController::terms).toList(),
                request.ownerUserId(), request.ownerEmail(), request.ownerName(), request.ownerPhone()));
        // activeInDirectOrganization on the answer warns that a DIRECT organization never routes a sale to the new franchise.
        boolean direct = directOrganization != null && directOrganization.warnIfOpenedInDirectOrganization(tenant, created);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(MoneyResponses.franchise(created, direct)));
    }

    @Operation(summary = "List the franchise plans", description = "The agent places and fee suggested per application and place (the fee as {code, value}), its place path (chain) and the default currency. Without filters or paging it lists every plan (the first release's answer); give page, size or any filter (applicationCode, scope, locationType, level, stateId, districtId, q) for a capped, stable page.")
    @GetMapping("/plans")
    public CommonResponseObject plans(@RequestParam(required = false) String applicationCode, @RequestParam(required = false) String scope,
                                      @RequestParam(required = false) String locationType, @RequestParam(required = false) String level,
                                      @RequestParam(required = false) String stateId, @RequestParam(required = false) String districtId,
                                      @RequestParam(required = false) String q, @RequestParam(required = false) Integer page,
                                      @RequestParam(required = false) Integer size) {
        PlanFilter filter = new PlanFilter(blankToNull(applicationCode), EnumParser.parseOrNull(PlanScope.class, scope, "scope"),
                EnumParser.parseOrNull(LocationType.class, locationType, "locationType"), EnumParser.parseOrNull(LocationLevel.class, level, "level"),
                blankToNull(stateId), blankToNull(districtId), blankToNull(q));
        if (page == null && size == null && filter.isEmpty()) {
            return CommonResponseObject.success(MoneyResponses.plans(planUseCase.plans(CallerContext.tenant())));
        }
        return CommonResponseObject.success(MoneyResponses.plans(planUseCase.search(CallerContext.tenant(), filter,
                new Paging.Query(page == null ? 0 : page, size == null ? 0 : size))));
    }

    @Operation(summary = "Find the plan that applies to a place", description = "Walks from the place up: its own plan, a type default for its type (under its nearest parent, then the country), the nearest parent's plan, the country's plan, then the application's general plan. Returns the plan, the rule that matched (OWN, TYPE_DEFAULT, PARENT, GENERAL), the place the plan belongs to and the place's path. 404 when nothing applies; 400 when the place is not active. Without locationId only the general plan can match.")
    @GetMapping("/plans/resolve")
    public CommonResponseObject resolvePlan(@RequestParam String applicationCode, @RequestParam(required = false) String locationId) {
        return CommonResponseObject.success(PlanResolutionResponse.of(planUseCase.resolve(CallerContext.tenant(), applicationCode, locationId)));
    }

    @Operation(summary = "Add a franchise plan", description = "Administrator. One own plan per application and place (409 on a duplicate), one type default per application, type and parent place or country. Give locationId (own plan), or scopeType with scopeLocationId or countryCode (type default); the area text fields (countryCode, stateCode, stateName, city, districtCode) are deprecated and still work. Payload is a PlanRequest.")
    @PostMapping("/plans")
    public ResponseEntity<CommonResponseObject> createPlan(@Valid @RequestBody CommonRequestObject body) {
        PlanRequest request = requestMapper.requireRequestObject(body, PlanRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(
                MoneyResponses.plan(planUseCase.create(CallerContext.tenant(), CallerContext.userId(), command(request)))));
    }

    @Operation(summary = "Get one franchise plan", description = "Returns the current plan and its place path from the caller's organization, with the fee as {code, value}. A missing plan or a plan in another organization returns 404.")
    @GetMapping("/plans/{planId}")
    public CommonResponseObject getPlan(@PathVariable String planId) {
        return CommonResponseObject.success(MoneyResponses.plan(planUseCase.get(CallerContext.tenant(), planId)));
    }

    @Operation(summary = "Change a franchise plan", description = "Administrator. Replaces the plan's application, place or scope, places and fee (with its currency). Payload is a PlanRequest.")
    @PutMapping("/plans/{planId}")
    public CommonResponseObject updatePlan(@PathVariable String planId, @Valid @RequestBody CommonRequestObject body) {
        PlanRequest request = requestMapper.requireRequestObject(body, PlanRequest.class);
        return CommonResponseObject.success(MoneyResponses.plan(planUseCase.update(CallerContext.tenant(), CallerContext.userId(), planId, command(request))));
    }

    @Operation(summary = "Delete a franchise plan", description = "Administrator. Franchises already opened from the plan keep their terms.")
    @DeleteMapping("/plans/{planId}")
    public CommonResponseObject deletePlan(@PathVariable String planId) {
        planUseCase.delete(CallerContext.tenant(), CallerContext.userId(), planId);
        return CommonResponseObject.success("Franchise plan deleted", null);
    }

    @Operation(summary = "List all franchises", description = "Administrator. Every franchise of the organization with its applications and how many agent places are used. "
            + "activeInDirectOrganization is true on an ACTIVE franchise when the organization is DIRECT today (an administrator should close it).")
    @GetMapping
    public CommonResponseObject listAll() {
        String tenant = CallerContext.tenant();
        List<FranchiseView> franchises = useCase.listAll(tenant);
        return CommonResponseObject.success(MoneyResponses.franchises(franchises, directWithActive(tenant, franchises)));
    }

    @Operation(summary = "Get one franchise", description = "Administrator. Any franchise of the organization whatever its status, with its owner's name and email, its applications and the places used. 404 when the organization has no such franchise.")
    @GetMapping("/{franchiseId}")
    public CommonResponseObject get(@PathVariable String franchiseId) {
        String tenant = CallerContext.tenant();
        FranchiseView franchise = useCase.get(tenant, franchiseId);
        return CommonResponseObject.success(MoneyResponses.franchise(franchise, directWithActive(tenant, List.of(franchise))));
    }

    private boolean directWithActive(String tenant, List<FranchiseView> franchises) {
        return directOrganization != null && directOrganization.directWithActiveFranchises(tenant, franchises);
    }

    @Operation(summary = "Suspend, reactivate or close a franchise", description = "Administrator. A suspended or closed franchise releases the places it covered and can add no agents. Reactivating is refused with 409 when another active franchise now covers one of its places; closing is final. Payload is a FranchiseStatusRequest.")
    @PutMapping("/{franchiseId}/status")
    public CommonResponseObject setStatus(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        FranchiseStatusRequest request = requestMapper.requireRequestObject(body, FranchiseStatusRequest.class);
        return CommonResponseObject.success(MoneyResponses.franchise(useCase.setStatus(CallerContext.tenant(), CallerContext.userId(), franchiseId,
                request.status())));
    }

    @Operation(summary = "List my franchises", description = "The franchises the signed-in person owns.")
    @GetMapping("/mine")
    public CommonResponseObject listMine() {
        return CommonResponseObject.success(MoneyResponses.franchises(useCase.listMine(CallerContext.tenant(), CallerContext.userId())));
    }

    @Operation(summary = "Give a franchise another application", description = "Administrator. The organization must already be subscribed to the application (409 otherwise). Optional templateId, commission and referral become the franchise's own plans in the same transaction. Payload is an ApplicationTermsRequest.")
    @PostMapping("/{franchiseId}/applications")
    public ResponseEntity<CommonResponseObject> addApplication(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        ApplicationTermsRequest request = requestMapper.requireRequestObject(body, ApplicationTermsRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(
                MoneyResponses.franchise(useCase.addApplication(CallerContext.tenant(), CallerContext.userId(), franchiseId, terms(request)))));
    }

    @Operation(summary = "Change an application's agent limit, fee and place", description = "Administrator. The limit cannot go below the agents already placed for it. A place (locationId) may be given or changed; it is refused while another active franchise covers it for the application. Payload is an UpdateApplicationRequest.")
    @PutMapping("/{franchiseId}/applications/{applicationCode}")
    public CommonResponseObject updateApplication(@PathVariable String franchiseId, @PathVariable String applicationCode,
                                                  @Valid @RequestBody CommonRequestObject body) {
        UpdateApplicationRequest request = requestMapper.requireRequestObject(body, UpdateApplicationRequest.class);
        // The fee is in the application's own currency; the use case refuses another one.
        return CommonResponseObject.success(MoneyResponses.franchise(useCase.updateApplication(CallerContext.tenant(), franchiseId,
                new ApplicationTerms(applicationCode, request.agentLimit(), WebMoney.value(request.fee()), request.fee().code())
                        .withLocation(blankToNull(request.locationId())))));
    }

    @Operation(summary = "Ask for more agents", description = "Owner only. Tells the organization's administrator that the owner has reached an application's agent limit and wants more places. Nothing changes until an administrator raises the limit. Payload is a MoreAgentsRequestBody.")
    @PostMapping("/{franchiseId}/applications/{applicationCode}/more-agents")
    public ResponseEntity<CommonResponseObject> requestMoreAgents(@PathVariable String franchiseId, @PathVariable String applicationCode,
                                                                  @Valid @RequestBody CommonRequestObject body) {
        MoreAgentsRequestBody request = requestMapper.requireRequestObject(body, MoreAgentsRequestBody.class);
        useCase.requestMoreAgents(CallerContext.tenant(), CallerContext.userId(), franchiseId, applicationCode, request.agents(), request.note());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(CommonResponseObject.success("Request sent to the administrator", null));
    }

    @Operation(summary = "List the agents of my franchise")
    @GetMapping("/{franchiseId}/agents")
    public CommonResponseObject agents(@PathVariable String franchiseId) {
        return CommonResponseObject.success(useCase.agents(CallerContext.tenant(), CallerContext.userId(), franchiseId));
    }

    @Operation(summary = "Add an agent to my franchise", description = "Owner only, while the chosen application has a place free. Creates the login (signs in with an emailed one-time code), gives it the fixed agent role of that application and lets it use that application. A roleCode in the payload is deprecated and ignored. Payload is an AddAgentRequest.")
    @PostMapping("/{franchiseId}/agents")
    public ResponseEntity<CommonResponseObject> addAgent(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        AddAgentRequest request = requestMapper.requireRequestObject(body, AddAgentRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(useCase.addAgent(CallerContext.tenant(),
                CallerContext.userId(), franchiseId,
                new AddAgentCommand(request.applicationCode(), request.fullName(), request.email(), request.phone()))));
    }

    @Operation(summary = "Remove an agent from my franchise", description = "Owner only. Frees the agent's place; the person keeps what they earned and can still ask for it to be paid out. 404 for an agent that is not in this franchise.")
    @DeleteMapping("/{franchiseId}/agents/{memberId}")
    public CommonResponseObject removeAgent(@PathVariable String franchiseId, @PathVariable String memberId) {
        useCase.removeAgent(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId);
        return CommonResponseObject.success("Agent removed", null);
    }

    @Operation(summary = "Add an agent to any franchise", description = "Administrator. The same as the owner's add, for any active franchise of the organization (404 when there is none): only while the chosen application has a place free; creates or reuses the agent's login and gives it the agent role of that application. Payload is an AddAgentRequest.")
    @PostMapping("/admin/{franchiseId}/agents")
    public ResponseEntity<CommonResponseObject> addAgentAsAdmin(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        AddAgentRequest request = requestMapper.requireRequestObject(body, AddAgentRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(useCase.addAgentAsAdmin(CallerContext.tenant(),
                CallerContext.userId(), franchiseId,
                new AddAgentCommand(request.applicationCode(), request.fullName(), request.email(), request.phone()))));
    }

    @Operation(summary = "Remove an agent from any franchise", description = "Administrator. Frees the agent's place in any active franchise of the organization; the person keeps what they earned. 404 for a franchise or an agent that is not there.")
    @DeleteMapping("/admin/{franchiseId}/agents/{memberId}")
    public CommonResponseObject removeAgentAsAdmin(@PathVariable String franchiseId, @PathVariable String memberId) {
        useCase.removeAgentAsAdmin(CallerContext.tenant(), CallerContext.userId(), franchiseId, memberId);
        return CommonResponseObject.success("Agent removed", null);
    }

    private static PlanCommand command(PlanRequest request) {
        return new PlanCommand(request.applicationCode(), request.countryCode(), request.countryName(), request.stateCode(),
                request.stateName(), request.city(), request.districtCode(), request.agentLimit(), WebMoney.value(request.fee()), Money.codeOf(request.fee()),
                blankToNull(request.locationId()), blankToNull(request.scopeType()), blankToNull(request.scopeLocationId()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ApplicationTerms terms(ApplicationTermsRequest request) {
        return new ApplicationTerms(request.applicationCode(), request.agentLimit(), WebMoney.value(request.fee()), Money.codeOf(request.fee()),
                PackageRequests.choice(request.templateId(), request.commission(), request.referral()), blankToNull(request.locationId()));
    }
}
