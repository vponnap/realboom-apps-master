package com.railcab.config.city;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.city.dto.CityRequests.CreateCityRequest;
import com.railcab.config.city.dto.CityRequests.UpdateCityRequest;
import com.railcab.config.common.CommonRequestMapper;
import com.railcab.config.common.CommonRequestObject;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.RequestObjectType;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Admin API of the city master. Privileges are enforced at the gateway. */
@RestController
@RequestMapping("/api/v1/config/cities")
@Tag(name = "Cities", description = "City master used for per-city setting overrides and content.")
public class CityController {

    private final CityService cities;
    private final CommonRequestMapper requestMapper;

    public CityController(CityService cities, CommonRequestMapper requestMapper) {
        this.cities = cities;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List cities")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(CommonResponseObject.success(cities.list(activeOnly)));
    }

    @Operation(summary = "Get a city")
    @GetMapping("/{code}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable String code) {
        return ResponseEntity.ok(CommonResponseObject.success(cities.get(code)));
    }

    @Operation(summary = "Create a city", description = "Request payload is a CreateCityRequest.")
    @RequestObjectType(CreateCityRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        CreateCityRequest request = requestMapper.requireRequestObject(commonRequest, CreateCityRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(cities.create(request, CurrentUser.requireId())));
    }

    @Operation(summary = "Change a city", description = "Request payload is an UpdateCityRequest.")
    @RequestObjectType(UpdateCityRequest.class)
    @PatchMapping("/{code}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable String code,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        UpdateCityRequest request = requestMapper.requireRequestObject(commonRequest, UpdateCityRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(cities.update(code, request, CurrentUser.requireId())));
    }

    @Operation(summary = "Deactivate a city", description = "Its overrides are kept; remove them separately if needed.")
    @PatchMapping("/{code}/deactivate")
    public ResponseEntity<CommonResponseObject> deactivate(@PathVariable String code) {
        return ResponseEntity.ok(CommonResponseObject.success(cities.deactivate(code, CurrentUser.requireId())));
    }
}
