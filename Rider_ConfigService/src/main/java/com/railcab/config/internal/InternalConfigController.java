package com.railcab.config.internal;

import java.util.Arrays;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.changerequest.ChangeRequestApplyService;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.ChangesFeedService;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.dto.ChangeOutcomeView;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Service-to-service endpoints (X-Rider-Service-Token, or a SERVICE bearer token for the Workflow callback). Not
 * meant for the public gateway route.
 */
@RestController
@RequestMapping("/api/v1/config/internal")
@Tag(name = "Internal", description = "Used by other Rider services and by Rider_WorkflowService.")
public class InternalConfigController {

    private final SettingResolver resolver;
    private final ChangesFeedService feed;
    private final ChangeRequestApplyService applyService;

    public InternalConfigController(SettingResolver resolver, ChangesFeedService feed, ChangeRequestApplyService applyService) {
        this.resolver = resolver;
        this.feed = feed;
        this.applyService = applyService;
    }

    @Operation(summary = "Resolve settings", description = "Effective values for an optional city; all keys when keys is omitted.")
    @GetMapping("/resolve")
    public ResponseEntity<CommonResponseObject> resolve(@RequestParam(required = false) String city,
                                                        @RequestParam(required = false) List<String> keys) {
        List<String> wanted = keys == null ? null : keys.stream()
                .flatMap(k -> Arrays.stream(k.split(","))).map(String::trim).filter(k -> !k.isEmpty()).toList();
        return ResponseEntity.ok(CommonResponseObject.success(resolver.resolve(city, wanted)));
    }

    @Operation(summary = "Changes since a version", description = "Polling fallback for services that missed an event.")
    @GetMapping("/changes")
    public ResponseEntity<CommonResponseObject> changes(@RequestParam(defaultValue = "0") long since) {
        return ResponseEntity.ok(CommonResponseObject.success(feed.since(since)));
    }

    @Operation(summary = "Apply an approved change",
            description = "Called by Rider_WorkflowService after approval. 200 applied (or already applied), 409 stale.")
    @PostMapping(value = "/changes/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> apply(@RequestBody String body) {
        ChangeOutcome outcome = applyService.apply(body);
        return ResponseEntity.ok(CommonResponseObject.success(
                new ChangeOutcomeView(outcome.status().name(), outcome.version(), outcome.changeRequestId(),
                        outcome.effectiveFrom())));
    }
}
