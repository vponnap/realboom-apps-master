package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.TeamMovementService;
import com.railcab.wallet.application.TeamWalletUseCase;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * A manager's view of their team and the sharing of their own credits with it. Reachable by a signed-in user only; the
 * gateway allows each call by its WALLET_SELF_TEAM_* privilege, and the team itself comes from the organization
 * structure, never from the request.
 */
@RestController
@RequestMapping(ME_BASE + "/team")
@Tag(name = "Team wallet", description = "Share my credits with the people who report to me")
public class TeamWalletController {

    private final TeamWalletUseCase team;
    private final TeamMovementService movement;

    public TeamWalletController(TeamWalletUseCase team, TeamMovementService movement) {
        this.team = team;
        this.movement = movement;
    }

    @Operation(summary = "Where my credits went down my team",
            description = "Me at the top and everyone below me through reporting lines: balance, what came in, what was shared on and what was used, with totals per branch.")
    @GetMapping("/movement")
    public CommonResponseObject myTeamMovement(@RequestParam(required = false) String app,
                                               @RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to) {
        CallerIdentity caller = CurrentUser.requireUser();
        var window = WebInputs.window(from, to);
        return CommonResponseObject.success(movement.movement(caller.tenantId(), caller.userId(), app, window.from(), window.to()));
    }

    @Operation(summary = "The people who report to me", description = "Who I can share credits with, from the organization structure.")
    @GetMapping
    public CommonResponseObject myTeam() {
        CallerIdentity caller = CurrentUser.requireUser();
        return CommonResponseObject.success(team.team(caller));
    }

    @Operation(summary = "Share my credits with people on my team",
            description = "Requires Idempotency-Key. Equal or different amounts, one journal: all or nothing.")
    @RequiresIdempotencyKey
    @PostMapping("/distributions")
    public CommonResponseObject distribute(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                           @Valid @RequestBody WalletRequests.TeamDistributionRequest body) {
        return CommonResponseObject.success(team.distribute(CurrentUser.requireUser(), key, CurrentUser.correlationId(),
                new WalletCommands.TeamDistribution(body.appCode(), body.note(), body.items().stream()
                        .map(i -> new WalletCommands.TeamDistributionItem(i.recipientUserId(), WireAmount.parse(i.amount()))).toList())));
    }
}
