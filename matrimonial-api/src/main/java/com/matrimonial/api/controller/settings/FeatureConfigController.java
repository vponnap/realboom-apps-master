package com.matrimonial.api.controller.settings;

import com.matrimonial.api.config.ApiPaths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Switches the clients need to render correctly - today just whether checkout buttons should exist. */
@RestController
@RequestMapping(ApiPaths.BASE + "/config/features")
public class FeatureConfigController {

    private final boolean onlinePaymentsEnabled;

    public FeatureConfigController(@Value("${app.payments.online-enabled:false}") boolean onlinePaymentsEnabled) {
        this.onlinePaymentsEnabled = onlinePaymentsEnabled;
    }

    @GetMapping
    public ResponseEntity<Map<String, Boolean>> features() {
        return ResponseEntity.ok(Map.of("onlinePaymentsEnabled", onlinePaymentsEnabled));
    }
}
