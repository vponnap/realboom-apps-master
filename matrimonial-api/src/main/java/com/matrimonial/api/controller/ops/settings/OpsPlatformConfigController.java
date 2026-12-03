package com.matrimonial.api.controller.ops.settings;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.CreatePlatformConfigOptionRequest;
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.service.config.PlatformConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/config/options")
@RequiredArgsConstructor
public class OpsPlatformConfigController {

    private final PlatformConfigService platformConfigService;

    @GetMapping
    public ResponseEntity<Page<PlatformConfigOptionResponse>> listAllOptions(@RequestParam DomainEnums.ConfigCategory category,
                                                                                 @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(platformConfigService.listAllOptions(category, pageable));
    }

    @PostMapping
    public ResponseEntity<PlatformConfigOptionResponse> createOption(@Valid @RequestBody CreatePlatformConfigOptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(platformConfigService.createOption(request));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<PlatformConfigOptionResponse> activate(@PathVariable String id) {
        return ResponseEntity.ok(platformConfigService.activate(id));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<PlatformConfigOptionResponse> deactivate(@PathVariable String id) {
        return ResponseEntity.ok(platformConfigService.deactivate(id));
    }
}
