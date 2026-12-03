package com.railcab.franchise.adapter.in.web;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Service-to-service lookups: a franchise by the code a customer or driver typed when registering (for the application's own
 * service), and the franchises a user belongs to (for the token claim Rider_UAM puts in the session). Reachable with the
 * shared {@code X-Rider-Service-Token} only, never with an end-user token, and not in the gateway's privilege catalogue.
 * The organization is named by the caller, since a service has no organization of its own.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE)
@Tag(name = "Franchises (internal)", description = "Service-to-service lookups of franchises.")
public class InternalFranchiseController {

    private final FranchiseUseCase franchises;
    private final com.railcab.franchise.application.FranchiseHierarchyService hierarchy;

    /** A controller whose claims never include the franchises below an owner's (tests of the plain lookups). */
    public InternalFranchiseController(FranchiseUseCase franchises) {
        this(franchises, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public InternalFranchiseController(FranchiseUseCase franchises, com.railcab.franchise.application.FranchiseHierarchyService hierarchy) {
        this.franchises = franchises;
        this.hierarchy = hierarchy;
    }

    /** What a service needs to link a record to a franchise; {@code found} is false for an unknown code or one that does not offer the application. */
    public record FranchiseRef(boolean found, String franchiseId, String code, List<String> applications) {
        static FranchiseRef missing() {
            return new FranchiseRef(false, null, null, List.of());
        }
    }

    @Operation(summary = "A franchise by its code",
            description = "The active franchise with this code in the organization. With applicationCode, it is only found when the franchise has that application, so a customer cannot be linked to a franchise that does not offer the application they joined.")
    @GetMapping("/by-code/{code}")
    public ResponseEntity<CommonResponseObject> byCode(@PathVariable String code, @RequestParam String tenantId,
                                                       @RequestParam(required = false) String applicationCode) {
        FranchiseRef ref = franchises.byCode(tenantId, code)
                .filter(franchise -> applicationCode == null || applicationCode.isBlank() || franchise.application(applicationCode.trim()).isPresent())
                .map(franchise -> new FranchiseRef(true, franchise.unitId(), franchise.code(),
                        franchise.applications().stream().map(ApplicationView::applicationCode).toList()))
                .orElseGet(FranchiseRef::missing);
        return ResponseEntity.ok(CommonResponseObject.success(ref));
    }

    @Operation(summary = "The franchises of a user",
            description = "Ids of the active franchises the user owns plus those where they are an active agent, sorted: the franchiseIds claim of their token.")
    @GetMapping("/claims")
    public ResponseEntity<CommonResponseObject> claims(@RequestParam String tenantId, @RequestParam String userId) {
        List<String> ids = franchises.franchiseIdsOf(tenantId, userId);
        if (hierarchy != null && hierarchy.ownerSeesDescendants()) {
            // An owner also gets the franchises below theirs (when the hierarchy setting is on); an agent never does.
            List<String> owned = franchises.roleFranchiseIdsOf(tenantId, userId).owned();
            List<String> expanded = hierarchy.withDescendants(tenantId, owned);
            if (expanded.size() != owned.size()) {
                java.util.Set<String> merged = new java.util.TreeSet<>(ids);
                merged.addAll(expanded);
                ids = List.copyOf(merged);
            }
        }
        return ResponseEntity.ok(CommonResponseObject.success(ids));
    }

    @Operation(summary = "The franchises of a user, owner and agent apart",
            description = "The active franchises the user owns (owned) and the ones where they are an active agent (agent), sorted: the ownedFranchiseIds and agentFranchiseIds claims of their token.")
    @GetMapping("/claims/roles")
    public ResponseEntity<CommonResponseObject> claimRoles(@RequestParam String tenantId, @RequestParam String userId) {
        com.railcab.franchise.domain.FranchiseRoleIds roles = franchises.roleFranchiseIdsOf(tenantId, userId);
        if (hierarchy != null && hierarchy.ownerSeesDescendants()) {
            roles = new com.railcab.franchise.domain.FranchiseRoleIds(hierarchy.withDescendants(tenantId, roles.owned()), roles.agent());
        }
        return ResponseEntity.ok(CommonResponseObject.success(roles));
    }
}
