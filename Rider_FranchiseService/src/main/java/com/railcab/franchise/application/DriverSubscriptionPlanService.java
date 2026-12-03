package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.subscription.DriverSubscriptionConstants;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlanStore;
import com.railcab.franchise.domain.subscription.SubscriptionRules;

/**
 * Driver subscription plans of the session's organization. A plan for a franchise must name a franchise of the same organization;
 * its period and franchise never change (a different one is a new plan), so a driver's renewal always knows what it renews. A changed
 * price applies from the next charge.
 */
@Service
public class DriverSubscriptionPlanService implements DriverSubscriptionPlanUseCase {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final DriverSubscriptionPlanStore plans;
    private final FranchiseStore franchises;
    private final Clock clock;

    public DriverSubscriptionPlanService(DriverSubscriptionPlanStore plans, FranchiseStore franchises, Clock clock) {
        this.plans = plans;
        this.franchises = franchises;
        this.clock = clock;
    }

    @Override
    public List<DriverSubscriptionPlan> list(String tenantId, String franchiseId, boolean includeInactive) {
        return plans.list(tenantId, blankToNull(franchiseId), includeInactive);
    }

    @Override
    public DriverSubscriptionPlan create(String tenantId, String actorUserId, Command command) {
        String franchiseId = blankToNull(command.franchiseId());
        if (franchiseId != null && franchises.find(tenantId, franchiseId).isEmpty()) {
            throw FranchiseException.notFound("Franchise not found: " + franchiseId);
        }
        if (command.period() == null) {
            throw FranchiseException.invalid("The period is required (DAILY, WEEKLY or MONTHLY)");
        }
        LocalDate from = command.effectiveFrom() == null ? SubscriptionRules.today(clock) : command.effectiveFrom();
        DriverSubscriptionPlan plan = new DriverSubscriptionPlan(UUID.randomUUID().toString(), tenantId, franchiseId, name(command.name()),
                command.period(), price(command.price()), currency(command.currency()), cashback(command.cashbackPercent()),
                command.active() == null || command.active(), from, until(from, command.effectiveTo()), 0);
        plans.insert(plan, actorUserId, clock.instant());
        return plan;
    }

    @Override
    public DriverSubscriptionPlan update(String tenantId, String actorUserId, String planId, Command command) {
        DriverSubscriptionPlan current = plans.find(tenantId, planId)
                .orElseThrow(() -> FranchiseException.notFound("Subscription plan not found: " + planId));
        if (command.version() == null) {
            throw FranchiseException.invalid("The version is required");
        }
        LocalDate from = command.effectiveFrom() == null ? current.effectiveFrom() : command.effectiveFrom();
        DriverSubscriptionPlan changed = new DriverSubscriptionPlan(current.id(), tenantId, current.franchiseId(), name(command.name()),
                current.period(), price(command.price()), command.currency() == null ? current.currency() : currency(command.currency()),
                command.cashbackPercent() == null ? current.cashbackPercent() : cashback(command.cashbackPercent()),
                command.active() == null ? current.active() : command.active(), from, until(from, command.effectiveTo()),
                command.version() + 1);
        if (!plans.update(changed, command.version(), actorUserId, clock.instant())) {
            throw FranchiseException.conflict("The plan was changed by someone else; reload it and try again");
        }
        return changed;
    }

    private static String name(String name) {
        if (name == null || name.isBlank()) {
            throw FranchiseException.invalid("The plan name is required");
        }
        if (name.trim().length() > DriverSubscriptionConstants.MAX_PLAN_NAME_LENGTH) {
            throw FranchiseException.invalid("The plan name is longer than " + DriverSubscriptionConstants.MAX_PLAN_NAME_LENGTH);
        }
        return name.trim();
    }

    private static BigDecimal price(BigDecimal price) {
        if (price == null || price.signum() <= 0) {
            throw FranchiseException.invalid("The price must be more than zero");
        }
        if (price.stripTrailingZeros().scale() > DriverSubscriptionConstants.MONEY_SCALE) {
            throw FranchiseException.invalid("The price has more than two decimals");
        }
        return price.setScale(DriverSubscriptionConstants.MONEY_SCALE);
    }

    private static String currency(String currency) {
        if (currency == null || currency.isBlank()) {
            return FranchiseConstants.DEFAULT_CURRENCY;
        }
        String code = currency.trim().toUpperCase(java.util.Locale.ROOT);
        if (!code.matches(DriverSubscriptionConstants.CURRENCY_PATTERN)) {
            throw FranchiseException.invalid("The currency must be a three-letter code");
        }
        return code;
    }

    private static BigDecimal cashback(BigDecimal percent) {
        if (percent == null) {
            return DriverSubscriptionConstants.DEFAULT_CASHBACK_PERCENT;
        }
        if (percent.signum() < 0 || percent.compareTo(HUNDRED) > 0) {
            throw FranchiseException.invalid("The cashback must be between 0 and 100 percent");
        }
        return percent;
    }

    private static LocalDate until(LocalDate from, LocalDate to) {
        if (to != null && to.isBefore(from)) {
            throw FranchiseException.invalid("The plan cannot end before it starts");
        }
        return to;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
