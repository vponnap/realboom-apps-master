package com.rider.onboardingservice.vehicletype;

import com.rider.onboardingservice.controller.OnboardingRuntimeController;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.exception.GlobalExceptionHandler;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.service.OnboardingDocumentService;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingSubmissionService;
import com.rider.onboardingservice.service.SubmissionOrganizationResolver;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalog;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsConstants;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService;
import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code GET /api/v1/onboarding/{type}/active-schema} with the driver form's vehicle types served from the catalogue. */
class VehicleTypeFormWebTest {

    private OnboardingSchemaService schemas;
    private SubmissionOrganizationResolver organizations;
    private VehicleTypeCatalog catalog;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        schemas = mock(OnboardingSchemaService.class);
        organizations = mock(SubmissionOrganizationResolver.class);
        catalog = mock(VehicleTypeCatalog.class);
        OnboardingRuntimeController controller = new OnboardingRuntimeController(schemas, mock(OnboardingSubmissionService.class),
                mock(OnboardingDocumentService.class), organizations);
        ReflectionTestUtils.setField(controller, "vehicleTypeOptions",
                new VehicleTypeOptionsService(catalog, Clock.systemUTC(), Duration.ofSeconds(60)));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();

        OnboardingSchemaEntity entity = new OnboardingSchemaEntity();
        entity.setTypeCode("DRIVER");
        entity.setVersion(4);
        entity.setStatus(SchemaStatus.PUBLISHED);
        when(schemas.getActivePublishedEntity("DRIVER")).thenReturn(entity);
        when(schemas.readDefinition(entity)).thenAnswer(i -> driverForm());
    }

    private static OnboardingSchemaDefinition driverForm() {
        SchemaField field = new SchemaField();
        field.setKey("vehicleType");
        field.setLabel("Vehicle Type");
        field.setType(FieldType.SELECT);
        field.setOptions(new ArrayList<>(List.of("CAB_ECONOMY", "CAB_PREMIUM", "AUTO", "BIKE")));
        SchemaStep step = new SchemaStep();
        step.setKey("personal_info");
        step.setFields(new ArrayList<>(List.of(field)));
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        definition.setSteps(new ArrayList<>(List.of(step)));
        return definition;
    }

    @Test
    void theChosenOrganizationsTypesForTheCityAreServedWithTheirNames() throws Exception {
        when(organizations.resolveTenantId("DRIVER", "ACME")).thenReturn("org-acme");
        when(catalog.available("org-acme", "BLR")).thenReturn(List.of(new VehicleTypeOption("BATTERY_CAB", "Battery Cab", 4)));

        mvc.perform(get("/api/v1/onboarding/driver/active-schema").param("organizationCode", "ACME").param("city", "blr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(4))
                .andExpect(jsonPath("$.data.definition.steps[0].fields[0].options[0]").value("BATTERY_CAB"))
                .andExpect(jsonPath("$.data.definition.steps[0].fields[0].options.length()").value(1))
                .andExpect(jsonPath("$.data.definition.steps[0].fields[0].optionLabels.BATTERY_CAB").value("Battery Cab"))
                .andExpect(jsonPath("$.data.definition.steps[0].fields[0].optionsSource")
                        .value(VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES));
    }

    @Test
    void withoutACodeTheSignedInCallersOrganizationIsUsed() throws Exception {
        when(catalog.available("org-staff", null)).thenReturn(List.of(new VehicleTypeOption("AUTO", "Auto", 3)));

        mvc.perform(get("/api/v1/onboarding/driver/active-schema").requestAttr(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE,
                        new AuthPrincipal("staff-1", "STAFF", "org-staff")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.definition.steps[0].fields[0].options[0]").value("AUTO"));
        verify(organizations, never()).resolveTenantId(any(), any());
    }

    @Test
    void configDownWithNothingLoadedIsA503WithAClearMessage() throws Exception {
        when(catalog.available(null, null)).thenThrow(new VehicleTypeCatalogUnavailableException("down", null));

        mvc.perform(get("/api/v1/onboarding/driver/active-schema"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(VehicleTypeOptionsConstants.MSG_UNAVAILABLE));
    }

    @Test
    void aMalformedCityIsA400() throws Exception {
        mvc.perform(get("/api/v1/onboarding/driver/active-schema").param("city", "B L R"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(VehicleTypeOptionsConstants.MSG_CITY_INVALID));
    }
}
