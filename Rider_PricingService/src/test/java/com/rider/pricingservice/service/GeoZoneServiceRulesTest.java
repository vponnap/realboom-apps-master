package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.exception.ForbiddenException;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.GeoZoneRepository;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.security.TenantConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Validation branches, defaults and organization scoping of {@link GeoZoneService}. */
class GeoZoneServiceRulesTest {

    private GeoZoneRepository repository;
    private GeoZoneService service;

    @BeforeEach
    void setUp() {
        repository = mock(GeoZoneRepository.class);
        service = new GeoZoneService(repository, new GeoZoneCatalog(repository, new FareConfigCacheProperties(), java.time.Clock.systemUTC()), java.time.Clock.systemUTC(), VehicleTypeCheck.notChecked(), new MoneyProperties());
        when(repository.save(any(GeoZoneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clearCaller() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u1", "ADMIN", tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static List<double[]> triangle() {
        return new ArrayList<>(List.of(new double[]{17.38, 78.48}, new double[]{17.40, 78.50}, new double[]{17.37, 78.52}));
    }

    private static GeoZoneRequest request() {
        GeoZoneRequest r = new GeoZoneRequest();
        r.setName("Zone");
        r.setPolygonCoordinates(triangle());
        return r;
    }

    private static GeoZoneEntity zone(String id, String tenant) {
        GeoZoneEntity z = new GeoZoneEntity();
        z.setId(id);
        z.setName("z");
        z.setTenantId(tenant);
        z.setPolygonCoordinates(triangle());
        return z;
    }

    @Test
    void nullBlankNameIsRejected() {
        assertThatThrownBy(() -> service.create(null)).isInstanceOf(PricingException.class);
        GeoZoneRequest noName = request();
        noName.setName(null);
        assertThatThrownBy(() -> service.create(noName)).hasMessageContaining("name");
        GeoZoneRequest blank = request();
        blank.setName("  ");
        assertThatThrownBy(() -> service.create(blank)).hasMessageContaining("name");
        verify(repository, never()).save(any());
    }

    @Test
    void polygonMustHaveEnoughValidPoints() {
        GeoZoneRequest none = request();
        none.setPolygonCoordinates(null);
        assertThatThrownBy(() -> service.create(none)).hasMessageContaining("at least");

        GeoZoneRequest two = request();
        two.setPolygonCoordinates(List.of(new double[]{1, 1}, new double[]{2, 2}));
        assertThatThrownBy(() -> service.create(two)).hasMessageContaining("at least");

        double[][] bad = {null, {1}, {Double.NaN, 1}, {1, Double.NaN}, {91, 1}, {-91, 1}, {1, 181}, {1, -181}};
        for (double[] point : bad) {
            GeoZoneRequest r = request();
            List<double[]> pts = triangle();
            pts.set(1, point);
            r.setPolygonCoordinates(pts);
            assertThatThrownBy(() -> service.create(r)).hasMessageContaining("[latitude, longitude]");
        }
    }

    @Test
    void negativeOverridesAreRejected() {
        GeoZoneRequest base = request();
        base.setBaseFareOverride(new Money("INR", new BigDecimal("-1")));
        assertThatThrownBy(() -> service.create(base)).hasMessageContaining("baseFareOverride");

        GeoZoneRequest perKm = request();
        perKm.setPerKmOverride(new BigDecimal("-1"));
        assertThatThrownBy(() -> service.create(perKm)).hasMessageContaining("perKmOverride");
    }

    @Test
    void createStampsTheCallersOrganizationAndDefaultsOverrides() {
        callerIs("org-a");
        GeoZoneRequest r = request();
        r.setCity("  Hyd ");
        r.setActive(false);

        GeoZoneResponse out = service.create(r);

        assertThat(out.city()).isEqualTo("Hyd");
        assertThat(out.baseFareOverride().value()).isEqualByComparingTo("0");
        assertThat(out.active()).isFalse();
        assertThat(out.createdAt()).isNotNull();
        org.mockito.ArgumentCaptor<GeoZoneEntity> c = org.mockito.ArgumentCaptor.forClass(GeoZoneEntity.class);
        verify(repository).save(c.capture());
        assertThat(c.getValue().getTenantId()).isEqualTo("org-a");
    }

    @Test
    void blankCityBecomesNull() {
        GeoZoneRequest r = request();
        r.setCity(" ");
        assertThat(service.create(r).city()).isNull();
    }

    @Test
    void listAndGetHideOtherOrganizationsZones() {
        when(repository.findAllByOrderByCreatedAtDesc())
                .thenReturn(List.of(zone("mine", "org-a"), zone("shared", null), zone("theirs", "org-b")));
        when(repository.findById("theirs")).thenReturn(Optional.of(zone("theirs", "org-b")));
        when(repository.findById("mine")).thenReturn(Optional.of(zone("mine", "org-a")));
        callerIs("org-a");

        assertThat(service.list()).extracting(GeoZoneResponse::id).containsExactly("mine", "shared");
        assertThat(service.get("mine").id()).isEqualTo("mine");
        assertThatThrownBy(() -> service.get("theirs")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void sharedZoneCannotBeChangedOrDeletedByAnOrganizationCaller() {
        when(repository.findById("shared")).thenReturn(Optional.of(zone("shared", null)));
        callerIs("org-a");

        assertThatThrownBy(() -> service.update("shared", request())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete("shared")).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).delete(any());
    }

    @Test
    void ownZoneCanBeUpdatedAndDeleted() {
        GeoZoneEntity own = zone("mine", "org-a");
        when(repository.findById("mine")).thenReturn(Optional.of(own));
        callerIs("org-a");

        assertThat(service.update("mine", request()).name()).isEqualTo("Zone");
        service.delete("mine");
        verify(repository).delete(own);
    }
}
