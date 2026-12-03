package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.commission.CommissionBreakdown;
import com.railcab.franchise.domain.commission.CommissionBreakdown.Allocation;
import com.railcab.franchise.domain.commission.CommissionCalculator;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionTierSettings;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.commission.PlaceTypeTierComparison;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.commission.RefundSplit;
import com.railcab.franchise.domain.commission.SaleOperatorType;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.ScopeResolver.Resolved;

/**
 * Posts shared payments to the ledger. The commission plan is the one in force on the day of the event, found by scope precedence
 * (franchise, city and vertical, vertical, platform); the referrer's rate comes from the referral plan in force when the command
 * names none. All entries of one call are stored in one transaction, so an event is posted completely or not at all; the unique key
 * on (organization, event, party, party reference) makes a repeat harmless, also when two calls race. The GST part is booked as one
 * entry under the TAX party and is never shared. Entries keep the plan id and version they were computed with. A command with no
 * franchise is a company-run sale: it is booked with no franchise under the organization's city, vertical or platform plan, and a
 * plan that shares to an owner or agent is refused for it.
 *
 * <p>The place-type tier ({@code franchise.commission.place-type-tier.mode}) adds a plan per type of place between the city and the
 * vertical-wide plan. The place is the one the franchise covers for the payment's vertical. In SHADOW mode the tier is looked up and any
 * difference is logged, but the plan applied, and so every posted amount, is exactly what it was without the tier; OFF does not look
 * at the tier at all.
 */
@Service
public class CommissionLedgerService implements CommissionLedgerUseCase {

    private static final Logger log = LoggerFactory.getLogger(CommissionLedgerService.class);

    private final RuleResolver rules;
    private final LedgerStore ledger;
    private final FranchiseStore franchises;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final CoreSettings settings;
    private final CommissionTierSettings tierSettings;
    private final FranchisePlaceLookup places;

    /** A ledger service without the place-type tier (OFF). */
    public CommissionLedgerService(RuleResolver rules, LedgerStore ledger, FranchiseStore franchises, TransactionTemplate transaction,
                                   Clock clock, CoreSettings settings) {
        this(rules, ledger, franchises, transaction, clock, settings, CommissionTierSettings.off(), null);
    }

    @Autowired
    public CommissionLedgerService(RuleResolver rules, LedgerStore ledger, FranchiseStore franchises, TransactionTemplate transaction,
                                   Clock clock, CoreSettings settings, CommissionTierSettings tierSettings, FranchisePlaceLookup places) {
        this.tierSettings = tierSettings;
        this.places = places;
        this.rules = rules;
        this.ledger = ledger;
        this.franchises = franchises;
        this.transaction = transaction;
        this.clock = clock;
        this.settings = settings;
    }

