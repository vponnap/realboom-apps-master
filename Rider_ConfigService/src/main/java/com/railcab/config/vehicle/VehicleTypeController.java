package com.railcab.config.vehicle;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.CommonRequestMapper;
import com.railcab.config.common.CommonRequestObject;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.RequestObjectType;
import com.railcab.config.security.CurrentUser;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CitySwitchRequest;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.CreateVehicleTypeRequest;
import com.railcab.config.vehicle.dto.VehicleTypeRequests.UpdateVehicleTypeRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Admin API of the vehicle-type catalogue. Privileges are enforced at the gateway. */
@RestController
@RequestMapping("/api/v1/config/vehicle-types")
@Tag(name = "Vehicle types", description = "What can be booked (bike, scooty, auto, cabs) and the passengers each seats.")
public class VehicleTypeController {

    private final VehicleTypeService vehicleTypes;
    private final CommonRequestMapper requestMapper;

    public VehicleTypeController(VehicleTypeService vehicleTypes, CommonRequestMapper requestMapper) {
        this.vehicleTypes = vehicleTypes;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List vehicle types",
            description = "With cityCode each type says whether it is available in that city; availableOnly drops the others.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String cityCode,
                                                     @RequestParam(defaultValue = "false") boolean availableOnly) {
        return ResponseEntity.ok(CommonResponseObject.success(vehicleTypes.list(cityCode, availableOnly)));
    }

    @Operation(summary = "Get a vehicle type")
    @GetMapping("/{code}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String code) {
        return ResponseEntity.ok(CommonResponseObject.success(vehicleTypes.get(code)));
    }

    @Operation(summary = "Create a vehicle type", description = "Request payload is a CreateVehicleTypeRequest.")
    @RequestObjectType(CreateVehicleTypeRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        CreateVehicleTypeRequest request = requestMapper.requireRequestObject(commonRequest, CreateVehicleTypeRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(vehicleTypes.create(request, CurrentUser.requireId())));
    }

    @Operation(summary = "Change a vehicle type", description = "Request payload is an UpdateVehicleTypeRequest.")
    @RequestObjectType(UpdateVehicleTypeRequest.class)
    @PatchMapping("/{code}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable String code,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        UpdateVehicleTypeRequest request = requestMapper.requireRequestObject(commonRequest, UpdateVehicleTypeRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(vehicleTypes.update(code, request, CurrentUser.requireId())));
    }

    @Operation(summary = "Switch a vehicle type off by default", description = "A city with an explicit on switch keeps it.")
    @PatchMapping("/{code}/deactivate")
    public ResponseEntity<CommonResponseObject> deactivate(@PathVariable String code) {
        return ResponseEntity.ok(CommonResponseObject.success(vehicleTypes.deactivate(code, CurrentUser.requireId())));
    }

    @Operation(summary = "List a vehicle type's city switches")
    @GetMapping("/{code}/cities")
    public ResponseEntity<CommonResponseObject> citySwitches(@PathVariable String code) {
        return ResponseEntity.ok(CommonResponseObject.success(vehicleTypes.citySwitches(code)));
    }

    @Operation(summary = "Switch a vehicle type on or off for a city", description = "Request payload is a CitySwitchRequest.")
    @RequestObjectType(CitySwitchRequest.class)
    @PutMapping("/{code}/cities/{cityCode}")
    public ResponseEntity<CommonResponseObject> setCitySwitch(@PathVariable String code, @PathVariable String cityCode,
                                                              @Valid @RequestBody CommonRequestObject commonRequest) {
        CitySwitchRequest request = requestMapper.requireRequestObject(commonRequest, CitySwitchRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(
                vehicleTypes.setCitySwitch(code, cityCode, request, CurrentUser.requireId())));
    }
}
