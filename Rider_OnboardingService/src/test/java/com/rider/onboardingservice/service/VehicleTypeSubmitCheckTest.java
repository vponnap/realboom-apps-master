package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.config.DefaultOnboardingDefinitions;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalog;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsConstants;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsService;
import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** On submit, the driver's vehicle type must be one the submission's organization offers now (Config catalogue). */
class VehicleTypeSubmitCheckTest {

    private OnboardingSubmissionRepository repository;
    private VehicleTypeCatalog catalog;
    private OnboardingSubmissionService service;
    private OnboardingSubmissionEntity entity;

    @BeforeEach
    void setUp() throws Exception {
        repository = mock(OnboardingSubmissionRepository.class);
        OnboardingSchemaService schemas = mock(OnboardingSchemaService.class);
        catalog = mock(VehicleTypeCatalog.class);
        service = new OnboardingSubmissionService(repository, schemas, mock(OnboardingTypeRepository.class),
                mock(WorkflowServiceClient.class), mock(AccountProvisioningService.class), new ObjectMapper(),
                mock(ApplicantNotifier.class), mock(SubmissionAnswerStore.class), BuiltInAnswerRules.withDefaults());
        ReflectionTestUtils.setField(service, "vehicleTypeOptions",
                new VehicleTypeOptionsService(catalog, Clock.systemUTC(), Duration.ofSeconds(60)));

        entity = new OnboardingSubmissionEntity();
        entity.setId("s1");
        entity.setTypeCode("DRIVER");
        entity.setSchemaVersion(1);
        entity.setTenantId("org-a");
        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        when(repository.findById("s1")).thenReturn(Optional.of(entity));
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(i -> i.getArgument(0));

        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        when(schemas.getVersionOrThrow("DRIVER", 1)).thenReturn(schema);
        when(schemas.readDefinition(schema)).thenAnswer(i -> DefaultOnboardingDefinitions.driverDefinition());
    }

    private void answers(String vehicleType) throws Exception {
        entity.setAnswers(new ObjectMapper().writeValueAsString(Map.of("vehicleType", vehicleType)));
    }

    @Test
    void theDefaultDriverFormTakesItsVehicleTypesFromTheCatalogue() {
        SchemaField field = DefaultOnboardingDefinitions.driverDefinition().getSteps().get(0).getFields().stream()
                .filter(f -> f.getKey().equals(VehicleTypeOptionsConstants.VEHICLE_TYPE_FIELD_KEY)).findFirst().orElseThrow();
        OnboardingSchemaDefinition definition = DefaultOnboardingDefinitions.driverDefinition();

        assertThat(field.getOptionsSource()).isEqualTo(VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES);
        assertThat(field.getOptions()).isNotEmpty();
        assertThat(VehicleTypeOptionsService.isCatalogueBacked("DRIVER", definition.getSteps().get(0).getFields().get(4))).isTrue();
    }

    @Test
    void aTypeTheOrganizationDoesNotOfferIsReportedWithTheOtherProblems() throws Exception {
        when(catalog.available("org-a", null)).thenReturn(List.of(new VehicleTypeOption("BIKE", "Bike", 1)));
        answers("CAB_PREMIUM");

        SubmissionResponse response = service.submit("DRIVER", "s1");

        assertThat(response.getStatus()).isEqualTo(SubmissionStatus.REJECTED);
        assertThat(response.getRejectionReason()).contains("Vehicle Type: " + VehicleTypeOptionsConstants.MSG_NOT_AVAILABLE);
    }

    @Test
    void anOfferedTypeRaisesNoVehicleProblem() throws Exception {
        when(catalog.available("org-a", null)).thenReturn(List.of(new VehicleTypeOption("BIKE", "Bike", 1)));
        answers("BIKE");

        SubmissionResponse response = service.submit("DRIVER", "s1");

        // Other required fields are missing in this test, so it is still rejected, but not for the vehicle type.
        assertThat(response.getRejectionReason()).doesNotContain(VehicleTypeOptionsConstants.MSG_NOT_AVAILABLE);
    }

    @Test
    void configDownWithNothingLoadedFailsTheCallInsteadOfRejectingTheApplicant() throws Exception {
        when(catalog.available("org-a", null)).thenThrow(new VehicleTypeCatalogUnavailableException("down", null));
        answers("BIKE");

        assertThatThrownBy(() -> service.submit("DRIVER", "s1")).isInstanceOf(VehicleTypeCatalogUnavailableException.class);
        verify(repository, never()).save(any());
    }
}
