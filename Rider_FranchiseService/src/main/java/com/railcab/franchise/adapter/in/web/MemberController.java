package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.MemberQueryUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.Paging;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The members of the signed-in owner's franchise, with the places used of the places allowed. The owner is the token subject. */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise members", description = "Members of a franchise with their place counts.")
public class MemberController {

    private final MemberQueryUseCase members;

    public MemberController(MemberQueryUseCase members) {
        this.members = members;
    }

    @Operation(summary = "List the members of any franchise", description = "Administrator. The same page as the owner's list, for any franchise of the organization whatever its status (404 when there is none).")
    @GetMapping("/admin/{franchiseId}/members")
    public CommonResponseObject adminMembers(@PathVariable String franchiseId, @RequestParam(required = false) String applicationCode,
                                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(members.membersAsAdmin(CallerContext.tenant(), franchiseId, applicationCode,
                new Paging.Query(page, size)));
    }

    @Operation(summary = "List the members of my franchise", description = "One page of the members that use a place, by name, with agentCount of agentLimit per application. Owner only (404 for anyone else).")
    @GetMapping("/{franchiseId}/members")
    public CommonResponseObject members(@PathVariable String franchiseId, @RequestParam(required = false) String applicationCode,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(members.members(CallerContext.tenant(), CallerContext.userId(), franchiseId, applicationCode,
                new Paging.Query(page, size)));
    }
}
