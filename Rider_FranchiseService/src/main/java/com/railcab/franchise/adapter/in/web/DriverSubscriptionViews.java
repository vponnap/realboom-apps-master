package com.railcab.franchise.adapter.in.web;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.railcab.franchise.application.DriverSubscriptionUseCase;
import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;

/** What the driver subscription endpoints answer (amounts as {@code {code, value}}, codes untranslated). */
final class DriverSubscriptionViews {

    private DriverSubscriptionViews() {
    }

    /** One plan; {@code franchiseId} null: the organization's plan. */
    record PlanView(String id, String franchiseId, String name, String period, Money price, java.math.BigDecimal cashbackPercent,
                    boolean active, LocalDate effectiveFrom, LocalDate effectiveTo, long version) {

        static PlanView of(DriverSubscriptionPlan p) {
            return p == null ? null : new PlanView(p.id(), p.franchiseId(), p.name(), p.period().name(), WebMoney.money(p.price(), p.currency()),
                    p.cashbackPercent(), p.active(), p.effectiveFrom(), p.effectiveTo(), p.version());
        }
    }

    /** One subscription, with its plan's name, period and price when the plan is known. */
    record SubscriptionView(String id, String driverUserId, String franchiseId, String planId, String planName, String nextPlanId,
                            String period, Money price, String status, boolean autoRenew, LocalDate currentPeriodStart,
                            LocalDate currentPeriodEnd, Instant validUntil, String blockedReason, Instant updatedAt) {

        static SubscriptionView of(DriverSubscription s, DriverSubscriptionPlan plan) {
            if (s == null) {
                return null;
            }
            return new SubscriptionView(s.id(), s.driverUserId(), s.franchiseId(), s.planId(), plan == null ? null : plan.name(), s.nextPlanId(),
                    plan == null ? null : plan.period().name(), plan == null ? null : WebMoney.money(plan.price(), plan.currency()),
                    s.status().name(), s.autoRenew(), s.currentPeriodStart(), s.currentPeriodEnd(),
                    com.railcab.franchise.domain.subscription.SubscriptionRules.validUntil(s.currentPeriodEnd()),
                    s.blockedReason() == null ? null : s.blockedReason().name(), s.updatedAt());
        }
    }

    /** One charged period and its cashback. */
    record ChargeView(String id, LocalDate periodStart, LocalDate periodEnd, Money amount, Money cashbackAmount, String status,
                      LocalDate cashbackDueOn, String cashbackStatus, Instant cashbackCreditedAt, Instant chargedAt) {

        static ChargeView of(SubscriptionCharge c) {
            return c == null ? null : new ChargeView(c.id(), c.periodStart(), c.periodEnd(), WebMoney.money(c.amount(), c.currency()),
                    WebMoney.money(c.cashbackAmount(), c.currency()), c.status().name(), c.cashbackDueOn(), c.cashbackStatus().name(),
                    c.cashbackCreditedAt(), c.chargedAt());
        }
    }

    /** Whether a driver may go online (internal, for Dispatch). */
    record StatusView(boolean required, boolean active, Instant validUntil, String blockedReason) {

        static StatusView of(DriverSubscriptionUseCase.Status s) {
            return new StatusView(s.required(), s.active(), s.validUntil(), s.blockedReason() == null ? null : s.blockedReason().name());
        }
    }

    /** The driver's own view. */
    record MeView(boolean required, boolean active, Instant validUntil, String blockedReason, SubscriptionView subscription,
                  PlanView plan, PlanView nextPlan, ChargeView lastCharge) {

        static MeView of(DriverSubscriptionUseCase.Overview o) {
            StatusView status = StatusView.of(o.status());
            return new MeView(status.required(), status.active(), status.validUntil(), status.blockedReason(),
                    SubscriptionView.of(o.subscription(), o.plan()), PlanView.of(o.plan()), PlanView.of(o.nextPlan()), ChargeView.of(o.lastCharge()));
        }
    }

    /** One page of a list. */
    record PageView<T>(List<T> items, int page, int size, long total) {

        static <S, T> PageView<T> of(Paging.Result<S> result, Function<S, T> mapper) {
            return new PageView<>(result.items().stream().map(mapper).toList(), result.page(), result.size(), result.totalElements());
        }
    }

    /** A page of subscriptions with their plans. */
    static PageView<SubscriptionView> subscriptions(Paging.Result<DriverSubscription> result, Map<String, DriverSubscriptionPlan> plans) {
        return PageView.of(result, s -> SubscriptionView.of(s, plans.get(s.planId())));
    }
}
