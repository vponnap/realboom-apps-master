package com.railcab.train.admin.traveluser;

import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin read view of saved passengers. */
@RestController
@RequestMapping("/api/v1/train/admin/travel-users")
@Tag(name = "Admin train travel users", description = "Saved passengers of all users.")
public class AdminTravelUserController {

    private final AdminTravelUserUseCase travelUsers;

    /** @param travelUsers the travel user use case */
    public AdminTravelUserController(AdminTravelUserUseCase travelUsers) {
        this.travelUsers = travelUsers;
    }

    /** Paged list of saved passengers. */
    @Operation(summary = "List saved passengers", description = "page is one-based.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize,
                                                     @RequestParam(required = false) String gender,
                                                     @RequestParam(required = false) String query) {
        return ResponseEntity.ok(CommonResponseObject.success(travelUsers.list(page, pageSize, gender, query)));
    }
}