    @Override
    public Posting post(PostCommand command) {
        String eventId = required(command.eventId(), "Event id");
        String eventType = required(command.eventType(), "Event type");
        String vertical = required(command.vertical(), "Vertical");
        String currency = required(command.currency(), "Currency");
        if (command.occurredOn() == null) {
            throw FranchiseException.invalid("The day of the event is required");
        }
        boolean companyRun = SaleOperatorType.of(command.franchiseId()) == SaleOperatorType.ORGANIZATION;
        if (!companyRun) {
            franchises.find(command.tenantId(), command.franchiseId())
                    .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + command.franchiseId()));
        }
        CommissionPlan plan = findPlan(command, vertical).map(Resolved::rule).orElseThrow(() -> FranchiseException.notFound("No commission plan for " + vertical + " on " + command.occurredOn()));
        Map<CommissionParty, String> refs = command.partyRefs() == null ? Map.of() : command.partyRefs();
        boolean hasReferrer = refs.containsKey(CommissionParty.REFERRER);
        CommissionBreakdown breakdown = CommissionCalculator.calculate(plan, command.gross(), hasReferrer,
                hasReferrer ? referralRate(command, vertical) : ReferralRate.NONE, command.cashbackEarned());
        if (companyRun) {
            // A company-run sale has no owner or agent: a plan that shares to them is a franchise plan, never applied to it.
            breakdown.allocations().stream()
                    .filter(a -> CommissionConstants.FRANCHISE_ONLY_PARTIES.contains(a.party()) && a.amount().signum() != 0)
                    .findFirst()
                    .ifPresent(a -> {
                        throw FranchiseException.invalid("Plan " + plan.id() + " gives " + a.party()
                                + " a share, but a company-run sale has no franchise");
                    });
        }

        List<LedgerEntry> stored = transaction.execute(status -> {
            List<LedgerEntry> done = new ArrayList<>();
            for (Allocation allocation : breakdown.allocations()) {
                append(done, command, eventId, eventType, allocation.party(), refs.getOrDefault(allocation.party(), allocation.party().name()),
                        allocation.amount(), currency, plan);
            }
            append(done, command, eventId, eventType, CommissionParty.TAX, CommissionParty.TAX.name(), breakdown.gst(), currency, plan);
            return done;
        });
        return new Posting(breakdown, stored, stored.isEmpty());
    }

    /** The plan to post with. Looks at the place-type tier only when the mode asks for it and the franchise covers a place for the vertical. */
    private Optional<Resolved<CommissionPlan>> findPlan(PostCommand command, String vertical) {
        var mode = tierSettings.mode();
        PlaceTypeTierComparison found;
        try {
            // a company-run sale has no franchise place, so it never gets the place-type tier
            PlaceKey place = mode.looksUpTier() && places != null && command.franchiseId() != null
                    ? places.placeOf(command.tenantId(), command.franchiseId(), vertical).orElse(null) : null;
            found = rules.commissionPlan(command.tenantId(), command.franchiseId(), command.cityCode(), vertical, command.occurredOn(), place, mode, command.eventType());
        } catch (RuntimeException e) {
            if (mode.appliesTier()) {
                throw e;
            }
            // SHADOW only observes: a failure of the observation must never stop a payment from being shared.
            log.warn("Commission place-type tier ({}) could not be looked up for franchise {}; using the plan without it", mode, command.franchiseId(), e);
            return rules.commissionPlan(command.tenantId(), command.franchiseId(), command.cityCode(), vertical, command.occurredOn(),
                    command.eventType());
        }
        if (found.differs()) {
            Resolved<CommissionPlan> tier = found.withTier().orElseThrow();
            log.info("Commission place-type tier ({}): franchise {} vertical {} on {} would use plan {} v{} from {} instead of {}",
                    mode, command.franchiseId(), vertical, command.occurredOn(), tier.rule().id(), tier.rule().version(), tier.scope().level(),
                    found.applied().map(a -> a.rule().id() + " v" + a.rule().version() + " from " + a.scope().level()).orElse("none"));
        }
        return found.applied();
    }

    private void append(List<LedgerEntry> done, PostCommand command, String eventId, String eventType, CommissionParty party, String partyRef,
                        BigDecimal amount, String currency, CommissionPlan plan) {
        if (amount.signum() == 0) {
            return;
        }
        String franchiseId = SaleOperatorType.of(command.franchiseId()) == SaleOperatorType.ORGANIZATION ? null : command.franchiseId();
        LedgerEntry entry = new LedgerEntry(UUID.randomUUID().toString(), command.tenantId(), franchiseId, eventId, eventType, party,
                partyRef, amount, currency, plan.id(), plan.version(), clock.instant(), null);
        if (ledger.append(entry)) {
            done.add(entry);
        }
    }

    /** The command's own percentage if it gives one, else the referral plan in force, else the default setting. */
    private ReferralRate referralRate(PostCommand command, String vertical) {
        if (command.referralBasisPoints() > 0) {
            return ReferralRate.percentage(command.referralBasisPoints());
        }
        Optional<Resolved<ReferralPlan>> plan = rules.referralPlan(command.tenantId(), command.franchiseId(), command.cityCode(), vertical,
                command.occurredOn());
        return plan.map(p -> p.rule().rate()).orElseGet(() -> ReferralRate.percentage(settings.referralDefaultBasisPoints()));
    }

    @Override
    public List<LedgerEntry> reverse(String tenantId, String eventId) {
        String event = required(eventId, "Event id");
        List<LedgerEntry> originals = ledger.originalsOfEvent(tenantId, event);
        if (originals.isEmpty()) {
            throw FranchiseException.notFound("No ledger entries for event " + event);
        }
        String reversalEventId = CommissionConstants.REVERSAL_EVENT_PREFIX + event;
        return transaction.execute(status -> {
            List<LedgerEntry> done = new ArrayList<>();
            for (LedgerEntry original : originals) {
                LedgerEntry reversal = original.reversal(UUID.randomUUID().toString(), reversalEventId, clock.instant());
                if (ledger.append(reversal)) {
                    done.add(reversal);
                }
            }
            return done;
        });
    }

    @Override
    public PartReversal reversePart(String tenantId, String eventId, String refundEventId, BigDecimal amount, String currency) {
        String event = required(eventId, "Event id");
        String refundEvent = required(refundEventId, "Refund event id");
        if (refundEvent.equals(event)) {
            throw FranchiseException.invalid("A refund needs its own event id");
        }
        List<LedgerEntry> already = ledger.entriesOfEvent(tenantId, refundEvent);
        if (!already.isEmpty()) {
            return new PartReversal(already, true);
        }
        List<LedgerEntry> originals = ledger.originalsOfEvent(tenantId, event);
        if (originals.isEmpty()) {
            throw FranchiseException.notFound("No ledger entries for event " + event);
        }
        if (currency == null || !currency.equalsIgnoreCase(originals.get(0).currency())) {
            throw FranchiseException.invalid("A refund must be in the currency of the sale (" + originals.get(0).currency() + ")");
        }
        Map<String, BigDecimal> refunded = new java.util.HashMap<>();
        for (LedgerEntry earlier : ledger.reversalsOf(tenantId, originals.stream().map(LedgerEntry::id).toList())) {
            refunded.merge(earlier.reversesEntryId(), earlier.amount().abs(), BigDecimal::add);
        }
        Map<String, BigDecimal> parts = RefundSplit.split(originals, refunded, amount);
        List<LedgerEntry> stored = transaction.execute(status -> {
            List<LedgerEntry> done = new ArrayList<>();
            for (LedgerEntry original : originals) {
                BigDecimal part = parts.get(original.id());
                if (part == null) {
                    continue;
                }
                LedgerEntry entry = new LedgerEntry(UUID.randomUUID().toString(), tenantId, original.franchiseId(), refundEvent,
                        original.eventType(), original.party(), original.partyRef(), part.negate(), original.currency(),
                        original.planId(), original.planVersion(), clock.instant(), original.id());
                if (ledger.append(entry)) {
                    done.add(entry);
                }
            }
            return done;
        });
        return new PartReversal(stored, false);
    }

    @Override
    public Map<CommissionParty, BigDecimal> totals(String tenantId, String franchiseId) {
        return ledger.totalsByParty(tenantId, franchiseId);
    }

    private static String required(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }
}
