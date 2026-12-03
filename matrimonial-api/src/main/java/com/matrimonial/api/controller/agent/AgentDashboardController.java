package com.matrimonial.api.controller.agent;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.engagement.AgentDashboardResponse;
import com.matrimonial.api.service.agent.AgentDashboardService;
import com.matrimonial.api.service.identity.CallerTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in agent's own numbers: customers, leads by stage, meetings this week, overdue requests, marriages. */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent")
@RequiredArgsConstructor
public class AgentDashboardController {

    private final AgentDashboardService dashboardService;

    @GetMapping("/dashboard")
    public ResponseEntity<AgentDashboardResponse> dashboard(Authentication authentication) {
        return ResponseEntity.ok(dashboardService.dashboard(CallerTenant.of(authentication), authentication.getName()));
    }
}
