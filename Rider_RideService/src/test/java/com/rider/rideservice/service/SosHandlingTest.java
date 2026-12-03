package com.rider.rideservice.service;

import com.rider.rideservice.client.EmergencyContactClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.repository.SosAlertRepository;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Operator side of SOS: search paging and the acknowledge / resolve state moves. */
class SosHandlingTest {

    private SosAlertRepository repository;
    private SosService service;

    @BeforeEach
    void setUp() {
        repository = mock(SosAlertRepository.class);
        when(repository.save(any(SosAlertEntity.class))).thenAnswer(i -> i.getArgument(0));
        service = new SosService(repository, mock(NmsServiceClient.class), new RideSettings(new RideServiceProperties(null, null, null, null, null)),
                mock(EmergencyContactClient.class), Runnable::run);
    }

    private SosAlertEntity alert(String status) {
        SosAlertEntity a = SosAlertEntity.builder().id("a1").status(status).build();
        when(repository.findById("a1")).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void searchUppercasesFiltersAndCapsPageSize() {
        service.search(" new ", "driver", -3, 5000);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).search(eq("NEW"), eq("DRIVER"), page.capture());
        assertThat(page.getValue().getPageNumber()).isZero();
        assertThat(page.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void acknowledgeRecordsOperatorAndNote() {
        SosAlertEntity a = alert("NEW");
        SosAlertEntity out = service.updateStatus("a1", "acknowledged", " called rider ", "op-1");
        assertThat(out).isSameAs(a);
        assertThat(a.getStatus()).isEqualTo("ACKNOWLEDGED");
        assertThat(a.getHandledBy()).isEqualTo("op-1");
        assertThat(a.getHandledAt()).isNotNull();
        assertThat(a.getResolutionNote()).isEqualTo("called rider");
    }

    @Test
    void escalatedAlertCanBeResolved() {
        SosAlertEntity a = alert("ESCALATED");
        service.updateStatus("a1", "RESOLVED", null, "op-2");
        assertThat(a.getStatus()).isEqualTo("RESOLVED");
        assertThat(a.getResolutionNote()).isNull();
    }

    @Test
    void resolvedAlertIsFinal() {
        alert("RESOLVED");
        assertThatThrownBy(() -> service.updateStatus("a1", "ACKNOWLEDGED", null, "op"))
                .isInstanceOf(RideConflictException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void operatorCannotSetEscalatedOrUnknownStatus() {
        alert("NEW");
        assertThatThrownBy(() -> service.updateStatus("a1", "ESCALATED", null, "op")).isInstanceOf(RideConflictException.class);
        assertThatThrownBy(() -> service.updateStatus("a1", null, null, "op")).isInstanceOf(RideConflictException.class);
    }

    @Test
    void unknownAlertIsNotFound() {
        when(repository.findById("x")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("x")).isInstanceOf(NotFoundException.class);
    }
}
