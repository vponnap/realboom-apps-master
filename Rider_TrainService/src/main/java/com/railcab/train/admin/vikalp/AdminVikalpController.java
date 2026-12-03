package com.railcab.train.admin.vikalp;

import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin Vikalp list. */
@RestController
@RequestMapping("/api/v1/train/admin/vikalp")
@Tag(name = "Admin train Vikalp", description = "Bookings that opted for alternate trains.")
public class AdminVikalpController {

    private final AdminVikalpUseCase vikalp;

    /** @param vikalp the Vikalp use case */
    public AdminVikalpController(AdminVikalpUseCase vikalp) {
        this.vikalp = vikalp;
    }

    /** Bookings in the Vikalp-opted state, newest first. */
    @Operation(summary = "List Vikalp opt-ins")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(vikalp.list(page == null ? 1 : page,
                pageSize == null ? AdminVikalpConstants.DEFAULT_PAGE_SIZE : pageSize)));
    }
}
