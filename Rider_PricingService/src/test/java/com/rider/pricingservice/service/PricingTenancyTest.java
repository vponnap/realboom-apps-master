package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.PromoCodeEntity;
import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.exception.ForbiddenException;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.repository.FareConfigRepository;
import com.rider.pricingservice.repository.GeoZoneRepository;
import com.rider.pricingservice.repository.PromoCodeRepository;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.security.TenantAccess;
import com.rider.pricingservice.security.TenantConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Organization separation: own-then-shared resolution, stamping, write rules and the scope of the caller. */
class PricingTenancyTest {

    @AfterEach
    void clearCaller() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String role, String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u1", role, tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static FareConfigEntity config(String id, String tenantId, boolean active) {
        FareConfigEntity c = new FareConfigEntity();
        c.setId(id);
        c.setTenantId(tenantId);
        c.setActive(active);
        c.setEffectiveFrom(Instant.now());
        return c;
    }

    @Test
    void scope_ofOrganizationUserServiceUserWithoutOrganizationAndNoCaller() {
        callerIs("CUSTOMER", "org-a");
        assertThat(TenantAccess.stamp()).isEqualTo("org-a");
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isFalse();

        callerIs("ADMIN", null);
        assertThat(TenantAccess.stamp()).isNull();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-a")).isFalse();

        callerIs("SERVICE", null);
        assertThat(TenantAccess.canSee("org-a")).isTrue();

        callerIs("SERVICE", "org-a");
        assertThat(TenantAccess.canSee("org-b")).isFalse();

        RequestContextHolder.resetRequestAttributes();
        assertThat(TenantAccess.scope().unrestricted()).isTrue();
        assertThat(TenantAccess.stamp()).isNull();
    }

    @Test
    void catalogWrites_organizationOwnRowsOnly_sharedRowsOnlyWithoutOrganization() {
        callerIs("ADMIN", "org-a");
        assertThat(TenantAccess.canWriteCatalog("org-a")).isTrue();
        assertThat(TenantAccess.canWriteCatalog(null)).isFalse();
        assertThat(TenantAccess.canWriteCatalog("org-b")).isFalse();

        callerIs("ADMIN", null);
        assertThat(TenantAccess.canWriteCatalog(null)).isTrue();
        assertThat(TenantAccess.canWriteCatalog("org-a")).isFalse();
    }

    @Test
    void activeFareConfig_ownWinsOverShared_neverAnotherOrganizations() {
        FareConfigRepository repo = mock(FareConfigRepository.class);
        when(repo.findActiveFor(any())).thenCallRealMethod();
        FareConfigEntity shared = config("shared", null, true);
        FareConfigEntity own = config("own-a", "org-a", true);
        when(repo.findActiveByTenant(null)).thenReturn(Optional.of(shared));
        when(repo.findActiveByTenant("org-a")).thenReturn(Optional.of(own));
        when(repo.findActiveByTenant("org-b")).thenReturn(Optional.empty());

        assertThat(repo.findActiveFor("org-a")).containsSame(own);
        assertThat(repo.findActiveFor("org-b")).containsSame(shared);
        assertThat(repo.findActiveFor(null)).containsSame(shared);
    }

    @Test
    void fareConfigList_showsOwnPlusSharedOnly() {
        FareConfigRepository repo = mock(FareConfigRepository.class);
        when(repo.findAllByOrderByEffectiveFromDesc())
                .thenReturn(List.of(config("a", "org-a", false), config("b", "org-b", false), config("s", null, true)));
        FareConfigService service = new FareConfigService(repo, org.mockito.Mockito.mock(FareConfigCache.class), VehicleTypeCheck.notChecked(), new MoneyProperties());

        callerIs("ADMIN", "org-a");
        assertThat(service.list()).extracting("id").containsExactly("a", "s");

        callerIs("ADMIN", null);
        assertThat(service.list()).extracting("id").containsExactly("s");

        callerIs("SERVICE", null);
        assertThat(service.list()).extracting("id").containsExactly("a", "b", "s");
    }

    @Test
    void activate_organizationAdminCannotTouchSharedOrOtherOrganizationsConfig_andOnlyDeactivatesItsOwn() {
        FareConfigRepository repo = mock(FareConfigRepository.class);
        FareConfigEntity shared = config("s", null, true);
        FareConfigEntity ownOld = config("a1", "org-a", true);
        FareConfigEntity ownNew = config("a2", "org-a", false);
        FareConfigEntity other = config("b1", "org-b", true);
        when(repo.findById("s")).thenReturn(Optional.of(shared));
        when(repo.findById("a2")).thenReturn(Optional.of(ownNew));
        when(repo.findById("b1")).thenReturn(Optional.of(other));
        when(repo.findAll()).thenReturn(new ArrayList<>(List.of(shared, ownOld, ownNew, other)));
        when(repo.save(any(FareConfigEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        FareConfigService service = new FareConfigService(repo, org.mockito.Mockito.mock(FareConfigCache.class), VehicleTypeCheck.notChecked(), new MoneyProperties());

        callerIs("ADMIN", "org-a");
        assertThatThrownBy(() -> service.activate("s")).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.activate("b1")).isInstanceOf(NotFoundException.class);

        service.activate("a2");
        assertThat(ownNew.isActive()).isTrue();
        assertThat(ownOld.isActive()).isFalse();
        assertThat(shared.isActive()).isTrue();
        assertThat(other.isActive()).isTrue();
    }

    @Test
    void activate_platformAdminChangesSharedRowsAndLeavesOrganizationRowsAlone() {
        FareConfigRepository repo = mock(FareConfigRepository.class);
        FareConfigEntity sharedOld = config("s1", null, true);
        FareConfigEntity sharedNew = config("s2", null, false);
        FareConfigEntity own = config("a1", "org-a", true);
        when(repo.findById("s2")).thenReturn(Optional.of(sharedNew));
        when(repo.findById("a1")).thenReturn(Optional.of(own));
        when(repo.findAll()).thenReturn(List.of(sharedOld, sharedNew, own));
        when(repo.save(any(FareConfigEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        FareConfigService service = new FareConfigService(repo, org.mockito.Mockito.mock(FareConfigCache.class), VehicleTypeCheck.notChecked(), new MoneyProperties());

        callerIs("ADMIN", null);
        assertThatThrownBy(() -> service.activate("a1")).isInstanceOf(NotFoundException.class);
        service.activate("s2");
        assertThat(sharedOld.isActive()).isFalse();
        assertThat(sharedNew.isActive()).isTrue();
        assertThat(own.isActive()).isTrue();
    }

    private static GeoZoneEntity zone(String id, String tenantId) {
        GeoZoneEntity z = new GeoZoneEntity();
        z.setId(id);
        z.setName(id);
        z.setTenantId(tenantId);
        z.setCreatedAt(Instant.now());
        z.setUpdatedAt(Instant.now());
        return z;
    }

    private static GeoZoneRequest zoneRequest() {
        GeoZoneRequest r = new GeoZoneRequest();
        r.setName("z");
        r.setPolygonCoordinates(List.of(new double[]{17.38, 78.48}, new double[]{17.40, 78.50}, new double[]{17.37, 78.52}));
        r.setBaseFareOverride(Money.of(new BigDecimal("10"), "INR"));
        return r;
    }

    @Test
    void geoZones_stampOnCreate_listOwnPlusShared_hideAndProtectOthers() {
        GeoZoneRepository repo = mock(GeoZoneRepository.class);
        GeoZoneEntity shared = zone("s", null);
        GeoZoneEntity own = zone("a", "org-a");
        GeoZoneEntity other = zone("b", "org-b");
        when(repo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(own, other, shared));
        when(repo.findById("s")).thenReturn(Optional.of(shared));
        when(repo.findById("a")).thenReturn(Optional.of(own));
        when(repo.findById("b")).thenReturn(Optional.of(other));
        when(repo.save(any(GeoZoneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        GeoZoneService service = new GeoZoneService(repo, new GeoZoneCatalog(repo, new FareConfigCacheProperties(), java.time.Clock.systemUTC()), java.time.Clock.systemUTC(), VehicleTypeCheck.notChecked(), new MoneyProperties());

        callerIs("ADMIN", "org-a");
        assertThat(service.list()).extracting(GeoZoneResponse::id).containsExactly("a", "s");
        assertThat(service.get("s").id()).isEqualTo("s");
        assertThatThrownBy(() -> service.get("b")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.update("s", zoneRequest())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete("b")).isInstanceOf(NotFoundException.class);
        service.update("a", zoneRequest());
        GeoZoneResponse created = service.create(zoneRequest());
        ArgumentCaptor<GeoZoneEntity> saved = ArgumentCaptor.forClass(GeoZoneEntity.class);
        verify(repo, atLeastOnce()).save(saved.capture());
        assertThat(created.id()).isNotBlank();
        assertThat(saved.getValue().getTenantId()).isEqualTo("org-a");

        callerIs("ADMIN", null);
        assertThat(service.list()).extracting(GeoZoneResponse::id).containsExactly("s");
        service.update("s", zoneRequest());
        assertThatThrownBy(() -> service.update("a", zoneRequest())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void promo_ownRowForTheCodeWinsOverSharedRow() {
        PromoCodeRepository repo = mock(PromoCodeRepository.class);
        when(repo.findActiveByCodeFor(any(), any())).thenCallRealMethod();
        PromoCodeEntity shared = PromoCodeEntity.builder().id("p-s").code("WELCOME").build();
        PromoCodeEntity own = PromoCodeEntity.builder().id("p-a").code("WELCOME").tenantId("org-a").build();
        when(repo.findActiveByCodeAndTenant("WELCOME", null)).thenReturn(Optional.of(shared));
        when(repo.findActiveByCodeAndTenant("WELCOME", "org-a")).thenReturn(Optional.of(own));
        when(repo.findActiveByCodeAndTenant("WELCOME", "org-b")).thenReturn(Optional.empty());

        assertThat(repo.findActiveByCodeFor("WELCOME", "org-a")).containsSame(own);
        assertThat(repo.findActiveByCodeFor("WELCOME", "org-b")).containsSame(shared);
    }
}
