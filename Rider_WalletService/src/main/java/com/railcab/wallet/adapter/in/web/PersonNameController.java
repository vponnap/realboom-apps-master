package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.PersonNameService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.ADMIN_BASE;

/** Names for the user ids shown on admin wallet screens. */
@RestController
@RequestMapping(ADMIN_BASE + "/people")
@Tag(name = "People", description = "Display names for user ids")
public class PersonNameController {

    private final PersonNameService names;

    public PersonNameController(PersonNameService names) {
        this.names = names;
    }

    @Operation(summary = "Names of people by id", description = "Returns a map of user id to display name; unknown ids are left out and an unavailable directory gives an empty map.")
    @GetMapping("/names")
    public CommonResponseObject names(@RequestParam("ids") String ids) {
        return CommonResponseObject.success(names.names(CurrentUser.requireUser().tenantId(), ids));
    }
}
