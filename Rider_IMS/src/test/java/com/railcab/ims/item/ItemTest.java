package com.railcab.ims.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.railcab.ims.enums.ImsEnums.TrackingMode;

class ItemTest {

    @Test
    void gateFieldErrorsListsEveryMissingFieldAtOnce() {
        Item draft = Item.builder().id("i-1").sku("SKU-1").build();
        assertThat(draft.gateFieldErrors())
                .contains("description is required", "baseUom is required", "trackingMode is required",
                        "categoryId is required");
    }

    @Test
    void completeItemPassesTheGate() {
        Item item = Item.builder()
                .id("i-1").sku("SKU-1").description("Widget").baseUom("EA")
                .trackingMode(TrackingMode.NONE).categoryId("cat-1")
                .build();
        assertThat(item.gateFieldErrors()).isEmpty();
    }

    @Test
    void perishableLotTrackedItemRequiresShelfLife() {
        Item item = Item.builder()
                .id("i-1").sku("SKU-1").description("Widget").baseUom("EA")
                .trackingMode(TrackingMode.LOT).categoryId("cat-1").perishable(true)
                .build();
        assertThat(item.gateFieldErrors()).contains("shelfLifeDays is required for perishable lot-tracked items");
    }

    @Test
    void trackingRequirementsDeriveFromTrackingMode() {
        Item lotAndSerial = Item.builder().trackingMode(TrackingMode.LOT_AND_SERIAL).build();
        assertThat(lotAndSerial.requiresLot()).isTrue();
        assertThat(lotAndSerial.requiresSerial()).isTrue();

        Item none = Item.builder().trackingMode(TrackingMode.NONE).build();
        assertThat(none.requiresLot()).isFalse();
        assertThat(none.requiresSerial()).isFalse();
    }
}
