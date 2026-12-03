package com.railcab.franchise.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.EventTypeUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/**
 * The event type catalog of the session's organization: the shared codes (with the organization's own overrides) and its own codes.
 * Privileges EVENT_TYPE_LIST, EVENT_TYPE_CREATE and EVENT_TYPE_UPDATE are enforced at the gateway.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/event-types")
@Tag(name = "Event types", description = "The kinds of business event sales and commission plans name.")
public class EventTypeController {

    private final EventTypeUseCase eventTypes;
    private final CommonRequestMapper requestMapper;

    public EventTypeController(EventTypeUseCase eventTypes, CommonRequestMapper requestMapper) {
        this.eventTypes = eventTypes;
        this.requestMapper = requestMapper;
    }

    /** A new event type ({@code POST}) or a change ({@code PUT}, where {@code code} and {@code applicationCode} may be left out). */
    public record EventTypeRequest(@Size(max = 60) String code, @Size(max = 100) String applicationCode, @Size(max = 300) String description,
                                   Boolean locationBased, Boolean active, Long version) {
    }

    /** One event type; {@code shared} when it is the shared row (the organization has no row of its own for the code). */
    public record EventTypeView(String code, String applicationCode, String description, boolean locationBased, boolean active,
                                boolean shared, long version) {

        static EventTypeView of(EventTypeUseCase.View view) {
            var e = view.eventType();
            return new EventTypeView(e.code(), e.applicationCode(), e.description(), e.locationBased(), e.active(), view.shared(), e.version());
        }
    }

    @Operation(summary = "List event types", description = "The catalog in force for the organization, by application and code; optionally one application's and only the active ones.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String applicationCode,
                                     @RequestParam(defaultValue = "false") boolean activeOnly) {
        return CommonResponseObject.success(eventTypes.list(CallerContext.tenant(), applicationCode, activeOnly).stream()
                .map(EventTypeView::of).toList());
    }

    @Operation(summary = "Add an event type", description = "An event type of the organization's own. 409 when the code exists (shared or own). Payload is an EventTypeRequest.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject body) {
        EventTypeRequest r = requestMapper.requireRequestObject(body, EventTypeRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(EventTypeView.of(
                eventTypes.create(CallerContext.tenant(), CallerContext.userId(), command(r)))));
    }

    @Operation(summary = "Change an event type", description = "Description, place flag or active state for the organization; a shared code gets an organization row overriding it. version is required (409 when stale). Payload is an EventTypeRequest.")
    @PutMapping("/{code}")
    public CommonResponseObject update(@PathVariable String code, @Valid @RequestBody CommonRequestObject body) {
        EventTypeRequest r = requestMapper.requireRequestObject(body, EventTypeRequest.class);
        return CommonResponseObject.success(EventTypeView.of(eventTypes.update(CallerContext.tenant(), CallerContext.userId(), code, command(r))));
    }

    private static EventTypeUseCase.Command command(EventTypeRequest r) {
        return new EventTypeUseCase.Command(r.code(), r.applicationCode(), r.description(), r.locationBased(), r.active(), r.version());
    }
}
