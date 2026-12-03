package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.railcab.configclient.vehicle.VehicleTypeCatalogue;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.VehicleRateEmbeddable;
import com.rider.pricingservice.dto.FareConfigRequest;
import com.rider.pricingservice.dto.FareConfigResponse;
import com.rider.pricingservice.dto.InternalFareConfigRequest;
import com.rider.pricingservice.exception.ForbiddenException;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.FareConfigRepository;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.security.TenantConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FareConfigServiceTest {

    private FareConfigRepository repository;
    private FareConfigCache fareConfigCache;
    private FareConfigService service;
    /** The Config catalogue the check asks; null (no catalogue, so nothing is checked) until a test sets one. */
    private VehicleTypeCatalogue catalogue;
    private final VehicleTypeCheck vehicleTypeCheck = new VehicleTypeCheck(() -> catalogue);

    @BeforeEach
    void setUp() {
        repository = mock(FareConfigRepository.class);
        fareConfigCache = mock(FareConfigCache.class);
        service = new FareConfigService(repository, fareConfigCache, vehicleTypeCheck, new MoneyProperties());
        when(repository.save(any(FareConfigEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clearCaller() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String role, String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u1", role, tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static FareConfigRequest.VehicleRateDto rate(String base) {
        FareConfigRequest.VehicleRateDto dto = new FareConfigRequest.VehicleRateDto();
        dto.setBaseFare(Money.of(new BigDecimal(base), "INR"));
        dto.setPerKmRate(BigDecimal.TEN);
        dto.setPerMinuteRate(BigDecimal.ONE);
        dto.setMinimumFare(Money.of(BigDecimal.TEN, "INR"));
        dto.setNightChargePct(10);
        dto.setWaitingChargePerMin(BigDecimal.ONE);
        return dto;
    }

    private static FareConfigRequest.SurgeSettingsDto surge() {
        FareConfigRequest.SurgeSettingsDto s = new FareConfigRequest.SurgeSettingsDto();
        s.setMaxSurgeMultiplier(2);
        s.setTriggerDriverCountBelow(3);
        s.setTriggerRideRequestsAbove(5);
        return s;
    }

    private static InternalFareConfigRequest admin(Map<String, FareConfigRequest.VehicleRateDto> rates) {
        InternalFareConfigRequest r = new InternalFareConfigRequest();
        r.setVehicleRates(rates);
        return r;
    }

    private static Map<String, FareConfigRequest.VehicleRateDto> rates(String key, FareConfigRequest.VehicleRateDto dto) {
        Map<String, FareConfigRequest.VehicleRateDto> m = new LinkedHashMap<>();
        m.put(key, dto);
        return m;
    }

    private static FareConfigEntity entity(String id, boolean active, String tenant) {
        FareConfigEntity e = new FareConfigEntity();
        e.setId(id);
        e.setActive(active);
        e.setTenantId(tenant);
        return e;
    }

    @Test
    void createUppercasesKeysAndActivatingDeactivatesTheCompetingConfigOfTheSameScope() {
        FareConfigEntity old = entity("old", true, "org-a");
        FareConfigEntity otherOrg = entity("other", true, "org-b");
        when(repository.findAll()).thenReturn(List.of(old, otherOrg));
        callerIs("ADMIN", "org-a");
        FareConfigRequest req = new FareConfigRequest();
        req.setVehicleRates(rates("bike", rate("20")));
        req.setSurgeSettings(surge());
        req.setActive(true);

        FareConfigResponse out = service.create(req);

        assertThat(out.isActive()).isTrue();
        assertThat(out.getVehicleRates()).containsKey("BIKE");
        assertThat(out.getSurgeSettings().getMaxSurgeMultiplier()).isEqualTo(2);
        assertThat(old.isActive()).isFalse();
        assertThat(otherOrg.isActive()).isTrue();
        ArgumentCaptor<FareConfigEntity> saved = ArgumentCaptor.forClass(FareConfigEntity.class);
        verify(repository, atLeastOnce()).save(saved.capture());
        assertThat(saved.getAllValues()).anyMatch(e -> "org-a".equals(e.getTenantId()) && e.isActive());
        verify(fareConfigCache).invalidateAfterCommit();
    }

    @Test
    void createRecordsEveryRateAmountInTheConfiguredCurrency() {
        MoneyProperties money = new MoneyProperties();
        money.setCurrency("AED");
        FareConfigService aed = new FareConfigService(repository, fareConfigCache, vehicleTypeCheck, money);
        callerIs("ADMIN", "org-a");
        FareConfigRequest req = new FareConfigRequest();
        req.setVehicleRates(rates("bike", rate("20")));
        req.setSurgeSettings(surge());

        aed.create(req);

        ArgumentCaptor<FareConfigEntity> saved = ArgumentCaptor.forClass(FareConfigEntity.class);
        verify(repository).save(saved.capture());
        VehicleRateEmbeddable bike = saved.getValue().getVehicleRates().get("BIKE");
        assertThat(bike.getBaseFare()).isEqualByComparingTo("20");
        assertThat(List.of(bike.getBaseFareCurrency(), bike.getPerKmRateCurrency(), bike.getPerMinuteRateCurrency(),
                bike.getMinimumFareCurrency(), bike.getWaitingChargePerMinCurrency())).containsOnly("AED");
    }

    @Test
    void createInactiveDoesNotTouchOtherConfigs() {
        FareConfigRequest req = new FareConfigRequest();
        req.setVehicleRates(rates("bike", rate("20")));

        FareConfigResponse out = service.create(req);

        assertThat(out.isActive()).isFalse();
        verify(repository, never()).findAll();
    }

    @Test
    void listHidesOtherOrganizationsConfigs() {
        when(repository.findAllByOrderByEffectiveFromDesc())
                .thenReturn(List.of(entity("mine", true, "org-a"), entity("shared", false, null), entity("theirs", true, "org-b")));
        callerIs("ADMIN", "org-a");

        assertThat(service.list()).extracting(FareConfigResponse::getId).containsExactly("mine", "shared");
    }

    @Test
    void getActiveReturnsTheActiveConfigOrThrowsNotFound() {
        when(repository.findActiveFor(null)).thenReturn(Optional.of(entity("a", true, null)));
        assertThat(service.getActive().getId()).isEqualTo("a");

        when(repository.findActiveFor(null)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getActive()).isInstanceOf(NotFoundException.class);
    }

    @Test
    void createActiveForAdminNormalizesKeysTrimsCreatorAndIsActive() {
        InternalFareConfigRequest req = admin(rates("Cab Economy", rate("30")));
        req.setCreatedBy("  admin@x  ");
        req.setSurgeSettings(surge());

        FareConfigResponse out = service.createActiveForAdmin(req);

        assertThat(out.isActive()).isTrue();
        assertThat(out.getCreatedBy()).isEqualTo("admin@x");
        assertThat(out.getVehicleRates()).containsOnlyKeys("CAB_ECONOMY");
    }

    @Test
    void createActiveForAdminBlankCreatorBecomesNull() {
        InternalFareConfigRequest req = admin(rates("bike", rate("30")));
        req.setCreatedBy("  ");

        assertThat(service.createActiveForAdmin(req).getCreatedBy()).isNull();
    }

    @Test
    void adminValidationRejectsBadRates() {
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(null))).isInstanceOf(PricingException.class);
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(Map.of()))).hasMessageContaining("must not be empty");
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates("not a code!", rate("1")))))
                .hasMessageContaining("unknown vehicle type");
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates(" ", rate("1")))))
                .hasMessageContaining("must not be blank");
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates("bike", null))))
                .hasMessageContaining("must not be null");
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates("bike", rate("-1")))))
                .hasMessageContaining("baseFare");
    }

    @Test
    void adminAcceptsAnOnboardedVehicleTypeAndStoresItsCode() {
        // A type added in Config settings (not one of the five original ones) can carry a rate card line.
        FareConfigResponse saved = service.createActiveForAdmin(admin(rates("suv xl", rate("90"))));

        assertThat(saved.getVehicleRates()).containsKey("SUV_XL");
    }

    @Test
    void adminRejectsACodeTheConfigCatalogueDoesNotKnow() {
        catalogue = mock(VehicleTypeCatalogue.class);
        when(catalogue.codes(any())).thenReturn(Optional.of(Set.of("BIKE", "SUV_XL")));
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates("suv lx", rate("1")))))
                .isInstanceOf(PricingException.class).hasMessage("vehicleRates: unknown vehicle type 'suv lx'");
        verify(repository, never()).save(any());
        // a known code, typed as a legacy display name, is accepted and stored as its code
        assertThat(service.createActiveForAdmin(admin(rates("suv xl", rate("90")))).getVehicleRates()).containsKey("SUV_XL");
    }

    @Test
    void adminAcceptsAnyWellFormedCodeWhileTheCatalogueCannotAnswer() {
        catalogue = mock(VehicleTypeCatalogue.class);
        when(catalogue.codes(any())).thenReturn(Optional.empty());
        assertThat(service.createActiveForAdmin(admin(rates("suv_xl", rate("90")))).getVehicleRates()).containsKey("SUV_XL");
    }

    @Test
    void adminValidationRejectsDuplicateVehicleTypes() {
        Map<String, FareConfigRequest.VehicleRateDto> m = new LinkedHashMap<>();
        m.put("bike", rate("1"));
        m.put("Bike", rate("2"));

        assertThatThrownBy(() -> service.createActiveForAdmin(admin(m))).hasMessageContaining("duplicate");
    }

    @Test
    void adminValidationRejectsMissingAndNonFiniteNumbers() {
        FareConfigRequest.VehicleRateDto noBase = rate("1");
        noBase.setBaseFare(null);
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates("bike", noBase)))).hasMessageContaining("baseFare");

        FareConfigRequest.VehicleRateDto nan = rate("1");
        nan.setNightChargePct(Double.NaN);
        assertThatThrownBy(() -> service.createActiveForAdmin(admin(rates("bike", nan)))).hasMessageContaining("nightChargePct");

        InternalFareConfigRequest badSurge = admin(rates("bike", rate("1")));
        FareConfigRequest.SurgeSettingsDto s = surge();
        s.setMaxSurgeMultiplier(-1);
        badSurge.setSurgeSettings(s);
        assertThatThrownBy(() -> service.createActiveForAdmin(badSurge)).hasMessageContaining("maxSurgeMultiplier");
    }

    @Test
    void activateSwitchesTheActiveConfigWithinTheCallersScope() {
        FareConfigEntity target = entity("t", false, "org-a");
        FareConfigEntity current = entity("c", true, "org-a");
        when(repository.findById("t")).thenReturn(Optional.of(target));
        when(repository.findAll()).thenReturn(List.of(target, current));
        callerIs("ADMIN", "org-a");

        FareConfigResponse out = service.activate("t");

        assertThat(out.isActive()).isTrue();
        assertThat(current.isActive()).isFalse();
        verify(fareConfigCache).invalidateAfterCommit();
    }

    @Test
    void activateRefusesOtherOrganizationsAndSharedRowsForOrgCallers() {
        when(repository.findById("theirs")).thenReturn(Optional.of(entity("theirs", false, "org-b")));
        when(repository.findById("shared")).thenReturn(Optional.of(entity("shared", false, null)));
        when(repository.findById("none")).thenReturn(Optional.empty());
        callerIs("ADMIN", "org-a");

        assertThatThrownBy(() -> service.activate("theirs")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.activate("shared")).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.activate("none")).isInstanceOf(NotFoundException.class);
        verify(fareConfigCache, never()).invalidateAfterCommit();
    }

    @Test
    void everyConfigWriteClearsTheEstimateCache() {
        FareConfigRequest req = new FareConfigRequest();
        req.setVehicleRates(rates("bike", rate("20")));

        service.create(req);

        verify(fareConfigCache).invalidateAfterCommit();
    }

    @Test
    void readsDoNotClearTheEstimateCache() {
        when(repository.findAllByOrderByEffectiveFromDesc()).thenReturn(java.util.List.of());

        service.list();

        verify(fareConfigCache, never()).invalidateAfterCommit();
    }
}
