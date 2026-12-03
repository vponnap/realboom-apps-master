package com.rider.rideservice.controller;

import com.rider.rideservice.service.CancellationReasonService;
import com.rider.rideservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Static cancellation-reason catalog REST surface — backs the cancellation-reason picker shown to riders/drivers. */
@RestController
@RequestMapping("/api/v1/ride")
@RequiredArgsConstructor
@Tag(name = "Cancellation Reasons", description = "Static catalog of ride-cancellation reason codes, each tagged with who it applies to (RIDER, DRIVER, or BOTH).")
public class CancellationReasonController {

    private final CancellationReasonService cancellationReasonService;

    @Operation(summary = "List cancellation reasons",
            description = "Fixed, in-memory catalog — not backed by a database table, so there is no create/update/delete surface for it.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Full reason catalog returned")
    })
    @GetMapping("/cancellation-reasons")
    public ResponseEntity<ResponseObject> list() {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(cancellationReasonService.list()).build());
    }
}
