package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.dto.FareConfigRequest;
import com.rider.pricingservice.dto.FareConfigResponse;
import com.rider.pricingservice.dto.InternalFareConfigRequest;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.FareConfigRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static com.rider.pricingservice.service.CityPricingFixture.callerIs;
import static com.rider.pricingservice.service.CityPricingFixture.card;
import static com.rider.pricingservice.service.CityPricingFixture.noCaller;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Rate cards per city: one active card per (organization, city), lookup order, list filter, cache keys, tenancy. */
class FareConfigCityTest {

    private FareConfigRepository repository;
    private FareConfigService service;

    @BeforeEach
    void setUp() {
        repository = mock(FareConfigRepository.class);
        when(repository.save(any(FareConfigEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new FareConfigService(repository, mock(FareConfigCache.class), VehicleTypeCheck.notChecked(), new MoneyProperties());
        callerIs("ADMIN", "org-a");
    }

    @AfterEach
    void tearDown() {
        noCaller();
    }

    private static FareConfigRequest.VehicleRateDto rate() {
        FareConfigRequest.VehicleRateDto dto = new FareConfigRequest.VehicleRateDto();
        dto.setBaseFare(Money.of(BigDecimal.TEN, "INR"));
        dto.setPerKmRate(BigDecimal.ONE);
        dto.setPerMinuteRate(BigDecimal.ONE);
        dto.setMinimumFare(Money.of(BigDecimal.TEN, "INR"));
        dto.setWaitingChargePerMin(BigDecimal.ONE);
        return dto;
    }

    private static FareConfigRequest request(String city, boolean active) {
        FareConfigRequest r = new FareConfigRequest();
        r.setVehicleRates(Map.of("BIKE", rate()));
        r.setCityCode(city);
        r.setActive(active);
        return r;
    }

    @Test
    void activatingACityCardDeactivatesOnlyThatCitysCardsOfThatOrganization() {
        FareConfigEntity hydOld = card("hyd-old", "org-a", "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity hydLower = card("hyd-lower", "org-a", "hyd", "1", "1", "1", "1", 0);
        FareConfigEntity blr = card("blr", "org-a", "BLR", "1", "1", "1", "1", 0);
        FareConfigEntity def = card("def", "org-a", null, "1", "1", "1", "1", 0);
        FareConfigEntity otherOrg = card("b-hyd", "org-b", "HYD", "1", "1", "1", "1", 0);
        when(repository.findAll()).thenReturn(List.of(hydOld, hydLower, blr, def, otherOrg));

        FareConfigResponse created = service.create(request(" hyd ", true));

        assertThat(created.getCityCode()).isEqualTo("HYD");
        assertThat(created.isActive()).isTrue();
        assertThat(hydOld.isActive()).isFalse();
        assertThat(hydLower.isActive()).isFalse();
        assertThat(blr.isActive()).isTrue();
        assertThat(def.isActive()).isTrue();
        assertThat(otherOrg.isActive()).isTrue();
    }

    @Test
    void activatingTheDefaultCardLeavesCityCardsAlone() {
        FareConfigEntity hyd = card("hyd", "org-a", "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity oldDefault = card("old", "org-a", null, "1", "1", "1", "1", 0);
        FareConfigEntity target = card("new", "org-a", null, "1", "1", "1", "1", 0);
        target.setActive(false);
        when(repository.findAll()).thenReturn(List.of(hyd, oldDefault, target));
        when(repository.findById("new")).thenReturn(Optional.of(target));

        service.activate("new");

        assertThat(target.isActive()).isTrue();
        assertThat(oldDefault.isActive()).isFalse();
        assertThat(hyd.isActive()).isTrue();
    }

    @Test
    void internalAdminCreateIsPerCityToo() {
        FareConfigEntity hyd = card("hyd", "org-a", "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity def = card("def", "org-a", null, "1", "1", "1", "1", 0);
        when(repository.findAll()).thenReturn(List.of(hyd, def));
        InternalFareConfigRequest req = new InternalFareConfigRequest();
        req.setVehicleRates(Map.of("BIKE", rate()));
        req.setCityCode("HYD");

        assertThat(service.createActiveForAdmin(req).getCityCode()).isEqualTo("HYD");
        assertThat(hyd.isActive()).isFalse();
        assertThat(def.isActive()).isTrue();

        req.setCityCode("X".repeat(21));
        assertThatThrownBy(() -> service.createActiveForAdmin(req)).isInstanceOf(PricingException.class)
                .hasMessageContaining("cityCode");
    }

    @Test
    void listFiltersByCityAndHidesOtherOrganizations() {
        FareConfigEntity hyd = card("hyd", "org-a", "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity def = card("def", "org-a", null, "1", "1", "1", "1", 0);
        FareConfigEntity sharedHyd = card("s-hyd", null, "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity other = card("b-hyd", "org-b", "HYD", "1", "1", "1", "1", 0);
        when(repository.findAllByOrderByEffectiveFromDesc()).thenReturn(List.of(hyd, def, sharedHyd, other));

        assertThat(service.list("hyd")).extracting(FareConfigResponse::getId).containsExactly("hyd", "s-hyd");
        assertThat(service.list(null)).extracting(FareConfigResponse::getId).containsExactly("hyd", "def", "s-hyd");
        assertThat(service.list(" ")).hasSize(3);
    }

    @Test
    void getActiveForACityUsesTheLookupChain() {
        when(repository.findActiveFor("org-a", "HYD")).thenReturn(Optional.of(card("hyd", "org-a", "HYD", "1", "1", "1", "1", 0)));
        when(repository.findActiveFor("org-a")).thenReturn(Optional.of(card("def", "org-a", null, "1", "1", "1", "1", 0)));

        assertThat(service.getActive("hyd").getId()).isEqualTo("hyd");
        assertThat(service.getActive(null).getId()).isEqualTo("def");
        assertThat(service.getActive().getId()).isEqualTo("def");
        when(repository.findActiveFor("org-a", "BLR")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getActive("BLR")).isInstanceOf(NotFoundException.class);
    }

    // ── repository lookup chain (port default method) ───────────────────────

    private FareConfigRepository chain() {
        FareConfigRepository repo = mock(FareConfigRepository.class);
        when(repo.findActiveFor(any(), any())).thenCallRealMethod();
        when(repo.findActiveFor(any())).thenCallRealMethod();
        when(repo.findActiveByTenantAndCity(any(), any())).thenReturn(Optional.empty());
        when(repo.findActiveByTenant(any())).thenReturn(Optional.empty());
        return repo;
    }

    @Test
    void lookupIsOwnCityThenOwnDefaultThenSharedCityThenSharedDefault() {
        FareConfigRepository repo = chain();
        FareConfigEntity ownCity = card("own-city", "org-a", "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity ownDefault = card("own-def", "org-a", null, "1", "1", "1", "1", 0);
        FareConfigEntity sharedCity = card("shared-city", null, "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity sharedDefault = card("shared-def", null, null, "1", "1", "1", "1", 0);
        when(repo.findActiveByTenant(null)).thenReturn(Optional.of(sharedDefault));
        assertThat(repo.findActiveFor("org-a", "HYD")).containsSame(sharedDefault);

        when(repo.findActiveByTenantAndCity(null, "HYD")).thenReturn(Optional.of(sharedCity));
        assertThat(repo.findActiveFor("org-a", "HYD")).containsSame(sharedCity);
        assertThat(repo.findActiveFor(null, "HYD")).containsSame(sharedCity);

        when(repo.findActiveByTenant("org-a")).thenReturn(Optional.of(ownDefault));
        assertThat(repo.findActiveFor("org-a", "HYD")).containsSame(ownDefault);

        when(repo.findActiveByTenantAndCity("org-a", "HYD")).thenReturn(Optional.of(ownCity));
        assertThat(repo.findActiveFor("org-a", "HYD")).containsSame(ownCity);
        assertThat(repo.findActiveFor("org-a", null)).containsSame(ownDefault);
    }

    @Test
    void organizationBNeverGetsOrganizationAsCards() {
        FareConfigRepository repo = chain();
        when(repo.findActiveByTenantAndCity("org-a", "HYD")).thenReturn(Optional.of(card("a", "org-a", "HYD", "1", "1", "1", "1", 0)));
        when(repo.findActiveByTenant("org-a")).thenReturn(Optional.of(card("a-def", "org-a", null, "1", "1", "1", "1", 0)));

        assertThat(repo.findActiveFor("org-b", "HYD")).isEmpty();
    }

    // ── cache keyed by organization and city ────────────────────────────────

    @Test
    void cacheKeepsCitiesAndOrganizationsApart() {
        FareConfigCacheProperties props = new FareConfigCacheProperties();
        props.setTtl(Duration.ofMinutes(1));
        FareConfigCache cache = new FareConfigCache(props, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
        AtomicInteger loads = new AtomicInteger();
        FareConfigEntity hyd = card("hyd", "org-a", "HYD", "1", "1", "1", "1", 0);
        FareConfigEntity def = card("def", "org-a", null, "1", "1", "1", "1", 0);

        assertThat(cache.get("org-a", "HYD", () -> { loads.incrementAndGet(); return Optional.of(hyd); })).containsSame(hyd);
        assertThat(cache.get("org-a", "HYD", () -> { loads.incrementAndGet(); return Optional.empty(); })).containsSame(hyd);
        assertThat(cache.get("org-a", null, () -> { loads.incrementAndGet(); return Optional.of(def); })).containsSame(def);
        assertThat(cache.get("org-b", "HYD", () -> { loads.incrementAndGet(); return Optional.empty(); })).isEmpty();
        assertThat(cache.get(null, "HYD", () -> { loads.incrementAndGet(); return Optional.empty(); })).isEmpty();
        assertThat(loads.get()).isEqualTo(4);
        assertThat(cache.size()).isEqualTo(4);
    }
}
