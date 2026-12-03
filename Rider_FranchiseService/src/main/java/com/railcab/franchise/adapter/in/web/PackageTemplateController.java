package com.railcab.franchise.adapter.in.web;

import java.util.EnumMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.PackageRequests.PackageTemplateRequest;
import com.railcab.franchise.application.NamedPlanUseCase;
import com.railcab.franchise.application.PackageTemplateUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.packages.PackageTemplateStore;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * The franchise package templates of the organization: per application, the agent places and the named fee, commission and referral
 * plans a franchise follows when an administrator opens it from the package. The organization and the caller come from the token; who
 * may call each endpoint is decided by the gateway privilege catalogue.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/package-templates")
@Tag(name = "Franchise package templates", description = "Reusable franchise packages per application: agent places and the named fee, commission and referral plans they follow.")
public class PackageTemplateController {

    private final PackageTemplateUseCase templates;
    private final CommonRequestMapper requestMapper;
    private final NamedPlanUseCase namedPlans;

    public PackageTemplateController(PackageTemplateUseCase templates, CommonRequestMapper requestMapper, NamedPlanUseCase namedPlans) {
        this.templates = templates;
        this.requestMapper = requestMapper;
        this.namedPlans = namedPlans;
    }

    @Operation(summary = "List package templates", description = "A capped, stable page ordered by name. Filters are optional: applicationCode, active (true or false) and q (part of the name).")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String applicationCode, @RequestParam(required = false) Boolean active,
                                     @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        Map<NamedPlanKind, Map<String, String>> names = names();
        return CommonResponseObject.success(templates.list(CallerContext.tenant(), new PackageTemplateStore.Filter(applicationCode, active, q),
                new Paging.Query(page, size)).map(t -> MoneyResponses.template(t, names)));
    }

    @Operation(summary = "Read a package template")
    @GetMapping("/{id}")
    public CommonResponseObject get(@PathVariable String id) {
        return CommonResponseObject.success(MoneyResponses.template(templates.get(CallerContext.tenant(), id), names()));
    }

    @Operation(summary = "Add a package template", description = "400 for an unknown plan or a plan of another application, 409 when the name is taken in the organization. Payload is a PackageTemplateRequest.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject body) {
        PackageTemplateRequest request = requestMapper.requireRequestObject(body, PackageTemplateRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(
                MoneyResponses.template(templates.create(CallerContext.tenant(), CallerContext.userId(), PackageRequests.command(request)), names())));
    }

    @Operation(summary = "Change a package template, or switch it on or off", description = "Replaces the template; version is required (409 when it is stale), active switches it on or off. A franchise already opened keeps the plans it was linked to. Payload is a PackageTemplateRequest.")
    @PutMapping("/{id}")
    public CommonResponseObject update(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        PackageTemplateRequest request = requestMapper.requireRequestObject(body, PackageTemplateRequest.class);
        return CommonResponseObject.success(MoneyResponses.template(templates.update(CallerContext.tenant(), CallerContext.userId(), id,
                PackageRequests.command(request)), names()));
    }

    /** Code to name of the organization's named plans, per kind, for showing what packages pick. */
    private Map<NamedPlanKind, Map<String, String>> names() {
        Map<NamedPlanKind, Map<String, String>> names = new EnumMap<>(NamedPlanKind.class);
        for (NamedPlanKind kind : NamedPlanKind.values()) {
            names.put(kind, namedPlans.names(CallerContext.tenant(), kind));
        }
        return names;
    }
}
