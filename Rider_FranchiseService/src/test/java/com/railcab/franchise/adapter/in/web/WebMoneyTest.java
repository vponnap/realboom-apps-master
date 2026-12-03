package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.LedgerQueryUseCase.Statement;
import com.railcab.franchise.application.LedgerQueryUseCase.StatementLine;
import com.railcab.franchise.application.LedgerQueryUseCase.StatementSummary;
import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.rule.RuleScope;

/** Amounts in and out of the web layer: a wrong currency is refused, stored amounts go out as {code, value} in their own currency. */
class WebMoneyTest {

    private static Money inr(String value) {
        return Money.of(new BigDecimal(value), "INR");
    }

    @Test
    void anAmountMustBeInTheCurrencyItBelongsTo() {
        assertThat(WebMoney.valueIn(inr("10"), "inr", "fee")).isEqualByComparingTo("10.00");
        assertThat(WebMoney.valueIn(null, "INR", "fee")).isNull();
        assertThat(WebMoney.valueIn(Money.of(BigDecimal.ONE, "AED"), null, "fee")).isEqualByComparingTo("1");
        assertThatThrownBy(() -> WebMoney.valueIn(Money.of(BigDecimal.ONE, "AED"), "INR", "fee"))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("fee must be in INR");
        assertThatThrownBy(() -> WebMoney.deploymentValue(Money.of(BigDecimal.ONE, "USD"), "fixedAmount")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void aRuleTakesTheNamedCurrencyOrTheOneOfItsAmounts() {
        assertThat(WebMoney.ruleCurrency("aed")).isEqualTo("AED");
        assertThat(WebMoney.ruleCurrency(null, null, inr("1"), inr("2"))).isEqualTo("INR");
        assertThat(WebMoney.ruleCurrency(" ", (Money) null)).isNull();
        assertThatThrownBy(() -> WebMoney.ruleCurrency(null, inr("1"), Money.of(BigDecimal.ONE, "AED"))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> WebMoney.ruleCurrency("AED", inr("1"))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void storedAmountsGoOutInTheirOwnCurrency() {
        PayoutRule rule = new PayoutRule("r1", "org-a", RuleScope.platform(), new BigDecimal("100"),
                new FeeTerms(FeeValueType.FIXED, new BigDecimal("5"), null, null, null, null, GstTreatment.NOT_APPLICABLE, null), "AED", 1,
                LocalDate.parse("2026-01-01"), null, 0);

        MoneyResponses.PayoutRuleView view = MoneyResponses.payoutRule(rule);

        assertThat(view.minimumAmount()).isEqualTo(new Money("AED", new BigDecimal("100.00")));
        assertThat(view.fee().fixedAmount()).isEqualTo(new Money("AED", new BigDecimal("5.00")));
        assertThat(view.fee().minAmount()).isNull();
        assertThat(view.currency()).isEqualTo("AED");

        LedgerEntry entry = new LedgerEntry("e1", "org-a", "f1", "ev", "SALE", CommissionParty.OWNER, "owner-1", new BigDecimal("12.5"), "USD",
                "p1", 1, Instant.EPOCH, null);
        assertThat(MoneyResponses.entry(entry).amount()).isEqualTo(new Money("USD", new BigDecimal("12.50")));

        Statement statement = new Statement("f1", null, null, List.of(new StatementLine("INR", CommissionParty.OWNER, new BigDecimal("80"), 2)),
                List.of(new StatementSummary("INR", new BigDecimal("80"), new BigDecimal("14.4"), new BigDecimal("94.4"))));
        MoneyResponses.StatementView out = MoneyResponses.statement(statement);
        assertThat(out.lines().get(0).amount()).isEqualTo(inr("80"));
        assertThat(out.summaries().get(0).gross()).isEqualTo(inr("94.4"));
    }
}
