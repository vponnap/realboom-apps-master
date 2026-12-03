package com.matrimonial.api.controller.ops.agent;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AgentResponse;
import com.matrimonial.api.service.agent.AgentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What Ops sees of agents. The accounts themselves are created in UAM (Access Management, Users, role AGENT). */
@RestController
@RequestMapping(ApiPaths.BASE + "/ops/agents")
@RequiredArgsConstructor
public class OpsAgentController {

    private final AgentService agentService;

    @GetMapping
    public ResponseEntity<Page<AgentResponse>> list(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(agentService.listAgents(pageable));
    }
}
