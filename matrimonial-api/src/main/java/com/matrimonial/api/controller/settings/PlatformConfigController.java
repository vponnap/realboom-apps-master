package com.matrimonial.api.controller.settings;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.service.config.PlatformConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/config/options")
@RequiredArgsConstructor
public class PlatformConfigController {

    private final PlatformConfigService platformConfigService;

    @GetMapping
    public ResponseEntity<Page<PlatformConfigOptionResponse>> listActiveOptions(@RequestParam DomainEnums.ConfigCategory category,
                                                                                    @RequestParam(required = false) String parentValue,
                                                                                    @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(platformConfigService.listActiveOptions(category, parentValue, pageable));
    }
}
