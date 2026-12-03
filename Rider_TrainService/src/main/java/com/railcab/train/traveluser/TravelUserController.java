package com.railcab.train.traveluser;

import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestObjectType;
import com.railcab.train.security.CurrentUser;
import com.railcab.train.traveluser.dto.CreateTravelUserRequest;
import com.railcab.train.traveluser.dto.PatchTravelUserRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

import java.util.Map;

/** Thin HTTP layer for saved passengers. The owner always comes from the token. */
@RestController
@RequestMapping("/api/v1/train/travel-users")
@Tag(name = "Travel users", description = "Saved co-passengers of the signed-in user, used to prefill train bookings.")
public class TravelUserController {

    private final TravelUserServiceUseCase service;
    private final CommonRequestMapper requestMapper;

    /**
     * Creates the controller.
     *
     * @param service       use case
     * @param requestMapper request envelope mapper
     */
    public TravelUserController(TravelUserServiceUseCase service, CommonRequestMapper requestMapper) {
        this.service = service;
        this.requestMapper = requestMapper;
    }

    /** Lists the caller's saved passengers. */
    @Operation(summary = "List saved passengers")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list() {
        return ResponseEntity.ok(CommonResponseObject.success(
                service.list(new TravelUserServiceUseCase.ListInput(CurrentUser.requireId())).items()));
    }

    /** Saves a passenger. */
    @Operation(summary = "Save a passenger", description = "Payload is a CreateTravelUserRequest. Gender codes: M, F, T.")
    @RequestObjectType(CreateTravelUserRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        CreateTravelUserRequest request = requestMapper.requireRequestObject(commonRequest, CreateTravelUserRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success("Passenger saved",
                service.create(new TravelUserServiceUseCase.CreateInput(userId, request)).item()));
    }

    /** Updates a passenger. */
    @Operation(summary = "Update a saved passenger", description = "Payload is a PatchTravelUserRequest; 404 if the passenger is not the caller's.")
    @RequestObjectType(PatchTravelUserRequest.class)
    @PatchMapping("/{id}")
    public ResponseEntity<CommonResponseObject> patch(@Parameter(description = "Passenger id") @PathVariable Long id,
                                                      @Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        PatchTravelUserRequest request = requestMapper.requireRequestObject(commonRequest, PatchTravelUserRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success("Passenger updated",
                service.patch(new TravelUserServiceUseCase.PatchInput(userId, id, request)).item()));
    }

    /** Deletes a passenger. */
    @Operation(summary = "Delete a saved passenger", description = "404 if the passenger is not the caller's.")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@Parameter(description = "Passenger id") @PathVariable Long id) {
        String userId = CurrentUser.requireId();
        Long removed = service.delete(new TravelUserServiceUseCase.DeleteInput(userId, id)).id();
        return ResponseEntity.ok(CommonResponseObject.success("Passenger deleted", Map.of("id", removed)));
    }
}
