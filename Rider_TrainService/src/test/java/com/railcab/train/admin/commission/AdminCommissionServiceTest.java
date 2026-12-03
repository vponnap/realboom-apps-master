package com.railcab.train.admin.commission;

import com.railcab.train.common.money.Money;
import com.railcab.train.admin.commission.dto.CreateTrainClassCommissionRequest;
import com.railcab.train.admin.commission.dto.TrainClassCommissionItem;
import com.railcab.train.admin.commission.dto.UpdateTrainClassCommissionRequest;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminCommissionServiceTest {

    private TrainClassCommissionRepository repository;
    private AdminCommissionService service;

    @BeforeEach
    void setUp() {
        repository = mock(TrainClassCommissionRepository.class);
        when(repository.save(any(TrainClassCommission.class))).thenAnswer(i -> i.getArgument(0));
        service = new AdminCommissionService(repository, new com.railcab.train.config.TrainMoneyProperties());
    }

    private static CreateTrainClassCommissionRequest create(String code, String value) {
        return new CreateTrainClassCommissionRequest(code, "flat", new BigDecimal(value), "note");
    }

    @Test
    void acClassesAreCappedAt40AndNonAcAt20() {
        assertThat(AdminCommissionService.capFor("3A")).isEqualTo(40);
        assertThat(AdminCommissionService.capFor("SL")).isEqualTo(20);
        assertThat(AdminCommissionService.capFor("XX")).isNull();
    }

    @Test
    void createRejectsValueAboveTheCap() {
        assertThatThrownBy(() -> service.create(create("3a", "40.01"), "admin-1"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> service.create(create("SL", "20.5"), "admin-1")).isInstanceOf(TrainException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void createAcceptsTheCapItselfStampsTheActorAndUppercasesTheClass() {
        TrainClassCommissionItem item = service.create(create("3a", "40"), "admin-1");

        ArgumentCaptor<TrainClassCommission> saved = ArgumentCaptor.forClass(TrainClassCommission.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getClassCode()).isEqualTo("3A");
        assertThat(saved.getValue().getCreatedBy()).isEqualTo("admin-1");
        assertThat(saved.getValue().getUpdatedBy()).isEqualTo("admin-1");
        // a flat commission sent the legacy way (commission_value only) is the amount in the deployment currency
        assertThat(item.commission_value()).isNull();
        assertThat(item.commission_amount()).isEqualTo(Money.of(new BigDecimal("40"), "INR"));
    }

    @Test
    void unknownClassHasNoCap() {
        assertThat(service.create(create("XX", "1000"), "admin-1").class_code()).isEqualTo("XX");
    }

    @Test
    void createRejectsDuplicateClassCode() {
        when(repository.existsByClassCode("SL")).thenReturn(true);

        assertThatThrownBy(() -> service.create(create("SL", "10"), "admin-1"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void updateChecksTheCapOfTheStoredClassAndStampsTheActor() {
        TrainClassCommission existing = new TrainClassCommission();
        existing.setId(5L);
        existing.setClassCode("2S");
        existing.setCommissionType("flat");
        existing.setCommissionValue(new BigDecimal("5"));
        when(repository.findById(5L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update(5L, new UpdateTrainClassCommissionRequest(null, new BigDecimal("21"), null, null), "admin-2"))
                .isInstanceOfSatisfying(TrainException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        service.update(5L, new UpdateTrainClassCommissionRequest(null, new BigDecimal("20"), "revised", "rate review"), "admin-2");
        assertThat(existing.getCommissionValue()).isEqualByComparingTo("20");
        assertThat(existing.getDescription()).isEqualTo("revised");
        assertThat(existing.getUpdatedBy()).isEqualTo("admin-2");
        assertThat(existing.getLastChangeReason()).isEqualTo("rate review");
    }

    @Test
    void updateAndDeleteOfUnknownRuleAreNotFound() {
        assertThatThrownBy(() -> service.update(9L, new UpdateTrainClassCommissionRequest(null, null, "x", null), "admin-1"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.delete(9L))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void aPercentageCommissionAnswersCommissionValueOnly() {
        TrainClassCommissionItem item = service.create(
                new CreateTrainClassCommissionRequest("SL", "percentage", new BigDecimal("2.5"), "note"), "admin-1");

        assertThat(item.commission_value()).isEqualByComparingTo("2.5");
        assertThat(item.commission_amount()).isNull();
    }

    @Test
    void aFlatCommissionTakesCommissionAmountInTheDeploymentCurrency() {
        TrainClassCommissionItem item = service.create(new CreateTrainClassCommissionRequest("3A", "flat", null,
                Money.of(new BigDecimal("25"), "INR"), "note"), "admin-1");

        ArgumentCaptor<TrainClassCommission> saved = ArgumentCaptor.forClass(TrainClassCommission.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getCommissionValue()).isEqualByComparingTo("25");
        assertThat(item.commission_amount()).isEqualTo(Money.of(new BigDecimal("25"), "INR"));
        assertThat(item.commission_value()).isNull();
    }

    @Test
    void aWrongOrMissingCommissionFieldIsRefused() {
        assertThatThrownBy(() -> service.create(new CreateTrainClassCommissionRequest("3A", "flat", null,
                Money.of(BigDecimal.ONE, "AED"), "n"), "a")).isInstanceOf(TrainException.class).hasMessageContaining("INR");
        assertThatThrownBy(() -> service.create(new CreateTrainClassCommissionRequest("3A", "percentage", null,
                Money.of(BigDecimal.ONE, "INR"), "n"), "a")).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> service.create(new CreateTrainClassCommissionRequest("3A", "flat", null, null, "n"), "a"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> service.create(new CreateTrainClassCommissionRequest("3A", "percentage", null, null, "n"), "a"))
                .isInstanceOf(TrainException.class).hasMessageContaining("commission_value");
        verify(repository, never()).save(any());
    }

    @Test
    void updateOfAFlatCommissionTakesCommissionAmountAndTheCapStillApplies() {
        TrainClassCommission existing = new TrainClassCommission();
        existing.setId(6L);
        existing.setClassCode("SL");
        existing.setCommissionType("flat");
        existing.setCommissionValue(new BigDecimal("5"));
        when(repository.findById(6L)).thenReturn(Optional.of(existing));

        service.update(6L, new UpdateTrainClassCommissionRequest(null, null, Money.of(new BigDecimal("12"), "INR"), null, null), "a");
        assertThat(existing.getCommissionValue()).isEqualByComparingTo("12");
        assertThatThrownBy(() -> service.update(6L, new UpdateTrainClassCommissionRequest(null, null,
                Money.of(new BigDecimal("21"), "INR"), null, null), "a")).isInstanceOf(TrainException.class);

        service.update(6L, new UpdateTrainClassCommissionRequest("percentage", new BigDecimal("3"), null, null, null), "a");
        assertThat(existing.getCommissionType()).isEqualTo("percentage");
        assertThat(existing.getCommissionValue()).isEqualByComparingTo("3");
    }
}
