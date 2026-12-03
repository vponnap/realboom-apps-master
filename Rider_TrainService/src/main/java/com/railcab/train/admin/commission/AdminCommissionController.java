package com.railcab.train.admin.commission;

import com.railcab.train.admin.commission.dto.CreateTrainClassCommissionRequest;
import com.railcab.train.admin.commission.dto.UpdateTrainClassCommissionRequest;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestObjectType;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin CRUD of the per-class platform commission rules. */
@RestController
@RequestMapping("/api/v1/train/admin/class-commissions")
@Tag(name = "Admin train class commissions", description = "Platform commission per IRCTC class.")
public class AdminCommissionController {

    private final AdminCommissionUseCase commissions;
    private final CommonRequestMapper requestMapper;

    /**
     * @param commissions   the commission use case
     * @param requestMapper unwraps and validates request bodies
     */
    public AdminCommissionController(AdminCommissionUseCase commissions, CommonRequestMapper requestMapper) {
        this.commissions = commissions;
        this.requestMapper = requestMapper;
    }

    /** All rules. */
    @Operation(summary = "List class commissions")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list() {
        return ResponseEntity.ok(CommonResponseObject.success(commissions.list()));
    }

    /** Creates a rule. */
    @Operation(summary = "Create a class commission", description = "Request payload is a CreateTrainClassCommissionRequest.")
    @RequestObjectType(CreateTrainClassCommissionRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        CreateTrainClassCommissionRequest request =
                requestMapper.requireRequestObject(commonRequest, CreateTrainClassCommissionRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(commissions.create(request, CurrentUser.requireId())));
    }

    /** Changes a rule. */
    @Operation(summary = "Update a class commission", description = "Request payload is an UpdateTrainClassCommissionRequest.")
    @RequestObjectType(UpdateTrainClassCommissionRequest.class)
    @PatchMapping("/{id}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable Long id,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        UpdateTrainClassCommissionRequest request =
                requestMapper.requireRequestObject(commonRequest, UpdateTrainClassCommissionRequest.class);
        commissions.update(id, request, CurrentUser.requireId());
        return ResponseEntity.ok(CommonResponseObject.success("Updated", null));
    }

    /** Deletes a rule. */
    @Operation(summary = "Delete a class commission")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable Long id) {
        commissions.delete(id);
        return ResponseEntity.ok(CommonResponseObject.success("Deleted", null));
    }
}
