package com.matrimonial.api.controller.search;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.SearchRequest;
import com.matrimonial.api.dto.SearchResultResponse;
import com.matrimonial.api.service.search.ProfileSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Member search; the work is done by Rider_SearchAPI (see {@link ProfileSearchService}). */
@RestController
@RequestMapping(ApiPaths.BASE + "/profiles")
@RequiredArgsConstructor
public class SearchController {

    private final ProfileSearchService searchService;
    private final com.matrimonial.api.service.ratelimit.BrowseRateLimiter browseLimiter;

    /** Most results one search call may return, so a single call cannot copy the member base. */
    private static final int MAX_PAGE_SIZE = 50;

    @GetMapping("/search")
    public ResponseEntity<Page<SearchResultResponse>> search(Authentication authentication,
                                                               @ModelAttribute SearchRequest request,
                                                               @PageableDefault(size = 20) Pageable pageable) {
        browseLimiter.checkSearch(authentication.getName());
        Pageable capped = org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), MAX_PAGE_SIZE), pageable.getSort());
        return ResponseEntity.ok(searchService.search(authentication.getName(), request, capped));
    }
}
