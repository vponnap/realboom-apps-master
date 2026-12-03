package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.SetupChecklistUseCase;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The organization set-up checklist for staff (privilege {@code FRANCHISE_SETUP_CHECKLIST_READ}). The organization is always
 * the caller's own, from the token. Reads only.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/setup-checklist")
@Tag(name = "Setup checklist", description = "What the organization still has to set up for its operating model.")
public class SetupChecklistController {

    private final SetupChecklistUseCase checklists;

    public SetupChecklistController(SetupChecklistUseCase checklists) {
        this.checklists = checklists;
    }

    @Operation(summary = "The set-up checklist",
            description = "The operating model in force today, whether places are loaded, and per subscribed application whether a commission plan is in force and, for FRANCHISE and HYBRID organizations, whether a package template and a franchise plan exist. 503 when UAM cannot answer.")
    @GetMapping
    public CommonResponseObject checklist() {
        return CommonResponseObject.success(SetupChecklistResponse.from(checklists.checklist(CallerContext.tenant())));
    }
}
