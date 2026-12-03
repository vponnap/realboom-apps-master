package com.matrimonial.api.controller.settings;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.service.config.PlatformConfigService;

import lombok.RequiredArgsConstructor;

/**
 * The reference lists (religion, community, country, state, city, ...) for a screen that has no sign-in yet, such as the public
 * sign-up form. Read-only and limited to the active options of those lists, which are not personal data. A page is capped so one
 * request cannot ask for an unbounded list.
 */
@RestController
@RequestMapping(ApiPaths.PUBLIC_CONFIG_OPTIONS)
@RequiredArgsConstructor
public class PublicPlatformConfigController {

    /** Biggest page a public caller may ask for (the longest list, the cities, is well below it). */
    static final int MAX_PAGE_SIZE = 1000;

    private final PlatformConfigService platformConfigService;

    @GetMapping
    public ResponseEntity<Page<PlatformConfigOptionResponse>> listActiveOptions(@RequestParam DomainEnums.ConfigCategory category,
                                                                                    @RequestParam(required = false) String parentValue,
                                                                                    @PageableDefault(size = 500) Pageable pageable) {
        Pageable capped = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        return ResponseEntity.ok(platformConfigService.listActiveOptions(category, parentValue, capped));
    }
}
