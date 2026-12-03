package com.matrimonial.api.controller.ops.review;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.ReportDecisionRequest;
import com.matrimonial.api.dto.ReportResponse;
import com.matrimonial.api.service.ops.ReportReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/reports")
@RequiredArgsConstructor
public class OpsReportController {

    private final ReportReviewService reportReviewService;

    @GetMapping
    public ResponseEntity<Page<ReportResponse>> reviewQueue(@RequestParam(required = false) DomainEnums.ReportStatus status,
                                                              @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(reportReviewService.reviewQueue(status, pageable));
    }

    @PostMapping("/{reportId}/dismiss")
    public ResponseEntity<ReportResponse> dismiss(Authentication authentication, @PathVariable String reportId,
                                                    @Valid @RequestBody(required = false) ReportDecisionRequest request) {
        return ResponseEntity.ok(reportReviewService.dismiss(authentication.getName(), reportId,
                request != null ? request : new ReportDecisionRequest()));
    }

    @PostMapping("/{reportId}/action")
    public ResponseEntity<ReportResponse> action(Authentication authentication, @PathVariable String reportId,
                                                   @Valid @RequestBody ReportDecisionRequest request) {
        return ResponseEntity.ok(reportReviewService.action(authentication.getName(), reportId, request));
    }
}
