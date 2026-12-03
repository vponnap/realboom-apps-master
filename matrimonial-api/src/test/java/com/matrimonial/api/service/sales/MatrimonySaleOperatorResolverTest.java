package com.matrimonial.api.service.sales;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.service.identity.OperatingModelClient;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Who operates a matrimony sale: the UAM model of the sale's own organization and the customer's franchise, nothing else. */
class MatrimonySaleOperatorResolverTest {

    private OperatingModelClient models;
    private MatrimonySaleOperatorResolver resolver;

    @BeforeEach
    void setUp() {
        models = mock(OperatingModelClient.class);
        resolver = new MatrimonySaleOperatorResolver(models);
    }

    @Test
    void aDirectOrganizationOperatesItsSalesEvenForACustomerTaggedToAFranchise() {
        when(models.modelOf("org-a")).thenReturn(Optional.of("DIRECT"));

        assertThat(resolver.resolve("org-a", "fr-1")).isEqualTo(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));
    }

    @Test
    void anUnknownOrMissingModelIsTreatedAsDirect() {
        when(models.modelOf("org-a")).thenReturn(Optional.of("SOMETHING_NEW"));
        when(models.modelOf("org-b")).thenReturn(Optional.empty());

        assertThat(resolver.resolve("org-a", "fr-1").type()).isEqualTo(OperatorType.ORGANIZATION);
        assertThat(resolver.resolve("org-b", "fr-1").type()).isEqualTo(OperatorType.ORGANIZATION);
    }

    @Test
    void aFranchiseOrganizationsCustomerInAFranchiseIsThatFranchisesSale() {
        when(models.modelOf("org-a")).thenReturn(Optional.of("FRANCHISE"));

        assertThat(resolver.resolve("org-a", " fr-1 ")).isEqualTo(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-1"));
    }

    @Test
    void aHybridPlaceIsTheFranchiseWhereOneCoversTheCustomerAndTheOrganizationElsewhere() {
        when(models.modelOf("org-a")).thenReturn(Optional.of("hybrid"));

        assertThat(resolver.resolve("org-a", "fr-1").type()).isEqualTo(OperatorType.FRANCHISE);
        assertThat(resolver.resolve("org-a", null).type()).isEqualTo(OperatorType.ORGANIZATION);
    }

    @Test
    void aFranchiseOrganizationsCustomerInNoFranchiseIsBookedToTheOrganization() {
        when(models.modelOf("org-a")).thenReturn(Optional.of("FRANCHISE"));

        assertThat(resolver.resolve("org-a", "  ")).isEqualTo(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));
    }

    @Test
    void aUamOutageIsNeverGuessed() {
        when(models.modelOf("org-a")).thenThrow(
                new DownstreamUnavailableException("uam-operating-model", DownstreamUnavailableException.Reason.FAILED, null));

        assertThatThrownBy(() -> resolver.resolve("org-a", "fr-1")).isInstanceOf(DownstreamUnavailableException.class);
    }
}
