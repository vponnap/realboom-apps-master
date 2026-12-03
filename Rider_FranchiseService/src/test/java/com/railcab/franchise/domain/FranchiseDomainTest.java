package com.railcab.franchise.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlans;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.UamAccess.UamUser;

/** The small pure parts of the domain: codes, audiences, exceptions and the value types' conveniences. */
class FranchiseDomainTest {

    @Test
    void codesAreThePrefixUpperCasedADashAndTheNumberPadded() {
        FranchiseSettings settings = new FranchiseSettings(" rbm ", 5, "O", "A", "INR");

        assertThat(FranchiseCodes.stem(settings)).isEqualTo("RBM-");
        assertThat(FranchiseCodes.code(settings, 7)).isEqualTo("RBM-00007");
        assertThat(FranchiseCodes.code(settings, 123456)).isEqualTo("RBM-123456");
        assertThat(FranchiseCodes.code(new FranchiseSettings("X", 3, "O", "A", "INR"), 12)).isEqualTo("X-012");
    }

    @Test
    void eachKindOfFailureHasItsFactory() {
        assertThat(FranchiseException.invalid("m").kind()).isEqualTo(FranchiseException.Kind.INVALID);
        assertThat(FranchiseException.notFound("m").kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        assertThat(FranchiseException.conflict("m").kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        assertThat(FranchiseException.forbidden("m").kind()).isEqualTo(FranchiseException.Kind.FORBIDDEN);
        Throwable cause = new IllegalStateException("x");
        assertThat(new FranchiseException(FranchiseException.Kind.CONFLICT, "m", cause).getCause()).isSameAs(cause);
    }

    @Test
    void aFranchiseViewSumsItsApplicationsAndFindsOneIgnoringCase() {
        FranchiseView view = FranchiseView.of("f1", "RBM-00001", "RBM-00001", "owner", "ACTIVE", List.of(
                new ApplicationView("MATRIMONY", 20, 5, BigDecimal.TEN, "INR"), new ApplicationView("RIDE", 30, 7, BigDecimal.ONE, "INR")));

        assertThat(view.totalAgentLimit()).isEqualTo(50);
        assertThat(view.totalAgentCount()).isEqualTo(12);
        assertThat(view.application("ride")).map(ApplicationView::agentCount).contains(7);
        assertThat(view.application("food")).isEmpty();
    }

    @Test
    void theShortFormsOfTheValueTypesFillTheDefaults() {
        assertThat(new AgentView("e", "u", "N", "e@x.co", null, "APP").roleCode()).isNull();
        assertThat(new ApplicationTerms("APP", 1, BigDecimal.ONE).currency()).isNull();
        assertThat(new FranchisePlan("p", "APP", "IN", "India", "AP", "AP", "city", 1, BigDecimal.ONE, "INR").districtCode()).isEmpty();
        assertThat(new PlanCommand("APP", "IN", "India", "AP", "AP", "city", 1, BigDecimal.ONE, "INR").districtCode()).isEmpty();
        assertThat(new FranchisePlans("INR", List.of()).countries()).isEmpty();
    }

    @Test
    void aUamUserKnowsWhichRolesItHoldsIgnoringCase() {
        UamUser user = new UamUser("u", "N", "e@x.co", List.of("Franchise_Agent"));

        assertThat(user.holdsRole("FRANCHISE_AGENT")).isTrue();
        assertThat(user.holdsRole("OTHER")).isFalse();
        assertThat(new UamUser("u", "N", "e@x.co", null).holdsRole("X")).isFalse();
    }
}
