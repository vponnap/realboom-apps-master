package com.rider.dispatchservice.driver.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.dispatch.service.DriverAcceptanceRateService;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The one-round-trip lookups dispatch matching uses, which must answer exactly like their one-at-a-time versions. */
class DriverCacheBulkLookupTest {

    private final DriverRepository drivers = mock(DriverRepository.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final DriverCacheService cache = new DriverCacheService(drivers, redis, json);
    private final DriverAcceptanceRateService rates = new DriverAcceptanceRateService(redis);

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
    }

    private String cachedJson(String id, String name) throws Exception {
        return json.writeValueAsString(DriverEntity.builder().id(id).name(name).build());
    }

    @Test
    void availabilityIsOneRoundTripAndAKeyWithAValueMeansAvailable() {
        when(values.multiGet(any())).thenReturn(Arrays.asList("1", null, "1"));

        assertThat(cache.findAvailable(List.of("a", "b", "c"))).containsExactlyInAnyOrder("a", "c");

        verify(values, times(1)).multiGet(List.of("driver:available:a", "driver:available:b", "driver:available:c"));
        verify(redis, never()).hasKey(anyString());
    }

    @Test
    void noCandidatesAsksRedisNothing() {
        assertThat(cache.findAvailable(List.of())).isEmpty();
        assertThat(cache.findAllById(List.of())).isEmpty();
        assertThat(rates.getRates(List.of())).isEmpty();

        verifyNoInteractions(redis);
    }

    @Test
    void cachedDriversComeFromOneRoundTripWithoutTouchingTheDatabase() throws Exception {
        when(values.multiGet(any())).thenReturn(List.of(cachedJson("a", "Asha"), cachedJson("b", "Bala")));

        var found = cache.findAllById(List.of("a", "b"));

        assertThat(found.get("a").getName()).isEqualTo("Asha");
        assertThat(found.get("b").getName()).isEqualTo("Bala");
        verify(values, never()).get(anyString());
        verifyNoInteractions(drivers);
    }

    @Test
    void aMissOrAnUnreadableEntryFallsBackToTheDatabaseAndRefillsTheCache() {
        when(values.multiGet(any())).thenReturn(Arrays.asList(null, "not json"));
        when(drivers.findById("a")).thenReturn(Optional.of(
                DriverEntity.builder().id("a").name("Asha").status(DriverStatus.AVAILABLE).build()));
        when(drivers.findById("b")).thenReturn(Optional.of(
                DriverEntity.builder().id("b").name("Bala").status(DriverStatus.BUSY).build()));

        var found = cache.findAllById(List.of("a", "b"));

        assertThat(found).containsOnlyKeys("a", "b");
        verify(values).set(org.mockito.ArgumentMatchers.startsWith("driver:"), org.mockito.ArgumentMatchers.contains("Asha"), any());
    }

    @Test
    void aDriverFoundNowhereIsLeftOut() {
        when(values.multiGet(any())).thenReturn(Arrays.asList((String) null));
        when(drivers.findById("ghost")).thenReturn(Optional.empty());

        assertThat(cache.findAllById(List.of("ghost"))).isEmpty();
    }

    @Test
    void ratesAreOneRoundTripAndAnythingUnusableIsTheNeutralRate() {
        when(values.multiGet(any())).thenReturn(Arrays.asList("0.8", null, "oops"));

        assertThat(rates.getRates(List.of("a", "b", "c")))
                .containsEntry("a", 0.8).containsEntry("b", 0.5).containsEntry("c", 0.5);

        verify(values, times(1)).multiGet(any());
    }
}
