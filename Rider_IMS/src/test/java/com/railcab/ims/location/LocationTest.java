package com.railcab.ims.location;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.LocationStatus;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;

class LocationTest {

    private Location bin(TemperatureBand band, MixingRule mixingRule, BigDecimal capacityWeight) {
        return Location.builder()
                .id("loc-1")
                .siteId("site-1")
                .parentId("site-1")
                .code("A-01-01")
                .name("Bin A-01-01")
                .temperatureBand(band)
                .mixingRule(mixingRule)
                .capacityWeight(capacityWeight)
                .hazmatAllowed(Set.of(HazmatClass.FLAMMABLE))
                .status(LocationStatus.ACTIVE)
                .build();
    }

    @Test
    void frozenItemNeverAcceptedByAmbientBin() {
        Location ambientBin = bin(TemperatureBand.AMBIENT, MixingRule.ANY, null);
        assertThat(ambientBin.acceptsTemperature(TemperatureBand.FROZEN)).isFalse();
    }

    @Test
    void itemWithNoTemperatureRequirementAlwaysAccepted() {
        Location frozenBin = bin(TemperatureBand.FROZEN, MixingRule.ANY, null);
        assertThat(frozenBin.acceptsTemperature(null)).isTrue();
    }

    @Test
    void hazmatMustBeExplicitlyAllowed() {
        Location location = bin(null, MixingRule.ANY, null);
        assertThat(location.acceptsHazmat(HazmatClass.FLAMMABLE)).isTrue();
        assertThat(location.acceptsHazmat(HazmatClass.CORROSIVE)).isFalse();
        assertThat(location.acceptsHazmat(HazmatClass.NONE)).isTrue();
        assertThat(location.acceptsHazmat(null)).isTrue();
    }

    @Test
    void weightCapacityIsAHardLimit() {
        Location location = bin(null, MixingRule.ANY, new BigDecimal("100"));
        var result = location.checkCapacity(new BigDecimal("90"), BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO);
        assertThat(result.weightExceeded()).isTrue();
        assertThat(result.isHardBlocked()).isTrue();
    }

    @Test
    void volumeCapacityIsSoftAndDoesNotHardBlock() {
        Location location = Location.builder()
                .id("loc-2").siteId("site-1").parentId("site-1").code("A-01-02").name("Bin A-01-02")
                .capacityVolume(new BigDecimal("10")).mixingRule(MixingRule.ANY).status(LocationStatus.ACTIVE)
                .hazmatAllowed(Set.of())
                .build();
        var result = location.checkCapacity(new BigDecimal("9"), new BigDecimal("9"), BigDecimal.ZERO, new BigDecimal("5"));
        assertThat(result.volumeExceeded()).isTrue();
        assertThat(result.isHardBlocked()).isFalse();
    }

    @Test
    void singleLotMixingRuleRejectsADifferentLotButAcceptsTheSameOne() {
        Location location = bin(null, MixingRule.SINGLE_LOT, null);
        assertThat(location.acceptsMixing(true, "item-1", "LOT-A", "item-1", "LOT-B")).isFalse();
        assertThat(location.acceptsMixing(true, "item-1", "LOT-A", "item-1", "LOT-A")).isTrue();
        assertThat(location.acceptsMixing(false, null, null, "item-1", "LOT-A")).isTrue();
    }

    @Test
    void blockedLocationRejectsInbound() {
        Location location = bin(null, MixingRule.ANY, null).toBuilder().status(LocationStatus.BLOCKED).build();
        assertThat(location.acceptsInbound()).isFalse();
    }

    @Test
    void siteRootHasNoParent() {
        Location root = Location.builder().id("site-1").siteId("site-1").parentId(null).build();
        assertThat(root.isSiteRoot()).isTrue();
    }
}
