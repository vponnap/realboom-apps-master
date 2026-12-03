package com.rider.onboardingservice.vehicletype;

import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.vehicletype.application.UnknownCityException;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalog;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsConstants;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService;
import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Filling the driver form's vehicle types from the catalogue, the cache and outage rules, and the submit check. */
class VehicleTypeOptionsServiceTest {

    private static final VehicleTypeOption BIKE = new VehicleTypeOption("BIKE", "Bike", 1);
    private static final VehicleTypeOption AUTO = new VehicleTypeOption("AUTO", "Auto", 3);
    private static final VehicleTypeOption CAB = new VehicleTypeOption("CAB_ECONOMY", "Cab Economy", 4);

    private VehicleTypeCatalog catalog;
    private MutableClock clock;
    private VehicleTypeOptionsService service;

    /** A clock the test moves forward. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-10T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @BeforeEach
    void setUp() {
        catalog = mock(VehicleTypeCatalog.class);
        clock = new MutableClock();
        service = new VehicleTypeOptionsService(catalog, clock, Duration.ofSeconds(60));
    }

    private static SchemaField select(String key, String source, String... options) {
        SchemaField field = new SchemaField();
        field.setKey(key);
        field.setLabel(key.equals("vehicleType") ? "Vehicle Type" : null);
        field.setType(FieldType.SELECT);
        field.setRequired(true);
        field.setOptions(new ArrayList<>(List.of(options)));
        field.setOptionsSource(source);
        return field;
    }

    private static OnboardingSchemaDefinition form(SchemaField... fields) {
        SchemaStep step = new SchemaStep();
        step.setKey("s1");
        step.setFields(new ArrayList<>(List.of(fields)));
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        definition.setSteps(new ArrayList<>(List.of(step)));
        return definition;
    }

    private static SchemaField first(OnboardingSchemaDefinition definition) {
        return definition.getSteps().get(0).getFields().get(0);
    }

    @Test
    void anExplicitSourceIsFilledWithTheOrganizationsAvailableTypesAndTheirNames() {
        when(catalog.available("org-a", null)).thenReturn(List.of(BIKE, AUTO));
        OnboardingSchemaDefinition definition = form(select("vehicle", VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES, "OLD"));

        service.fillOptions("CUSTOMER", definition, "org-a", null);

        SchemaField field = first(definition);
        assertThat(field.getOptions()).containsExactly("BIKE", "AUTO");
        assertThat(field.getOptionLabels()).containsExactly(Map.entry("BIKE", "Bike"), Map.entry("AUTO", "Auto"));
    }

    @Test
    void theDriverFormsVehicleTypeFieldFollowsTheCatalogueEvenWithoutASourceAndIsMarkedSo() {
        when(catalog.available(null, "BLR")).thenReturn(List.of(CAB));
        OnboardingSchemaDefinition definition = form(select("vehicleType", null, "CAB_ECONOMY", "AUTO"));

        service.fillOptions("DRIVER", definition, null, " blr ");

        assertThat(first(definition).getOptions()).containsExactly("CAB_ECONOMY");
        assertThat(first(definition).getOptionsSource()).isEqualTo(VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES);
    }

    @Test
    void otherFieldsAndOtherFormsAreLeftAloneAndConfigIsNotCalled() {
        OnboardingSchemaDefinition customer = form(select("vehicleType", null, "X"));
        OnboardingSchemaDefinition otherSource = form(select("vehicleType", "SOMETHING_ELSE", "X"));
        SchemaField text = new SchemaField();
        text.setKey("vehicleType");
        text.setType(FieldType.TEXT);
        OnboardingSchemaDefinition notSelect = form(text);

        service.fillOptions("CUSTOMER", customer, "org-a", null);
        service.fillOptions("DRIVER", otherSource, "org-a", null);
        service.fillOptions("DRIVER", notSelect, "org-a", null);
        service.fillOptions("DRIVER", new OnboardingSchemaDefinition(), "org-a", null);
        service.fillOptions("DRIVER", null, "org-a", null);

        assertThat(first(customer).getOptions()).containsExactly("X");
        assertThat(first(otherSource).getOptions()).containsExactly("X");
        verify(catalog, never()).available(any(), any());
    }

    @Test
    void withTheLookupSwitchedOffTheStoredOptionsAreServedAndChecked() {
        VehicleTypeOptionsService off = new VehicleTypeOptionsService(null, clock, Duration.ofSeconds(60));
        OnboardingSchemaDefinition definition = form(select("vehicleType", null, "AUTO", "BIKE"));

        off.fillOptions("DRIVER", definition, "org-a", null);

        assertThat(off.enabled()).isFalse();
        assertThat(first(definition).getOptions()).containsExactly("AUTO", "BIKE");
        assertThat(first(definition).getOptionLabels()).isNull();
        assertThat(off.problems("DRIVER", definition, Map.of("vehicleType", "auto"), "org-a")).isEmpty();
        assertThat(off.problems("DRIVER", definition, Map.of("vehicleType", "SUV"), "org-a"))
                .containsExactly("Vehicle Type: " + VehicleTypeOptionsConstants.MSG_NOT_AVAILABLE);
    }

    @Test
    void aListIsReusedWhileFreshAndFetchedAgainAfterwardsPerOrganizationAndCity() {
        when(catalog.available("org-a", null)).thenReturn(List.of(BIKE), List.of(BIKE, AUTO));
        when(catalog.available("org-b", null)).thenReturn(List.of(CAB));

        service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", null);
        clock.advance(Duration.ofSeconds(59));
        OnboardingSchemaDefinition cached = service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", null);
        OnboardingSchemaDefinition other = service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-b", null);
        clock.advance(Duration.ofSeconds(1));
        OnboardingSchemaDefinition refreshed = service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", null);

        assertThat(first(cached).getOptions()).containsExactly("BIKE");
        assertThat(first(other).getOptions()).containsExactly("CAB_ECONOMY");
        assertThat(first(refreshed).getOptions()).containsExactly("BIKE", "AUTO");
        verify(catalog, times(2)).available("org-a", null);
    }

    @Test
    void duringAnOutageTheLastGoodListIsServedHoweverOld() {
        when(catalog.available("org-a", null)).thenReturn(List.of(BIKE, AUTO))
                .thenThrow(new VehicleTypeCatalogUnavailableException("down", null));
        service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", null);
        clock.advance(Duration.ofDays(3));

        OnboardingSchemaDefinition definition = service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", null);

        assertThat(first(definition).getOptions()).containsExactly("BIKE", "AUTO");
    }

    @Test
    void anOutageWithNoEarlierListIsAClearErrorNeverAnEmptyList() {
        when(catalog.available(anyString(), isNull())).thenThrow(new VehicleTypeCatalogUnavailableException("down", null));

        assertThatThrownBy(() -> service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", null))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
        assertThatThrownBy(() -> service.problems("DRIVER", form(select("vehicleType", null)), Map.of("vehicleType", "BIKE"), "org-a"))
                .isInstanceOf(VehicleTypeCatalogUnavailableException.class);
    }

    @Test
    void aMalformedCityIsRefusedOnTheForm() {
        assertThatThrownBy(() -> service.fillOptions("DRIVER", form(select("vehicleType", null)), "org-a", "BLR; drop"))
                .isInstanceOf(OnboardingException.class)
                .hasMessage(VehicleTypeOptionsConstants.MSG_CITY_INVALID);
    }

    @Test
    void theSubmittedTypeMustBeAvailableToTheOrganization() {
        when(catalog.available("org-a", null)).thenReturn(List.of(BIKE, AUTO));
        OnboardingSchemaDefinition definition = form(select("vehicleType", null, "CAB_PREMIUM"));

        assertThat(service.problems("DRIVER", definition, Map.of("vehicleType", " bike "), "org-a")).isEmpty();
        assertThat(service.problems("DRIVER", definition, Map.of("vehicleType", "CAB_PREMIUM"), "org-a"))
                .containsExactly("Vehicle Type: " + VehicleTypeOptionsConstants.MSG_NOT_AVAILABLE);
    }

    @Test
    void blankAnswersAndMissingAnswersAreLeftToTheRequiredCheck() {
        OnboardingSchemaDefinition definition = form(select("vehicleType", null));
        Map<String, Object> blank = new HashMap<>();
        blank.put("vehicleType", "  ");

        assertThat(service.problems("DRIVER", definition, blank, "org-a")).isEmpty();
        assertThat(service.problems("DRIVER", definition, Map.of(), "org-a")).isEmpty();
        assertThat(service.problems("DRIVER", definition, null, "org-a")).isEmpty();
        assertThat(service.problems("DRIVER", form(), Map.of("vehicleType", "X"), "org-a")).isEmpty();
        verify(catalog, never()).available(any(), any());
    }

    @Test
    void aCityAnswerChecksAgainstThatCitysListAndAnUnknownOrMalformedCityFallsBackToTheOrganization() {
        when(catalog.available("org-a", "BLR")).thenReturn(List.of(CAB));
        when(catalog.available("org-a", "ZZZ")).thenThrow(new UnknownCityException("ZZZ"));
        when(catalog.available("org-a", null)).thenReturn(List.of(BIKE));
        SchemaField unlabeled = select("ride", VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES);
        OnboardingSchemaDefinition definition = form(unlabeled);

        assertThat(service.problems("DRIVER", definition, Map.of("ride", "CAB_ECONOMY", "cityCode", "blr"), "org-a")).isEmpty();
        assertThat(service.problems("DRIVER", definition, Map.of("ride", "BIKE", "cityCode", "BLR"), "org-a"))
                .containsExactly("ride: " + VehicleTypeOptionsConstants.MSG_NOT_AVAILABLE);
        assertThat(service.problems("DRIVER", definition, Map.of("ride", "BIKE", "cityCode", "ZZZ"), "org-a")).isEmpty();
        assertThat(service.problems("DRIVER", definition, Map.of("ride", "BIKE", "cityCode", "not a city!"), "org-a")).isEmpty();
    }

    @Test
    void aCityConfigDoesNotKnowOpensTheFormWithTheOrganizationsList() {
        // the driver app sends the chosen franchise's place (e.g. ANANTHAGIRI), which need not be a Config city
        when(catalog.available("org-a", "ZZZ")).thenThrow(new UnknownCityException("ZZZ"));
        when(catalog.available("org-a", null)).thenReturn(List.of(BIKE));
        SchemaField field = select("vehicleType", null);

        service.fillOptions("DRIVER", form(field), "org-a", "zzz");

        assertThat(field.getOptions()).containsExactly("BIKE");
    }

    @Test
    void isCatalogueBackedIsFalseForANullField() {
        assertThat(VehicleTypeOptionsService.isCatalogueBacked("DRIVER", null)).isFalse();
    }
}
