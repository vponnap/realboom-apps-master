package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.RuleSummaryUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.rule.RuleKind;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The counts behind the summary cards of the four rule lists: how many rules there are in all, in force, not started and closed, over
 * every page and with the same filter as the list. These paths sit under the list's {@code /{id}} read paths, so the gateway gates them
 * with the same read privilege; the organization always comes from the token.
 */
@RestController
@RequestMapping(WebConstants.BASE)
@Tag(name = "Franchise money rule summaries", description = "Counts of fee schedules, commission plans, referral plans and payout rules by phase.")
public class RuleSummaryController {

    private final RuleSummaryUseCase summaries;

    public RuleSummaryController(RuleSummaryUseCase summaries) {
        this.summaries = summaries;
    }

    @Operation(summary = "Fee schedule counts by phase", description = "total, inForce, upcoming and ended over every page; today is the caller's local day (YYYY-MM-DD).")
    @GetMapping("/fee-schedules/summary")
    public CommonResponseObject feeSummary(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                           @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                           @RequestParam(required = false) String activeOn, @RequestParam String today) {
        return summary(RuleKind.FEE_SCHEDULE, scopeLevel, franchiseId, cityCode, vertical, activeOn, today);
    }

    @Operation(summary = "Commission plan counts by phase")
    @GetMapping("/commission-plans/summary")
    public CommonResponseObject planSummary(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                            @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                            @RequestParam(required = false) String activeOn, @RequestParam String today) {
        return summary(RuleKind.COMMISSION_PLAN, scopeLevel, franchiseId, cityCode, vertical, activeOn, today);
    }

    @Operation(summary = "Referral plan counts by phase")
    @GetMapping("/referral-plans/summary")
    public CommonResponseObject referralSummary(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                                @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                                @RequestParam(required = false) String activeOn, @RequestParam String today) {
        return summary(RuleKind.REFERRAL_PLAN, scopeLevel, franchiseId, cityCode, vertical, activeOn, today);
    }

    @Operation(summary = "Payout rule counts by phase")
    @GetMapping("/payout-rules/summary")
    public CommonResponseObject payoutSummary(@RequestParam(required = false) String scopeLevel, @RequestParam(required = false) String franchiseId,
                                              @RequestParam(required = false) String cityCode, @RequestParam(required = false) String vertical,
                                              @RequestParam(required = false) String activeOn, @RequestParam String today) {
        return summary(RuleKind.PAYOUT_RULE, scopeLevel, franchiseId, cityCode, vertical, activeOn, today);
    }

    private CommonResponseObject summary(RuleKind kind, String scopeLevel, String franchiseId, String cityCode, String vertical, String activeOn,
                                         String today) {
        return CommonResponseObject.success(summaries.summary(CallerContext.tenant(), kind,
                CoreWebMapper.filter(scopeLevel, franchiseId, cityCode, vertical, activeOn), CoreWebMapper.requiredDay(today, "today")));
    }
}
