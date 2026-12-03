package com.rider.rideservice.activeride;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class ActiveRideLookupServiceTest {

    private EntityManager entityManager;
    private TypedQuery<RideRequestEntity> query;
    private RideRequestRepository repository;
    private ActiveRideCache cache;
    private ActiveRideLookupService service;

    @BeforeEach
    void setUp() {
        entityManager = mock(EntityManager.class);
        query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(RideRequestEntity.class))).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());
        repository = mock(RideRequestRepository.class);
        cache = mock(ActiveRideCache.class);
        when(cache.findDriverActiveRide(anyString(), anyString())).thenReturn(Optional.empty());
        when(cache.findRide(anyString())).thenReturn(Optional.empty());
        service = new ActiveRideLookupService(entityManager, repository, cache);
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String role, String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("d1", role, tenantId), null, List.of()));
    }

    private static RideRequestEntity ride(String id, String driverId, RideStatus status, String tenantId) {
        return RideRequestEntity.builder().id(id).customerId("c1").driverId(driverId).status(status).tenantId(tenantId).build();
    }

    // ── driver-active ───────────────────────────────────────────────────

    @Test
    void cachedNoActiveRideAnswersWithoutTheDatabase() {
        callerIs("DRIVER", "org-a");
        when(cache.findDriverActiveRide("d1", "org-a")).thenReturn(Optional.of(new ActiveRideCache.CachedActiveRide(null)));

        assertThat(service.findActiveRide("d1")).isEmpty();
        verify(entityManager, never()).createQuery(anyString(), eq(RideRequestEntity.class));
        verify(repository, never()).findById(any());
    }

    @Test
    void cachedActiveRideIsRecheckedByPrimaryKey() {
        callerIs("DRIVER", "org-a");
        RideRequestEntity active = ride("r1", "d1", RideStatus.RIDE_STARTED, "org-a");
        when(cache.findDriverActiveRide("d1", "org-a")).thenReturn(Optional.of(new ActiveRideCache.CachedActiveRide("r1")));
        when(repository.findById("r1")).thenReturn(Optional.of(active));

        assertThat(service.findActiveRide("d1")).contains(active);
        verify(entityManager, never()).createQuery(anyString(), eq(RideRequestEntity.class));
    }

    @Test
    void cachedRideThatIsNoLongerActiveFallsBackToTheQueryAndRecaches() {
        callerIs("DRIVER", "org-a");
        when(cache.findDriverActiveRide("d1", "org-a")).thenReturn(Optional.of(new ActiveRideCache.CachedActiveRide("r1")));
        when(repository.findById("r1")).thenReturn(Optional.of(ride("r1", "d1", RideStatus.RIDE_COMPLETED, "org-a")));

        assertThat(service.findActiveRide("d1")).isEmpty();
        verify(query).setParameter("tenantId", "org-a");
        verify(cache).putDriverActiveRide("d1", "org-a", null);
    }

    @Test
    void cachedRideNowAssignedToSomeoneElseIsNotReturned() {
        callerIs("DRIVER", null);
        when(cache.findDriverActiveRide("d1", "-")).thenReturn(Optional.of(new ActiveRideCache.CachedActiveRide("r1")));
        when(repository.findById("r1")).thenReturn(Optional.of(ride("r1", "other", RideStatus.RIDE_STARTED, null)));

        assertThat(service.findActiveRide("d1")).isEmpty();
        verify(query, never()).setParameter(eq("tenantId"), any());
    }

    @Test
    void cacheMissQueriesAndCachesTheAnswer() {
        callerIs("DRIVER", "org-a");
        RideRequestEntity active = ride("r7", "d1", RideStatus.DRIVER_ASSIGNED, "org-a");
        when(query.getResultList()).thenReturn(List.of(active));

        assertThat(service.findActiveRide("d1")).contains(active);
        verify(query).setParameter("driver", "d1");
        verify(query).setParameter("statuses", ActiveRideConstants.ACTIVE_STATUSES);
        verify(query).setMaxResults(1);
        verify(cache).putDriverActiveRide("d1", "org-a", "r7");
    }

    @Test
    void unrestrictedCallerUsesItsOwnCacheField() {
        assertThat(service.findActiveRide("d1")).isEmpty();
        verify(cache).findDriverActiveRide("d1", "*");
        verify(cache).putDriverActiveRide(eq("d1"), eq("*"), isNull());
    }

    // ── relay access ────────────────────────────────────────────────────

    @Test
    void rideAccessFromCacheSkipsTheDatabase() {
        callerIs("DRIVER", "org-a");
        RideAccessSnapshot cached = new RideAccessSnapshot("r1", RideStatus.RIDE_STARTED, "c1", "d1", "org-a");
        when(cache.findRide("r1")).thenReturn(Optional.of(cached));

        assertThat(service.loadRideAccess("r1")).isEqualTo(cached);
        verify(repository, never()).findById(any());
    }

    @Test
    void cachedRideOfAnotherOrganizationIsNotFound() {
        callerIs("DRIVER", "org-a");
        when(cache.findRide("r1")).thenReturn(Optional.of(
                new RideAccessSnapshot("r1", RideStatus.RIDE_STARTED, "c1", "d1", "org-b")));

        assertThatThrownBy(() -> service.loadRideAccess("r1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void rideAccessMissReadsAndCaches() {
        when(repository.findById("r1")).thenReturn(Optional.of(ride("r1", "d1", RideStatus.DRIVER_ARRIVING, "org-a")));

        RideAccessSnapshot snapshot = service.loadRideAccess("r1");

        assertThat(snapshot).isEqualTo(new RideAccessSnapshot("r1", RideStatus.DRIVER_ARRIVING, "c1", "d1", "org-a"));
        verify(cache).putRide(snapshot);
    }

    @Test
    void unknownRideIsNotFoundAndNotCached() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadRideAccess("missing")).isInstanceOf(NotFoundException.class);
        verify(cache, never()).putRide(any());
    }

    @Test
    void evictDropsNullDrivers() {
        service.evict("r1", java.util.Arrays.asList("d1", null));

        verify(cache).evict("r1", List.of("d1"));
    }
}
