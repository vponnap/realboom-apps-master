package com.railcab.franchise.adapter.out.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.EventTypeCatalog;

/** The catalog decides for an application it knows; the fixed list answers for one it has no row for. */
class CatalogApplicationPlaceRuleTest {

    private final EventTypeCatalog catalog = mock(EventTypeCatalog.class);
    private final CatalogApplicationPlaceRule rule = new CatalogApplicationPlaceRule(catalog, new ConstantApplicationPlaceRule());

    @Test
    void theCatalogsFlagWinsForAnApplicationItKnows() {
        when(catalog.hasApplication("MATRIMONY")).thenReturn(true);
        when(catalog.isLocationBased("MATRIMONY")).thenReturn(true);
        when(catalog.hasApplication("BESTRIDE_RIDER_APP")).thenReturn(true);
        when(catalog.isLocationBased("BESTRIDE_RIDER_APP")).thenReturn(false);

        assertThat(rule.isLocationBased("MATRIMONY")).isTrue();
        // the catalog switched Best Ride's location-based types off: the constant does not override it
        assertThat(rule.isLocationBased("BESTRIDE_RIDER_APP")).isFalse();
    }

    @Test
    void withoutCatalogRowsTheFixedListAnswers() {
        assertThat(rule.isLocationBased("FOOD_DELIVER_APP")).isTrue();
        assertThat(rule.isLocationBased("MATRIMONY")).isFalse();
    }

    @Test
    void aBlankCodeIsNeverLocationBased() {
        assertThat(rule.isLocationBased(null)).isFalse();
        assertThat(rule.isLocationBased(" ")).isFalse();
    }
}
