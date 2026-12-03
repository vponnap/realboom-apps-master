package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.FranchiseRequests.FranchiseParentRequest;
import com.railcab.franchise.application.FranchiseHierarchyService;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Which franchises sit under which: a state franchise over district franchises over city franchises. Administrator calls. */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise hierarchy", description = "A franchise's parent, children and everything below it.")
public class FranchiseHierarchyController {

    private final FranchiseHierarchyService hierarchy;
    private final CommonRequestMapper requestMapper;

    public FranchiseHierarchyController(FranchiseHierarchyService hierarchy, CommonRequestMapper requestMapper) {
        this.hierarchy = hierarchy;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "A franchise's place in the hierarchy",
            description = "Administrator. The franchise's parent, the franchises directly under it, and every franchise below it. 404 when the organization has no such franchise.")
    @GetMapping("/{franchiseId}/hierarchy")
    public CommonResponseObject get(@PathVariable String franchiseId) {
        return CommonResponseObject.success(hierarchy.hierarchy(CallerContext.tenant(), franchiseId));
    }

    @Operation(summary = "Put a franchise under another",
            description = "Administrator. The parent must be an active franchise of the organization, not the franchise itself or one of its sub-franchises, and the chain may have at most the configured number of levels (409 otherwise). A blank parent puts the franchise at the top. Payload is a FranchiseParentRequest.")
    @PutMapping("/{franchiseId}/parent")
    public CommonResponseObject setParent(@PathVariable String franchiseId, @Valid @RequestBody CommonRequestObject body) {
        FranchiseParentRequest request = requestMapper.requireRequestObject(body, FranchiseParentRequest.class);
        return CommonResponseObject.success(hierarchy.setParent(CallerContext.tenant(), CallerContext.userId(), franchiseId,
                request.parentFranchiseId()));
    }
}
