package com.railcab.train.admin.account;

import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin read view of linked IRCTC accounts. */
@RestController
@RequestMapping("/api/v1/train/admin/irctc-accounts")
@Tag(name = "Admin IRCTC accounts", description = "IRCTC accounts linked by users.")
public class AdminAccountController {

    private final AdminAccountUseCase accounts;

    /** @param accounts the account use case */
    public AdminAccountController(AdminAccountUseCase accounts) {
        this.accounts = accounts;
    }

    /** Paged list of linked IRCTC accounts. */
    @Operation(summary = "List linked IRCTC accounts", description = "page is one-based.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String query) {
        return ResponseEntity.ok(CommonResponseObject.success(accounts.list(page, pageSize, status, query)));
    }
}
