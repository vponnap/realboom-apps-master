package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.AgentDealRequests.AgentDealRequest;
import com.railcab.franchise.application.AgentDealUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.deal.PayoutCycle;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * The agent deal: the franchise owner sets and reads an agent's commission rate and payout terms; the agent reads their own. The
 * organization and the caller come from the token; who may call each endpoint is decided by the gateway privilege catalogue.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise agent deals", description = "Per-agent commission rate and payout terms, effective-dated with a notice period.")
public class AgentDealController {

    private final AgentDealUseCase deals;
    private final CommonRequestMapper requestMapper;

    public AgentDealController(AgentDealUseCase deals, CommonRequestMapper requestMapper) {
        this.deals = deals;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "Set an agent's deal", description = "Franchise owner. Adds a new version of the deal; the rate must be within the platform bounds (400). A change starts at least the notice period from today and replaces an announced change that has not started; earnings already accrued are never repriced. 404 when the caller does not own the franchise or the person is not its agent. Payload is an AgentDealRequest.")
    @PutMapping("/{franchiseId}/agents/{agentUserId}/deal")
    public CommonResponseObject set(@PathVariable String franchiseId, @PathVariable String agentUserId, @Valid @RequestBody CommonRequestObject body) {
        AgentDealRequest r = requestMapper.requireRequestObject(body, AgentDealRequest.class);
        String currency = WebMoney.ruleCurrency(null, r.minimumPayoutAmount(), r.payoutFeeAmount());
        return CommonResponseObject.success(MoneyResponses.sheet(deals.set(CallerContext.tenant(), CallerContext.userId(),
                new AgentDealUseCase.SetCommand(franchiseId, r.applicationCode(), agentUserId, r.rateBp(), r.effectiveFrom(),
                        WebMoney.value(r.minimumPayoutAmount()), WebMoney.value(r.payoutFeeAmount()),
                        EnumParser.parseOrNull(PayoutCycle.class, r.payoutCycle(), "payoutCycle"), currency))));
    }

    @Operation(summary = "Read an agent's deal", description = "Franchise owner. The version in effect today, the announced changes and the history.")
    @GetMapping("/{franchiseId}/agents/{agentUserId}/deal")
    public CommonResponseObject read(@PathVariable String franchiseId, @PathVariable String agentUserId, @RequestParam String applicationCode) {
        return CommonResponseObject.success(MoneyResponses.sheet(deals.read(CallerContext.tenant(), CallerContext.userId(), franchiseId, applicationCode,
                agentUserId)));
    }

    @Operation(summary = "Read my deal", description = "The signed-in agent's own deals (rate, payout terms, announced changes, history), the platform rules and the latest earnings with the plan version each was computed from.")
    @GetMapping("/deals/mine")
    public CommonResponseObject mine() {
        return CommonResponseObject.success(MoneyResponses.myDeals(deals.mine(CallerContext.tenant(), CallerContext.userId())));
    }
}
