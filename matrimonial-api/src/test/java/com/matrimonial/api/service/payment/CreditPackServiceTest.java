package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.CreditPack;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.CreateCreditPackRequest;
import com.matrimonial.api.dto.CreditPackResponse;
import com.matrimonial.api.exception.CreditPackNotFoundException;
import com.matrimonial.api.exception.DuplicateCreditPackException;
import com.matrimonial.api.repository.CreditPackRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditPackServiceTest {

    @Mock
    private CreditPackRepository creditPackRepository;

    @InjectMocks
    private CreditPackService creditPackService;

    private CreateCreditPackRequest request(String name) {
        CreateCreditPackRequest request = new CreateCreditPackRequest();
        request.setName(name);
        request.setCreditType(DomainEnums.CreditType.CONTACT_REVEAL);
        request.setCreditAmount(5);
        request.setPrice(Money.of(new BigDecimal("99.00"), "INR"));
        return request;
    }

    @Test
    void createSavesANewActivePack() {
        when(creditPackRepository.findByActiveTrue()).thenReturn(List.of());
        when(creditPackRepository.save(any(CreditPack.class))).thenAnswer(inv -> inv.getArgument(0));

        CreditPackResponse response = creditPackService.create(request("5 Contact Reveals"));

        assertThat(response.getCreditType()).isEqualTo(DomainEnums.CreditType.CONTACT_REVEAL);
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void createRejectsADuplicateActivePackName() {
        when(creditPackRepository.findByActiveTrue()).thenReturn(List.of(
                CreditPack.builder().name("5 Contact Reveals").active(true).build()));

        assertThatThrownBy(() -> creditPackService.create(request("5 Contact Reveals")))
                .isInstanceOf(DuplicateCreditPackException.class);
    }

    @Test
    void deactivateFlipsThePackInactive() {
        CreditPack pack = CreditPack.builder().id("pack-1").active(true).createdAt(Instant.now()).build();
        when(creditPackRepository.findById("pack-1")).thenReturn(Optional.of(pack));
        when(creditPackRepository.save(any(CreditPack.class))).thenAnswer(inv -> inv.getArgument(0));

        CreditPackResponse response = creditPackService.deactivate("pack-1");

        assertThat(response.isActive()).isFalse();
    }

    @Test
    void findActiveOrThrowRejectsADeactivatedPack() {
        when(creditPackRepository.findById("pack-1")).thenReturn(Optional.of(CreditPack.builder().id("pack-1").active(false).build()));

        assertThatThrownBy(() -> creditPackService.findActiveOrThrow("pack-1"))
                .isInstanceOf(CreditPackNotFoundException.class);
    }

    @Test
    void findByIdOrThrowThrowsWhenMissing() {
        when(creditPackRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> creditPackService.findByIdOrThrow("missing"))
                .isInstanceOf(CreditPackNotFoundException.class);
    }
}
