package com.railcab.uam.application.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** The catalogue is exactly the five agreed codes, spelled as agreed, with complete defaults. */
class ApplicationCatalogueTest {

    @Test
    void theCatalogueIsExactlyTheFiveAgreedCodesInDisplayOrder() {
        assertThat(ApplicationCatalogue.codes()).containsExactly("PASUPU_KUMKUMA_MATRIMONY_APP", "BESTRIDE_RIDER_APP",
                "FOOD_DELIVER_APP", "ECOMMERCE_APP", "CENTRALISED_WALLET_APP");
    }

    @Test
    void everyEntryHasANameDescriptionTypeIconAndAUniqueOrder() {
        Set<Integer> orders = new HashSet<>();
        for (ApplicationCatalogueEntry entry : ApplicationCatalogue.ENTRIES) {
            assertThat(entry.name()).isNotBlank();
            assertThat(entry.description()).isNotBlank();
            assertThat(entry.type()).isNotNull();
            assertThat(entry.iconHint()).isNotBlank();
            assertThat(orders.add(entry.displayOrder())).as("unique display order for %s", entry.code()).isTrue();
        }
    }

    @Test
    void findIgnoresCaseAndSpacesAndKnowsNoOtherCode() {
        assertThat(ApplicationCatalogue.find(" ecommerce_app ")).map(ApplicationCatalogueEntry::code).hasValue("ECOMMERCE_APP");
        assertThat(ApplicationCatalogue.contains("Centralised_Wallet_App")).isTrue();
        for (String retired : List.of("MATRIMONY", "PASUPU_KUNKUMA_MATRIMONY", "PASUPU_KUNKUMA_MATRIMONY_APP", "RIDER", "")) {
            assertThat(ApplicationCatalogue.contains(retired)).as(retired).isFalse();
        }
        assertThat(ApplicationCatalogue.find(null)).isEmpty();
    }
}
