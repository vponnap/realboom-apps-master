package com.railcab.wallet.application;

import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.TeamMember;
import com.railcab.wallet.domain.port.UserDirectory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.railcab.wallet.application.WalletApplicationConstants.MAX_DISTRIBUTION_RECIPIENTS;

/**
 * A manager sharing the credits in their own wallet with the people who report to them: equally or in different
 * amounts, decided by the caller. The team comes from the organization structure in Rider_UAM, so who may receive is
 * never taken from the request. A person who is funded by an admin grant can in turn distribute to their own team, so
 * the money cascades down the structure and every step is a journal.
 */
@Service
public class TeamWalletUseCase {

    private final PostingService posting;
    private final UserDirectory directory;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;

    public TeamWalletUseCase(PostingService posting, UserDirectory directory, AppPolicy appPolicy,
                             IdempotencyService idempotency) {
        this.posting = posting;
        this.directory = directory;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
    }

    /** The people the caller manages; empty for someone with no team. */
    public List<TeamMember> team(CallerIdentity caller) {
        requireUserCaller(caller);
        return directory.directReports(caller.tenantId(), caller.userId());
    }

    /**
     * Moves credits from the caller's wallet to people on their team in one journal.
     *
     * @throws WalletDomainException VALIDATION_ERROR (empty, too many, duplicate or own recipient, bad amount),
     *                               FORBIDDEN (a recipient is not on the caller's team), INSUFFICIENT_BALANCE,
     *                               APP_NOT_ENABLED, DOWNSTREAM_UNAVAILABLE
     */
    public JournalView distribute(CallerIdentity caller, String idempotencyKey, String correlationId,
                                  WalletCommands.TeamDistribution command) {
        requireUserCaller(caller);
        String key = idempotency.requireKey(idempotencyKey);
        String appCode = Inputs.required(command.appCode(), "appCode");
        List<TransferLeg> legs = legs(caller, command);
        CommandContext ctx = CommandContext.of(caller, key, idempotency.hash(JournalType.MEMBER_TRANSFER, caller.userId(),
                appCode, command.note(), legs.stream().map(l -> l.recipientUserId() + "=" + l.amount()).collect(Collectors.joining(","))),
                correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        Set<String> team = directory.directReports(caller.tenantId(), caller.userId()).stream()
                .map(TeamMember::userId).collect(Collectors.toSet());
        for (TransferLeg leg : legs) {
            if (!team.contains(leg.recipientUserId())) {
                throw new WalletDomainException(WalletErrorCode.FORBIDDEN,
                        "You can only share credits with people who report to you");
            }
        }
        return posting.transfer(ctx, caller.userId(), appCode, legs, command.note());
    }

    private static List<TransferLeg> legs(CallerIdentity caller, WalletCommands.TeamDistribution command) {
        List<WalletCommands.TeamDistributionItem> items = command.items();
        if (items == null || items.isEmpty()) {
            throw Inputs.invalid("Choose at least one person to share credits with");
        }
        if (items.size() > MAX_DISTRIBUTION_RECIPIENTS) {
            throw Inputs.invalid("At most " + MAX_DISTRIBUTION_RECIPIENTS + " people can be paid at once");
        }
        Set<String> seen = new HashSet<>();
        List<TransferLeg> legs = new ArrayList<>();
        for (WalletCommands.TeamDistributionItem item : items) {
            String recipient = Inputs.required(item.recipientUserId(), "recipientUserId");
            if (recipient.equals(caller.userId())) {
                throw Inputs.invalid("You can not share credits with yourself");
            }
            if (!seen.add(recipient)) {
                throw Inputs.invalid("Each person can appear only once");
            }
            Money amount = Inputs.positiveAmount(item.amount());
            legs.add(new TransferLeg(recipient, amount));
        }
        return legs;
    }

    private static void requireUserCaller(CallerIdentity caller) {
        if (caller.service()) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "A user token is required");
        }
    }
}
